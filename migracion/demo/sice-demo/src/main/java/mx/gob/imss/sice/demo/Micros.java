package mx.gob.imss.sice.demo;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Arranca cada micro como un proceso de Java con el mismo JRE de la demo. En el paquete cada micro trae sus clases
 * ({@code app/micros/<nombre>/classes}), su clase principal ({@code main.txt}) y la lista de librerías que usa
 * ({@code lib.txt}); las librerías están una sola vez en {@code app/lib}. La salida de cada uno va a {@code datos/registros}.
 */
final class Micros implements AutoCloseable {

    record Micro(String nombre, int puerto, Map<String, String> variables) {
        String salud() {
            return "http://127.0.0.1:" + puerto + "/mssice-" + nombre + "/actuator/health";
        }
    }

    private final Rutas rutas;
    private final Map<String, Process> procesos = new LinkedHashMap<>();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).proxy(HttpClient.Builder.NO_PROXY).build();

    Micros(Rutas rutas) {
        this.rutas = rutas;
    }

    void arrancar(Micro m) throws IOException {
        Path dir = rutas.micros().resolve(m.nombre());
        String principal = Files.readString(dir.resolve("main.txt")).strip();
        List<String> cp = new ArrayList<>();
        cp.add(dir.resolve("classes").toString());
        for (String lib : Files.readAllLines(dir.resolve("lib.txt"))) if (!lib.isBlank()) cp.add(rutas.lib().resolve(lib.strip()).toString());
        // @archivo de argumentos: la línea de comandos de Windows no admite más de 32 767 caracteres. Diagonales normales: en el
        // archivo de argumentos la diagonal invertida es carácter de escape.
        Path argumentos = rutas.registros().resolve(m.nombre() + ".args");
        String classpath = cp.stream().map(p -> p.replace('\\', '/')).collect(Collectors.joining(java.io.File.pathSeparator));
        Files.writeString(argumentos, "-cp \"" + classpath + "\"\n", StandardCharsets.UTF_8);

        // Temporales y registro de Spring en datos/: la carpeta temporal del sistema puede ser de otro usuario o limpiarse sola.
        Path temporal = rutas.datos().resolve("tmp").resolve(m.nombre());
        Files.createDirectories(temporal);
        List<String> comando = new ArrayList<>(List.of(javaActual(), "-Xms64m", "-Xmx384m", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1",
                "-Xss512k", "-Dfile.encoding=UTF-8", "-Djava.io.tmpdir=" + temporal, "-Dsice.demo=" + m.nombre(), "@" + argumentos, principal));
        ProcessBuilder pb = new ProcessBuilder(comando);
        pb.environment().putAll(m.variables());
        pb.environment().put("LOG_FILE", rutas.registros().resolve(m.nombre() + "-spring.log").toString());
        pb.redirectErrorStream(true);
        pb.redirectOutput(ProcessBuilder.Redirect.to(rutas.registros().resolve(m.nombre() + ".log").toFile()));
        procesos.put(m.nombre(), pb.start());
        Files.writeString(rutas.registros().resolve(m.nombre() + ".pid"), Long.toString(procesos.get(m.nombre()).pid()));
    }

    /** Espera a que el micro responda 200 en /actuator/health. Si el proceso termina antes, avisa con su registro. */
    void esperar(Micro m, Duration limite) throws IOException, InterruptedException {
        long fin = System.nanoTime() + limite.toNanos();
        Process p = procesos.get(m.nombre());
        while (System.nanoTime() < fin) {
            if (!p.isAlive())
                throw new IllegalStateException("mssice-" + m.nombre() + " se detuvo al arrancar. Revisa datos\\registros\\" + m.nombre() + ".log");
            try {
                HttpResponse<Void> r = http.send(HttpRequest.newBuilder(URI.create(m.salud())).timeout(Duration.ofSeconds(3)).build(),
                        HttpResponse.BodyHandlers.discarding());
                if (r.statusCode() == 200) return;
            } catch (IOException e) {
                // Todavía no escucha.
            }
            Thread.sleep(1000);
        }
        throw new IllegalStateException("mssice-" + m.nombre() + " no respondió a tiempo. Revisa datos\\registros\\" + m.nombre() + ".log");
    }

    /** Detiene los micros de un arranque anterior que haya quedado abierto (la ventana se cerró sin que Java alcanzara a limpiar). */
    static void detenerAnteriores(Rutas rutas) {
        try (var archivos = Files.list(rutas.registros())) {
            for (Path pid : archivos.filter(f -> f.toString().endsWith(".pid")).toList()) {
                try {
                    long n = Long.parseLong(Files.readString(pid).strip());
                    ProcessHandle.of(n).filter(Micros::esMicroDeLaDemo)
                            .ifPresent(h -> {
                                Consola.paso("Deteniendo un micro que quedó abierto de la vez anterior (proceso " + n + ").");
                                h.destroyForcibly();
                            });
                } catch (IOException | NumberFormatException e) {
                    // Archivo viejo o ilegible: se ignora.
                }
                Files.deleteIfExists(pid);
            }
        } catch (IOException e) {
            // Sin registros todavía.
        }
    }

    /**
     * Si el proceso del archivo .pid sigue siendo un micro de la demo (y no otro programa que tomó ese número). En Linux se ve en
     * su línea de comandos; en Windows Java no puede leer la de otro proceso, así que basta con que sea el mismo java.exe de la
     * demo (el del jre de esta carpeta), que solo usan el lanzador y sus micros.
     */
    private static boolean esMicroDeLaDemo(ProcessHandle h) {
        ProcessHandle.Info info = h.info();
        if (info.commandLine().isPresent()) return info.commandLine().get().contains("-Dsice.demo=");
        return info.command().map(c -> Path.of(c).normalize().equals(Path.of(javaActual()).normalize())).orElse(false)
                && h.pid() != ProcessHandle.current().pid();
    }

    static String javaActual() {
        return ProcessHandle.current().info().command().orElse("java");
    }

    @Override
    public void close() {
        List<Process> lista = new ArrayList<>(procesos.values());
        java.util.Collections.reverse(lista);
        for (Process p : lista) p.destroy();
        for (Process p : lista) {
            try {
                if (!p.waitFor(8, java.util.concurrent.TimeUnit.SECONDS)) p.destroyForcibly();
            } catch (InterruptedException e) {
                p.destroyForcibly();
                Thread.currentThread().interrupt();
            }
        }
        procesos.clear();
    }
}
