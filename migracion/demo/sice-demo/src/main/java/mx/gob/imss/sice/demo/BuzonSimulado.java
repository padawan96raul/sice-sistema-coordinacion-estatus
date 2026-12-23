package mx.gob.imss.sice.demo;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiPredicate;

/**
 * Relay SMTP simulado: acepta los correos de mssice-envios y mssice-equipo y los guarda como .eml en {@code datos/buzon}, para
 * abrirlos con Outlook. No reenvía nada a ningún servidor: la demo nunca envía correos reales (RN-22). En la PC solo escucha en 127.0.0.1;
 * en Compose, dentro de la red de los contenedores.
 * <p>
 * Con un validador, también pide usuario y contraseña (AUTH LOGIN y PLAIN), como el servidor de correo del Instituto cuando el correo
 * sale del buzón de la persona con su cuenta («Mi conexión»). Sin autenticarse sigue aceptando, como el relay de la cuenta de servicio.
 */
final class BuzonSimulado implements AutoCloseable {

    private static final DateTimeFormatter NOMBRE = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private final ServerSocket socket;
    private final Path carpeta;
    private final AtomicInteger contador = new AtomicInteger();
    private final AtomicInteger recibidos = new AtomicInteger();
    private final BiPredicate<String, String> acepta;

    private BuzonSimulado(ServerSocket socket, Path carpeta, BiPredicate<String, String> acepta) {
        this.socket = socket;
        this.carpeta = carpeta;
        this.acepta = acepta;
    }

    static BuzonSimulado arrancar(InetAddress direccion, int puerto, Path carpeta) throws IOException {
        return arrancar(direccion, puerto, carpeta, null);
    }

    /** @param acepta usuario y contraseña de AUTH; null para no ofrecer AUTH. */
    static BuzonSimulado arrancar(InetAddress direccion, int puerto, Path carpeta, BiPredicate<String, String> acepta) throws IOException {
        BuzonSimulado b = new BuzonSimulado(new ServerSocket(puerto, 20, direccion), carpeta, acepta);
        Thread t = new Thread(b::atender, "buzon-simulado");
        t.setDaemon(true);
        t.start();
        return b;
    }

    int recibidos() {
        return recibidos.get();
    }

    private void atender() {
        while (!socket.isClosed()) {
            try {
                Socket s = socket.accept();
                Thread t = new Thread(() -> sesion(s), "buzon-sesion");
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                if (socket.isClosed()) return;
            }
        }
    }

    private void sesion(Socket s) {
        try (s; BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1));
             OutputStream out = s.getOutputStream()) {
            s.setSoTimeout(60_000);
            responder(out, "220 buzon-simulado SICE demo");
            String linea;
            String autenticado = null;
            while ((linea = in.readLine()) != null) {
                String cmd = linea.length() >= 4 ? linea.substring(0, 4).toUpperCase() : linea.toUpperCase();
                switch (cmd) {
                    case "EHLO" -> responder(out, "250-buzon-simulado\r\n250-8BITMIME\r\n" + (acepta != null ? "250-AUTH LOGIN PLAIN\r\n" : "")
                            + "250 SMTPUTF8");
                    case "AUTH" -> {
                        String[] partes = linea.trim().split("\\s+");
                        String mecanismo = partes.length > 1 ? partes[1].toUpperCase() : "";
                        String usuario;
                        String clave;
                        if (acepta == null) {
                            responder(out, "502 AUTH no disponible");
                            continue;
                        } else if (mecanismo.equals("PLAIN")) {
                            String datos = partes.length > 2 ? partes[2] : pedir(out, in, "334 ");
                            String[] t = decodificar(datos).split("\u0000", -1);
                            usuario = t.length > 1 ? t[1] : "";
                            clave = t.length > 2 ? t[2] : "";
                        } else if (mecanismo.equals("LOGIN")) {
                            usuario = decodificar(partes.length > 2 ? partes[2] : pedir(out, in, "334 VXNlcm5hbWU6"));
                            clave = decodificar(pedir(out, in, "334 UGFzc3dvcmQ6"));
                        } else {
                            responder(out, "504 Mecanismo no soportado");
                            continue;
                        }
                        if (acepta.test(usuario, clave)) {
                            autenticado = usuario;
                            responder(out, "235 2.7.0 Autenticado");
                        } else {
                            Consola.paso("Buzón simulado: rechazó la contraseña de «" + usuario + "» (como el servidor de correo cuando cambia la del mes).");
                            responder(out, "535 5.7.8 Usuario o contraseña incorrectos");
                        }
                    }
                    case "HELO" -> responder(out, "250 buzon-simulado");
                    case "DATA" -> {
                        responder(out, "354 Fin con <CRLF>.<CRLF>");
                        StringBuilder msg = new StringBuilder();
                        String l;
                        while ((l = in.readLine()) != null && !l.equals(".")) msg.append(l.startsWith("..") ? l.substring(1) : l).append("\r\n");
                        guardar(msg.toString(), autenticado);
                        responder(out, "250 Guardado en el buzón simulado");
                    }
                    case "QUIT" -> {
                        responder(out, "221 Adiós");
                        return;
                    }
                    default -> responder(out, "250 OK");
                }
            }
        } catch (IOException e) {
            // Sesión cortada por el cliente: no hay nada que guardar.
        }
    }

    private void guardar(String mensaje, String autenticado) throws IOException {
        String nombre = LocalDateTime.now().format(NOMBRE) + "-" + contador.incrementAndGet() + ".eml";
        Files.write(carpeta.resolve(nombre), mensaje.getBytes(StandardCharsets.ISO_8859_1));
        recibidos.incrementAndGet();
        Consola.paso("Correo recibido en el buzón simulado: " + nombre + (autenticado != null ? ", desde el buzón de " + autenticado : ", por el relay")
                + " (no salió a ningún servidor).");
    }

    private static String pedir(OutputStream out, BufferedReader in, String reto) throws IOException {
        responder(out, reto);
        String l = in.readLine();
        return l == null ? "" : l.trim();
    }

    private static String decodificar(String b64) {
        try {
            return new String(Base64.getDecoder().decode(b64.trim()), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    private static void responder(OutputStream out, String texto) throws IOException {
        out.write((texto + "\r\n").getBytes(StandardCharsets.US_ASCII));
        out.flush();
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
