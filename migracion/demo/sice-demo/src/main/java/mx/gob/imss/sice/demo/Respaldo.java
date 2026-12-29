package mx.gob.imss.sice.demo;

import org.postgresql.PGConnection;
import org.postgresql.copy.CopyManager;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Respaldo de la base de SICE servidor sin detenerlo. La copia es lógica: cada tabla del esquema {@code estatus} con
 * {@code COPY ... TO STDOUT}, todas dentro de una transacción REPEATABLE READ de solo lectura, así la foto es consistente aunque el
 * equipo esté trabajando. Va en un zip con un {@code manifiesto.properties} (versión de las migraciones y renglones por tabla) y a su
 * lado un {@code .sha256} con el formato de {@code sha256sum}. Los binarios embebidos de PostgreSQL no traen {@code pg_dump}; por eso se
 * hace con el driver.
 * <p>
 * No lleva la llave de las contraseñas del Instituto ({@code llave-credenciales.key}): sin ella las contraseñas cifradas del respaldo no
 * sirven de nada. Si se restaura en una PC con otra llave, cada persona vuelve a capturar la suya (SICE lo trata como rechazo).
 * <p>
 * La retención no borra (regla 11 del Instituto): los respaldos que sobran se mueven a {@code _to_delete} dentro de la misma carpeta.
 */
final class Respaldo {

    static final String PREFIJO = "sice-respaldo-";
    private static final Pattern NOMBRE = Pattern.compile("^" + PREFIJO + "(\\d{8})-(\\d{6})(-[a-z-]+)?\\.zip$");
    private static final DateTimeFormatter SELLO = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final String MANIFIESTO = "manifiesto.properties";
    private static final String HISTORIAL = "flyway_schema_history";
    static final int FORMATO = 1;

    private Respaldo() {
    }

    /** Resultado de un respaldo: el zip y cuántos renglones llevó en total. */
    record Hecho(Path archivo, String sha256, long renglones, int tablas) {
    }

    /**
     * Respalda la base en {@code carpeta}, verifica el zip contra su SHA-256 y aplica la retención.
     *
     * @param motivo sufijo del nombre («antes-de-restaurar») o null
     */
    static Hecho respaldar(Semilla.Conexion conexion, Path carpeta, String motivo, int conservar) throws IOException, SQLException {
        Files.createDirectories(carpeta);
        String nombre = PREFIJO + LocalDateTime.now().format(SELLO) + (motivo == null ? "" : "-" + motivo) + ".zip";
        Path destino = carpeta.resolve(nombre);
        Path parcial = carpeta.resolve(nombre + ".parcial");
        Properties manifiesto = new Properties();
        long total = 0;
        int tablas;
        try (Connection c = conexion.abrir(); OutputStream archivo = Files.newOutputStream(parcial); ZipOutputStream zip = new ZipOutputStream(archivo)) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                s.execute("SET TRANSACTION ISOLATION LEVEL REPEATABLE READ, READ ONLY");
            }
            List<String> lista = tablas(c);
            if (lista.isEmpty()) throw new IOException("La base todavía no tiene tablas: no hay nada que respaldar.");
            CopyManager copia = c.unwrap(PGConnection.class).getCopyAPI();
            for (String t : lista) {
                zip.putNextEntry(new ZipEntry("tablas/" + t + ".copy"));
                ContarSalida contada = new ContarSalida(zip);
                long n = copia.copyOut("COPY estatus." + t + " TO STDOUT (FORMAT text, ENCODING 'UTF8')", contada);
                zip.closeEntry();
                manifiesto.setProperty("tabla." + t, Long.toString(n));
                total += n;
            }
            tablas = lista.size();
            manifiesto.setProperty("formato", Integer.toString(FORMATO));
            manifiesto.setProperty("fecha", LocalDateTime.now().toString());
            manifiesto.setProperty("version", version(c));
            manifiesto.setProperty("tablas", String.join(",", lista));
            c.rollback();
            zip.putNextEntry(new ZipEntry(MANIFIESTO));
            StringWriter w = new StringWriter();
            manifiesto.store(w, "SICE · respaldo de la base (esquema estatus). No lleva la llave de las contraseñas del Instituto.");
            zip.write(w.toString().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        } catch (IOException | SQLException | RuntimeException e) {
            Files.deleteIfExists(parcial);
            throw e;
        }
        Files.move(parcial, destino, StandardCopyOption.ATOMIC_MOVE);
        String hash = sha256(destino);
        Files.writeString(carpeta.resolve(nombre + ".sha256"), hash + " *" + nombre + "\n", StandardCharsets.US_ASCII);
        verificar(destino);
        retener(carpeta, conservar);
        return new Hecho(destino, hash, total, tablas);
    }

    /** El SHA-256 del zip coincide con su .sha256 y el manifiesto se lee completo. Lanza si algo no cuadra. */
    static Properties verificar(Path zip) throws IOException {
        Path lado = zip.resolveSibling(zip.getFileName() + ".sha256");
        if (!Files.isRegularFile(lado)) throw new IOException("Falta " + lado.getFileName() + " junto al respaldo: no se puede comprobar que esté completo.");
        String esperado = Files.readString(lado, StandardCharsets.US_ASCII).trim().split("\\s+")[0].toLowerCase();
        String real = sha256(zip);
        if (!real.equals(esperado)) throw new IOException("El respaldo " + zip.getFileName() + " no coincide con su SHA-256: está dañado o incompleto.");
        Map<String, byte[]> entradas = leer(zip, true);
        byte[] m = entradas.get(MANIFIESTO);
        if (m == null) throw new IOException("El respaldo " + zip.getFileName() + " no trae su manifiesto.");
        Properties p = new Properties();
        p.load(new StringReader(new String(m, StandardCharsets.UTF_8)));
        if (!Integer.toString(FORMATO).equals(p.getProperty("formato")))
            throw new IOException("El respaldo " + zip.getFileName() + " es de un formato que esta versión no conoce.");
        for (String t : p.getProperty("tablas", "").split(","))
            if (!entradas.containsKey("tablas/" + t + ".copy")) throw new IOException("Al respaldo le falta la tabla " + t + ".");
        return p;
    }

    /**
     * Restaura un respaldo sobre la base actual. Exige la misma versión de migraciones (las tablas las crea SICE al abrir). Antes hace
     * un respaldo «antes-de-restaurar» del estado actual, para poder regresar. Todo va en una transacción: si algo falla, no cambia nada.
     */
    static Hecho restaurar(Semilla.Conexion conexion, Path zip, Path carpeta, int conservar) throws IOException, SQLException {
        Properties p = verificar(zip);
        String version = p.getProperty("version");
        try (Connection c = conexion.abrir()) {
            List<String> actuales = tablas(c);
            if (actuales.isEmpty())
                throw new IOException("Esta base todavía no tiene tablas. Abre SICE servidor una vez (crea las tablas), ciérralo y vuelve a restaurar.");
            String actual = version(c);
            if (!actual.equals(version))
                throw new IOException("El respaldo es de la versión " + version + " de la base y esta instalación tiene la " + actual
                        + ". Restaúralo con el paquete de SICE de la misma versión.");
        }
        Hecho antes = respaldar(conexion, carpeta, "antes-de-restaurar", conservar);
        Consola.paso("Respaldo del estado actual (por si hay que regresar): " + antes.archivo());

        Map<String, byte[]> entradas = leer(zip, false);
        List<String> lista = new ArrayList<>(List.of(p.getProperty("tablas").split(",")));
        lista.remove(HISTORIAL);
        long total = 0;
        try (Connection c = conexion.abrir()) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                // Sin disparadores ni revisión de llaves foráneas mientras se carga: el orden de las tablas ya no importa.
                s.execute("SET LOCAL session_replication_role = replica");
                s.execute("TRUNCATE " + String.join(", ", lista.stream().map(t -> "estatus." + t).toList()));
            }
            CopyManager copia = c.unwrap(PGConnection.class).getCopyAPI();
            for (String t : lista) {
                long n = copia.copyIn("COPY estatus." + t + " FROM STDIN (FORMAT text, ENCODING 'UTF8')",
                        new ByteArrayInputStream(entradas.get("tablas/" + t + ".copy")));
                long esperado = Long.parseLong(p.getProperty("tabla." + t, "-1"));
                if (n != esperado) throw new IOException("La tabla " + t + " cargó " + n + " renglones y el respaldo dice " + esperado + ".");
                total += n;
            }
            reiniciarSecuencias(c, lista);
            c.commit();
        }
        return new Hecho(zip, sha256(zip), total, lista.size());
    }

    /** Hay un respaldo (completo, no el de antes de restaurar) con fecha de hoy. */
    static boolean hayDeHoy(Path carpeta) throws IOException {
        if (!Files.isDirectory(carpeta)) return false;
        String hoy = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        try (Stream<Path> s = Files.list(carpeta)) {
            return s.map(x -> NOMBRE.matcher(x.getFileName().toString()))
                    .anyMatch(m -> m.matches() && m.group(1).equals(hoy) && m.group(3) == null);
        }
    }

    /** Deja los {@code conservar} más recientes; los demás (con su .sha256) van a {@code _to_delete}. */
    static void retener(Path carpeta, int conservar) throws IOException {
        List<Path> todos;
        try (Stream<Path> s = Files.list(carpeta)) {
            todos = s.filter(x -> NOMBRE.matcher(x.getFileName().toString()).matches()).sorted().toList();
        }
        if (todos.size() <= conservar) return;
        Path papelera = carpeta.resolve("_to_delete");
        Files.createDirectories(papelera);
        for (Path viejo : todos.subList(0, todos.size() - conservar)) {
            Files.move(viejo, papelera.resolve(viejo.getFileName()), StandardCopyOption.REPLACE_EXISTING);
            Path lado = viejo.resolveSibling(viejo.getFileName() + ".sha256");
            if (Files.exists(lado)) Files.move(lado, papelera.resolve(lado.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // ------------------------------------------------------------------ apoyo

    private static List<String> tablas(Connection c) throws SQLException {
        List<String> lista = new ArrayList<>();
        try (Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT tablename FROM pg_tables WHERE schemaname = 'estatus' ORDER BY tablename")) {
            while (rs.next()) lista.add(rs.getString(1));
        }
        for (String t : lista)
            if (!t.matches("[a-z0-9_]+")) throw new SQLException("Nombre de tabla inesperado en el esquema estatus: " + t);
        return lista;
    }

    private static String version(Connection c) throws SQLException {
        try (Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT coalesce(max(version::int), 0) FROM estatus." + HISTORIAL + " WHERE success AND version IS NOT NULL")) {
            rs.next();
            return "V" + rs.getInt(1);
        } catch (SQLException e) {
            throw new SQLException("No se pudo leer la versión de la base (" + HISTORIAL + "): " + e.getMessage(), e);
        }
    }

    /** Las identidades y secuencias siguen después del mayor id cargado, para que el siguiente alta no choque. */
    private static void reiniciarSecuencias(Connection c, List<String> lista) throws SQLException {
        Map<String, String> columnas = new LinkedHashMap<>();
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("""
                SELECT table_name, column_name FROM information_schema.columns
                 WHERE table_schema = 'estatus' AND (is_identity = 'YES' OR column_default LIKE 'nextval(%')
                """)) {
            while (rs.next()) columnas.put(rs.getString(1) + "." + rs.getString(2), rs.getString(1));
        }
        try (Statement s = c.createStatement()) {
            for (String tc : columnas.keySet()) {
                String tabla = tc.substring(0, tc.indexOf('.'));
                String col = tc.substring(tc.indexOf('.') + 1);
                if (!lista.contains(tabla) || !col.matches("[a-z0-9_]+")) continue;
                s.execute("SELECT setval(pg_get_serial_sequence('estatus." + tabla + "', '" + col + "'), "
                        + "coalesce((SELECT max(" + col + ") FROM estatus." + tabla + "), 0) + 1, false)");
            }
        }
    }

    private static Map<String, byte[]> leer(Path zip, boolean soloRevisar) throws IOException {
        Map<String, byte[]> entradas = new LinkedHashMap<>();
        try (ZipInputStream z = new ZipInputStream(new BufferedInputStream(Files.newInputStream(zip)))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                String n = e.getName();
                if (!n.equals(MANIFIESTO) && !n.matches("tablas/[a-z0-9_]+\\.copy")) throw new IOException("Entrada inesperada en el respaldo: " + n);
                if (soloRevisar && !n.equals(MANIFIESTO)) {
                    z.transferTo(OutputStream.nullOutputStream());
                    entradas.put(n, new byte[0]);
                } else {
                    ByteArrayOutputStream b = new ByteArrayOutputStream();
                    z.transferTo(b);
                    entradas.put(n, b.toByteArray());
                }
            }
        }
        return entradas;
    }

    static String sha256(Path archivo) throws IOException {
        try (InputStream in = new BufferedInputStream(Files.newInputStream(archivo))) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** No deja que CopyManager cierre el zip al terminar una tabla. */
    private static final class ContarSalida extends OutputStream {
        private final OutputStream destino;

        ContarSalida(OutputStream destino) {
            this.destino = destino;
        }

        @Override public void write(int b) throws IOException { destino.write(b); }
        @Override public void write(byte[] b, int off, int len) throws IOException { destino.write(b, off, len); }
        @Override public void close() { }
    }
}
