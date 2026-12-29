package mx.gob.imss.sice.demo;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * Configuración del servidor del equipo: {@code datos-servidor/sice-servidor.properties}. La primera vez se crea con lo que se
 * pregunta en la ventana; después el jefe la puede editar con el Bloc de notas. No lleva contraseñas: TFS y el correo se usan con
 * la cuenta del Instituto que cada persona captura en «Mi conexión» (se guarda cifrada en la base); si el relay de la cuenta de
 * servicio pide una, se pone en la variable de ambiente {@code ENVIO_SMTP_PASSWORD} antes de abrir SICE servidor.
 */
record ConfigServidor(int puerto, String dominios, boolean smtpHabilitado, String smtpHost, int smtpPuerto, boolean smtpStarttls,
                      String smtpUsuario, String remitente, String tfsHosts, String tfsApiVersion,
                      boolean respaldoActivo, java.time.LocalTime respaldoHora, Path respaldoCarpeta, int respaldoConservar) {

    static final String ARCHIVO = "sice-servidor.properties";
    private static final Pattern DOMINIO = Pattern.compile("^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$");

    static ConfigServidor cargar(Path datos) throws IOException {
        Path archivo = datos.resolve(ARCHIVO);
        if (!Files.exists(archivo)) crear(archivo);
        completar(archivo);
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(archivo, StandardCharsets.UTF_8)) {
            p.load(r);
        }
        String dominios = texto(p, "correo.dominios", "");
        if (dominios.isBlank()) throw new IOException("Falta correo.dominios en " + archivo + ".");
        for (String d : dominios.split(","))
            if (!DOMINIO.matcher(d.trim().toLowerCase(Locale.ROOT)).matches()) throw new IOException("El dominio «" + d.trim() + "» de " + archivo + " no es válido.");
        boolean smtp = Boolean.parseBoolean(texto(p, "correo.smtp.habilitado", "false"));
        String host = texto(p, "correo.smtp.host", "");
        String remitente = texto(p, "correo.remitente", "");
        if (smtp && (host.isBlank() || remitente.isBlank()))
            throw new IOException("Con correo.smtp.habilitado=true hacen falta correo.smtp.host y correo.remitente en " + archivo + ".");
        return new ConfigServidor(entero(p, "portal.puerto", SiceDemo.PUERTO_PORTAL, archivo), dominios, smtp, host.isBlank() ? "127.0.0.1" : host,
                entero(p, "correo.smtp.puerto", 25, archivo), Boolean.parseBoolean(texto(p, "correo.smtp.starttls", "true")),
                texto(p, "correo.smtp.usuario", ""), remitente.isBlank() ? "sice@" + dominios.split(",")[0].trim() : remitente,
                hosts(texto(p, "tfs.hosts", ""), archivo), texto(p, "tfs.api-version", "5.0"),
                Boolean.parseBoolean(texto(p, "respaldo.activo", "true")), hora(texto(p, "respaldo.hora", "13:00"), archivo),
                carpeta(texto(p, "respaldo.carpeta", ""), datos), conservar(texto(p, "respaldo.conservar", "14"), archivo));
    }

    private static java.time.LocalTime hora(String v, Path archivo) throws IOException {
        if (!v.matches("([01]\\d|2[0-3]):[0-5]\\d")) throw new IOException("respaldo.hora de " + archivo + " va como HH:MM (24 horas), por ejemplo 13:00.");
        return java.time.LocalTime.parse(v);
    }

    /** Vacía: datos-servidor/respaldos. Relativa: dentro de datos-servidor. Absoluta: tal cual (otra unidad o una carpeta del jefe). */
    private static Path carpeta(String v, Path datos) {
        if (v.isBlank()) return datos.resolve("respaldos");
        Path c = Path.of(v);
        return (c.isAbsolute() ? c : datos.resolve(c)).normalize();
    }

    private static int conservar(String v, Path archivo) throws IOException {
        try {
            int n = Integer.parseInt(v);
            if (n < 1 || n > 365) throw new NumberFormatException();
            return n;
        } catch (NumberFormatException e) {
            throw new IOException("respaldo.conservar de " + archivo + " debe ser un número de 1 a 365.");
        }
    }

    private static final Pattern HOST = Pattern.compile("^[a-z0-9]([a-z0-9.-]*[a-z0-9])?$");

    private static String hosts(String lista, Path archivo) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (String h : lista.split(",")) {
            String limpio = h.trim().toLowerCase(Locale.ROOT);
            if (limpio.isEmpty()) continue;
            if (!HOST.matcher(limpio).matches())
                throw new IOException("En tfs.hosts de " + archivo + " va solo el nombre del servidor (sin http:// ni rutas): «" + h.trim() + "».");
            if (sb.length() > 0) sb.append(',');
            sb.append(limpio);
        }
        return sb.toString();
    }

    private static final String BLOQUE_TFS = """

            # TFS con la cuenta del Instituto de cada persona (la captura en SICE, «Mi conexión»).
            # Nombre del servidor de TFS del Instituto, sin http:// (varios, separados por coma). Vacío: SICE no consulta TFS
            # y los hallazgos se cargan con archivo o pegando la tabla.
            tfs.hosts=
            # Versión de la API de TFS (5.0 sirve en TFS 2018 y Azure DevOps Server).
            tfs.api-version=5.0
            """;

    private static final String BLOQUE_RESPALDO = """

            # Respaldo automático de la base, una vez al día a esta hora (si la PC estaba apagada, al abrir SICE servidor).
            # Cada respaldo es un .zip con su .sha256. No lleva la llave de las contraseñas del Instituto: si se restaura en
            # otra PC, cada persona vuelve a capturar la suya. Restaurar: «Restaurar respaldo.cmd», con SICE servidor cerrado.
            respaldo.activo=true
            respaldo.hora=13:00
            # Vacío: datos-servidor\\respaldos. Mejor otra unidad o una carpeta que solo vea el jefe (si la PC se daña, el
            # respaldo no se pierde con ella). Nunca una carpeta compartida con el equipo. Escribe la ruta con diagonales
            # normales, por ejemplo D:/Respaldos/SICE (la diagonal invertida \\ no se lee bien en este archivo).
            respaldo.carpeta=
            # Cuántos respaldos se quedan; los más viejos se mueven a _to_delete dentro de la misma carpeta.
            respaldo.conservar=14
            """;

    /** Un archivo de una versión anterior no trae lo de TFS ni el respaldo: se agrega al final para que el jefe lo vea y lo ajuste. */
    private static void completar(Path archivo) throws IOException {
        String actual = Files.readString(archivo, StandardCharsets.UTF_8);
        String nuevo = actual;
        if (!actual.contains("tfs.hosts")) nuevo += BLOQUE_TFS;
        if (!actual.contains("respaldo.activo")) nuevo += BLOQUE_RESPALDO;
        if (nuevo.equals(actual)) return;
        Files.writeString(archivo, nuevo, StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.TRUNCATE_EXISTING);
        if (!actual.contains("tfs.hosts")) Consola.paso("Se agregó la configuración de TFS (apagada) a " + archivo + ".");
        if (!actual.contains("respaldo.activo")) Consola.paso("Se agregó la configuración del respaldo automático a " + archivo + ".");
    }

    private static void crear(Path archivo) throws IOException {
        Consola.linea("");
        Consola.linea("  Primera vez: configuración del servidor del equipo.");
        String dominio = pedirDominio();
        String contenido = """
                # SICE servidor del equipo. Se edita con el Bloc de notas; los cambios aplican al volver a abrir SICE servidor.
                # Aquí no van contraseñas. Si el relay pide una, ponla en la variable de ambiente ENVIO_SMTP_PASSWORD.

                # Puerto del portal. Las otras PC entran con http://<nombre o IP de esta PC>:<puerto>/
                portal.puerto=%d

                # Dominios de correo del equipo, separados por coma. SICE no deja guardar ni enviar a otros.
                correo.dominios=%s

                # Envío directo desde SICE: el semanal automático, «Enviar desde SICE» y «Enviarme una prueba». Apagado: cada persona
                # descarga el .eml y lo envía con su Outlook. Con el servidor de correo del Instituto, cada correo sale del buzón de
                # la persona con la cuenta que captura en «Mi conexión» (puerto 587 y starttls=true, si así lo da Infraestructura).
                # El remitente y el usuario son los de respaldo: la cuenta de servicio para quien no haya capturado la suya.
                correo.smtp.habilitado=false
                correo.smtp.host=
                correo.smtp.puerto=25
                correo.smtp.starttls=true
                correo.smtp.usuario=
                correo.remitente=
                """.formatted(SiceDemo.PUERTO_PORTAL, dominio) + BLOQUE_TFS + BLOQUE_RESPALDO;
        try (Writer w = Files.newBufferedWriter(archivo, StandardCharsets.UTF_8)) {
            w.write(contenido);
        }
        Consola.paso("Configuración guardada en " + archivo);
    }

    private static String pedirDominio() throws IOException {
        String dado = System.getProperty("sice.dominio");
        String d = (dado != null && !dado.isBlank()) ? dado : PrimerJefe.leer("  Dominio del correo del equipo (lo que va después de la @): ");
        d = d.trim().toLowerCase(Locale.ROOT);
        if (d.startsWith("@")) d = d.substring(1);
        if (!DOMINIO.matcher(d).matches()) throw new IOException("«" + d + "» no es un dominio de correo válido.");
        return d;
    }

    private static String texto(Properties p, String clave, String omision) {
        String v = p.getProperty(clave);
        return v == null ? omision : v.trim();
    }

    private static int entero(Properties p, String clave, int omision, Path archivo) throws IOException {
        String v = texto(p, clave, "");
        if (v.isEmpty()) return omision;
        try {
            int n = Integer.parseInt(v);
            if (n < 1 || n > 65535) throw new NumberFormatException();
            return n;
        } catch (NumberFormatException e) {
            throw new IOException(clave + " de " + archivo + " debe ser un puerto entre 1 y 65535.");
        }
    }
}
