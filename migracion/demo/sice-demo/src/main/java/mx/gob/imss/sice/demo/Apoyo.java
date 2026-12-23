package mx.gob.imss.sice.demo;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;

/**
 * Modo «apoyo» para el Docker Compose de la demo ({@code java -jar sice-demo.jar --apoyo}): el directorio de prueba, el buzón
 * simulado y, cuando los micros responden, los datos de demostración. La base y los micros son otros contenedores.
 * Todo llega por variables de ambiente, sin valores por omisión: si falta una, se detiene diciendo cuál.
 */
final class Apoyo {

    private Apoyo() {
    }

    static void main() throws Exception {
        String clave = variable("SICE_DEMO_CLAVE");
        String jwt = variable("JWT_SECRET");
        String urlBd = variable("SICE_BD_URL");
        String usuarioBd = variable("SICE_BD_OWNER_USER");
        String claveBd = variable("SICE_BD_OWNER_PASSWORD");
        Path buzon = Path.of(variable("BUZON_RUTA"));
        String proyectos = variable("URL_PROYECTOS");
        String tfs = variable("URL_TFS");
        String envios = variable("URL_ENVIOS");
        List<String> todos = List.of(proyectos + "/mssice-proyectos", variable("URL_CUENTAS") + "/mssice-cuentas", tfs + "/mssice-tfs",
                envios + "/mssice-envios", variable("URL_EQUIPO") + "/mssice-equipo");

        Files.createDirectories(buzon);
        InetAddress todas = InetAddress.getByName("0.0.0.0");
        Directorio directorio = Directorio.arrancar(todas, 3890, Semilla.PERSONAS.stream().map(Semilla.Persona::usuario).toList(), clave);
        BuzonSimulado correo = BuzonSimulado.arrancar(todas, 2525, buzon);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            directorio.close();
            try {
                correo.close();
            } catch (java.io.IOException e) {
                // Se está cerrando el contenedor.
            }
        }));
        Consola.paso("Directorio de prueba (3890) y buzón simulado (2525) listos. Esperando a los micros…");

        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).proxy(HttpClient.Builder.NO_PROXY).build();
        for (String base : todos) {
            long fin = System.nanoTime() + Duration.ofMinutes(10).toNanos();
            while (true) {
                try {
                    if (http.send(HttpRequest.newBuilder(URI.create(base + "/actuator/health")).timeout(Duration.ofSeconds(3)).build(),
                            HttpResponse.BodyHandlers.discarding()).statusCode() == 200) break;
                } catch (java.io.IOException e) {
                    // Todavía no responde.
                }
                if (System.nanoTime() > fin) throw new IllegalStateException(base + " no respondió en 10 minutos.");
                Thread.sleep(2000);
            }
        }
        Semilla.Conexion conexion = () -> DriverManager.getConnection(urlBd, usuarioBd, claveBd);
        if (Semilla.haceFalta(conexion)) new Semilla(jwt, proyectos, tfs, envios).sembrar(conexion);
        else Consola.paso("La base ya tiene datos: no se vuelven a sembrar.");
        Consola.paso("SICE demo listo. Usuarios: ana.demo, luis.demo, sofia.demo (operativos) y jefa.demo, con la clave de SICE_DEMO_CLAVE.");
        new CountDownLatch(1).await();
    }

    private static String variable(String nombre) {
        String v = System.getenv(nombre);
        if (v == null || v.isBlank()) {
            Consola.error("Falta la variable de ambiente " + nombre + ".");
            System.exit(2);
        }
        return v;
    }
}
