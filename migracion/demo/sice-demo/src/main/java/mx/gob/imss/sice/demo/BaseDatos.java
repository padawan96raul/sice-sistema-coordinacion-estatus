package mx.gob.imss.sice.demo;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * PostgreSQL 16 embebido (binarios de zonky, de Maven Central) con la carpeta de datos en {@code datos/base}. Solo escucha en
 * 127.0.0.1. La primera vez crea la base sicesdds, el esquema estatus y los tres usuarios como en DS (sicedsowner, sicedsapp sin
 * DELETE, sicedslectura). Las contraseñas se generan en cada arranque y solo viven en memoria.
 */
final class BaseDatos implements AutoCloseable {

    static final String BASE = "sicesdds";
    private final EmbeddedPostgres pg;
    private final int puerto;

    private BaseDatos(EmbeddedPostgres pg, int puerto) {
        this.pg = pg;
        this.puerto = puerto;
    }

    static BaseDatos arrancar(Rutas rutas, int puerto, Map<String, String> claves) throws IOException, SQLException {
        EmbeddedPostgres pg = EmbeddedPostgres.builder()
                .setDataDirectory(rutas.pgDatos())
                .setCleanDataDirectory(false)
                .setOverrideWorkingDirectory(rutas.pgBinarios().toFile())
                .setPort(puerto)
                .setServerConfig("listen_addresses", "127.0.0.1")
                .setServerConfig("max_connections", "60")
                .setServerConfig("timezone", "UTC")
                .setRegisterShutdownHook(false)
                .setPGStartupWait(java.time.Duration.ofSeconds(60))
                .setOutputRedirector(java.lang.ProcessBuilder.Redirect.appendTo(rutas.registros().resolve("postgres.log").toFile()))
                .setErrorRedirector(java.lang.ProcessBuilder.Redirect.appendTo(rutas.registros().resolve("postgres.log").toFile()))
                .start();
        BaseDatos b = new BaseDatos(pg, puerto);
        b.preparar(claves);
        return b;
    }

    /**
     * Detiene el PostgreSQL de un arranque anterior que haya quedado abierto: si la ventana se cierra sin que Java alcance a
     * limpiar, la base sigue corriendo y el siguiente arranque diría «el puerto 15432 ya está en uso». Se usa el pg_ctl de los
     * mismos binarios, en modo fast (termina las conexiones y guarda en orden); un postmaster.pid viejo sin proceso no hace nada.
     */
    static void detenerAnterior(Rutas rutas) {
        if (!Files.exists(rutas.pgDatos().resolve("postmaster.pid"))) return;
        try (var carpetas = Files.list(rutas.pgBinarios())) {
            for (Path dir : carpetas.filter(Files::isDirectory).toList()) {
                Path pgCtl = dir.resolve("bin").resolve(System.getProperty("os.name").startsWith("Windows") ? "pg_ctl.exe" : "pg_ctl");
                if (!Files.isRegularFile(pgCtl)) continue;
                Process p = new ProcessBuilder(pgCtl.toString(), "stop", "-D", rutas.pgDatos().toString(), "-m", "fast", "-w", "-t", "60")
                        .redirectErrorStream(true)
                        .redirectOutput(ProcessBuilder.Redirect.appendTo(rutas.registros().resolve("postgres.log").toFile()))
                        .start();
                if (p.waitFor(70, TimeUnit.SECONDS) && p.exitValue() == 0)
                    Consola.paso("Se detuvo la base de datos que quedó abierta de la vez anterior.");
                return;
            }
        } catch (IOException e) {
            // Sin binarios todavía: no hay nada que detener.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void preparar(Map<String, String> claves) throws SQLException {
        try (Connection c = conectar("postgres", "postgres"); Statement s = c.createStatement()) {
            boolean existe;
            try (var rs = s.executeQuery("SELECT 1 FROM pg_database WHERE datname = '" + BASE + "'")) {
                existe = rs.next();
            }
            if (!existe) {
                s.execute("CREATE ROLE sicedsowner LOGIN");
                s.execute("CREATE ROLE sicedsapp LOGIN");
                s.execute("CREATE ROLE sicedslectura LOGIN");
                s.execute("CREATE DATABASE " + BASE + " OWNER sicedsowner ENCODING 'UTF8' TEMPLATE template0");
            }
            for (var e : claves.entrySet()) s.execute("ALTER ROLE " + e.getKey() + " PASSWORD '" + e.getValue() + "'");
            if (existe) return;
        }
        try (Connection c = conectar(BASE, "postgres"); Statement s = c.createStatement()) {
            s.execute("REVOKE ALL ON SCHEMA public FROM PUBLIC");
            s.execute("REVOKE ALL ON DATABASE " + BASE + " FROM PUBLIC");
            s.execute("CREATE SCHEMA estatus AUTHORIZATION sicedsowner");
            s.execute("GRANT CONNECT ON DATABASE " + BASE + " TO sicedsapp, sicedslectura");
            s.execute("GRANT USAGE ON SCHEMA estatus TO sicedsapp, sicedslectura");
            s.execute("ALTER DEFAULT PRIVILEGES FOR ROLE sicedsowner IN SCHEMA estatus GRANT SELECT, INSERT, UPDATE ON TABLES TO sicedsapp");
            s.execute("ALTER DEFAULT PRIVILEGES FOR ROLE sicedsowner IN SCHEMA estatus GRANT USAGE, SELECT ON SEQUENCES TO sicedsapp");
            s.execute("ALTER DEFAULT PRIVILEGES FOR ROLE sicedsowner IN SCHEMA estatus GRANT SELECT ON TABLES TO sicedslectura");
            s.execute("ALTER ROLE sicedsapp SET search_path TO estatus");
        }
    }

    Connection conectar(String base, String usuario) throws SQLException {
        return DriverManager.getConnection("jdbc:postgresql://127.0.0.1:" + puerto + "/" + base, usuario, "");
    }

    String url() {
        return "jdbc:postgresql://127.0.0.1:" + puerto + "/" + BASE + "?currentSchema=estatus";
    }

    @Override
    public void close() throws IOException {
        pg.close();
    }
}
