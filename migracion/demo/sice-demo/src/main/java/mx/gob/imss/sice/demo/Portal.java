package mx.gob.imss.sice.demo;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;

/**
 * Sirve el portal Angular ya construido y reenvía {@code /mssice-*} a cada micro, como lo hace la ruta de OpenShift en un ambiente.
 * Solo escucha en 127.0.0.1. Las rutas de la SPA que no son archivo responden index.html.
 */
final class Portal implements AutoCloseable {

    private static final Set<String> SIN_REENVIAR = Set.of("connection", "content-length", "host", "transfer-encoding", "upgrade", "expect",
            "keep-alive", "proxy-connection", "te", "trailer", "http2-settings");
    private static final Map<String, String> TIPOS = Map.ofEntries(Map.entry("html", "text/html; charset=utf-8"),
            Map.entry("js", "text/javascript; charset=utf-8"), Map.entry("mjs", "text/javascript; charset=utf-8"),
            Map.entry("css", "text/css; charset=utf-8"), Map.entry("json", "application/json"), Map.entry("svg", "image/svg+xml"),
            Map.entry("png", "image/png"), Map.entry("jpg", "image/jpeg"), Map.entry("ico", "image/x-icon"), Map.entry("woff2", "font/woff2"),
            Map.entry("woff", "font/woff"), Map.entry("ttf", "font/ttf"), Map.entry("txt", "text/plain; charset=utf-8"),
            Map.entry("webmanifest", "application/manifest+json"));

    private final HttpServer servidor;
    private final Path raiz;
    private final Map<String, Integer> micros;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).proxy(HttpClient.Builder.NO_PROXY)
            .version(HttpClient.Version.HTTP_1_1).build();

    private Portal(HttpServer servidor, Path raiz, Map<String, Integer> micros) {
        this.servidor = servidor;
        this.raiz = raiz.toAbsolutePath().normalize();
        this.micros = micros;
    }

    static Portal arrancar(int puerto, Path raiz, Map<String, Integer> micros) throws IOException {
        return arrancar(java.net.InetAddress.getLoopbackAddress(), puerto, raiz, micros);
    }

    /** @param direccion 127.0.0.1 en la demostración; todas las interfaces en el servidor del equipo, para que entren desde otras PC. */
    static Portal arrancar(java.net.InetAddress direccion, int puerto, Path raiz, Map<String, Integer> micros) throws IOException {
        HttpServer s = HttpServer.create(new InetSocketAddress(direccion, puerto), 50);
        Portal p = new Portal(s, raiz, micros);
        s.createContext("/", p::atender);
        s.setExecutor(Executors.newFixedThreadPool(16));
        s.start();
        return p;
    }

    private void atender(HttpExchange ex) throws IOException {
        try (ex) {
            String ruta = ex.getRequestURI().getRawPath();
            for (var m : micros.entrySet()) {
                String prefijo = "/mssice-" + m.getKey();
                if (ruta.equals(prefijo) || ruta.startsWith(prefijo + "/")) {
                    reenviar(ex, m.getValue());
                    return;
                }
            }
            estatico(ex, ruta);
        } catch (IOException | RuntimeException e) {
            // El navegador cerró la conexión o el micro no respondió: se registra y se responde 502 si aún se puede.
            try {
                byte[] cuerpo = "{\"success\":false,\"code\":502,\"businessMessage\":\"El servicio no respondió. Revisa la ventana de SICE demo.\",\"errorCode\":\"BAD_GATEWAY\"}"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8);
                ex.getResponseHeaders().set("Content-Type", "application/json");
                ex.sendResponseHeaders(502, cuerpo.length);
                ex.getResponseBody().write(cuerpo);
            } catch (IOException | RuntimeException ignorada) {
                // Ya se habían mandado los encabezados.
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void reenviar(HttpExchange ex, int puerto) throws IOException, InterruptedException {
        URI destino = URI.create("http://127.0.0.1:" + puerto + ex.getRequestURI().getRawPath()
                + (ex.getRequestURI().getRawQuery() == null ? "" : "?" + ex.getRequestURI().getRawQuery()));
        byte[] cuerpo = ex.getRequestBody().readAllBytes();
        HttpRequest.Builder b = HttpRequest.newBuilder(destino).timeout(Duration.ofMinutes(3))
                .method(ex.getRequestMethod(), cuerpo.length == 0 ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(cuerpo));
        for (var h : ex.getRequestHeaders().entrySet()) {
            if (SIN_REENVIAR.contains(h.getKey().toLowerCase(Locale.ROOT))) continue;
            for (String v : h.getValue()) b.header(h.getKey(), v);
        }
        HttpResponse<InputStream> r = http.send(b.build(), HttpResponse.BodyHandlers.ofInputStream());
        for (var h : r.headers().map().entrySet()) {
            if (h.getKey().startsWith(":") || SIN_REENVIAR.contains(h.getKey().toLowerCase(Locale.ROOT))) continue;
            ex.getResponseHeaders().put(h.getKey(), List.copyOf(h.getValue()));
        }
        try (InputStream in = r.body()) {
            byte[] datos = in.readAllBytes();
            ex.sendResponseHeaders(r.statusCode(), datos.length == 0 ? -1 : datos.length);
            if (datos.length > 0) ex.getResponseBody().write(datos);
        }
    }

    private void estatico(HttpExchange ex, String ruta) throws IOException {
        String decodificada = java.net.URLDecoder.decode(ruta, java.nio.charset.StandardCharsets.UTF_8);
        Path archivo = raiz.resolve(decodificada.replaceFirst("^/+", "")).normalize();
        boolean esArchivo = archivo.startsWith(raiz) && Files.isRegularFile(archivo);
        String ext = extension(decodificada);
        if (!esArchivo) {
            // Un archivo con extensión que no existe es 404; una ruta de la SPA (/privado/proyectos) es index.html.
            if (!ext.isEmpty() && !ext.equals("html")) {
                ex.sendResponseHeaders(404, -1);
                return;
            }
            archivo = raiz.resolve("index.html");
            ext = "html";
        }
        byte[] datos = Files.readAllBytes(archivo);
        ex.getResponseHeaders().set("Content-Type", TIPOS.getOrDefault(ext, "application/octet-stream"));
        ex.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        if (ext.equals("html")) ex.getResponseHeaders().set("Cache-Control", "no-cache");
        ex.sendResponseHeaders(200, datos.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(datos);
        }
    }

    private static String extension(String ruta) {
        String nombre = ruta.substring(ruta.lastIndexOf('/') + 1);
        int punto = nombre.lastIndexOf('.');
        return punto < 0 ? "" : nombre.substring(punto + 1).toLowerCase(Locale.ROOT);
    }

    @Override
    public void close() {
        servidor.stop(0);
    }
}
