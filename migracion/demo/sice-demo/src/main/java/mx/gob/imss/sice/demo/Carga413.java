package mx.gob.imss.sice.demo;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.text.Normalizer;

/**
 * Carga de los datos de la 4.13 (un {@code estatus.db} y su carpeta {@code adjuntos}) en la base de SICE servidor: port de
 * {@code docs/migracion/carga/cargar_4_13.py}, que sigue {@code docs/migracion/mapeo-carga-4.13.md}, para que el jefe la haga
 * desde el paquete sin instalar Python (mejora del 29/12/2026).
 *
 * <p>Diferencias con el script, porque aquí la base es la del servidor del equipo:
 * <ul>
 *   <li>El usuario de la 4.13 queda como usuario de SICE (no hay Directorio Activo); {@code --mapa-cuentas} es opcional. Las
 *       cuentas llegan sin contraseña (la 4.13 guardaba otra huella): el jefe les da una temporal con «Restablecer contraseña».</li>
 *   <li>Se lee una copia del {@code estatus.db}, hecha aquí, en solo lectura.</li>
 *   <li>Una copia ya cargada no se vuelve a cargar (duplicaría los proyectos): queda su huella en {@code sicep_parametro}.</li>
 *   <li>Tampoco se cargan los parámetros que solo usaba la app de la 4.13 en la PC (Outlook, modo de prueba, humo).</li>
 * </ul>
 * Una transacción: si algo falla, la base queda como estaba. Sin {@code ejecutar} es simulación (rollback y sin copiar archivos).
 */
final class Carga413 {

    static final ZoneId ZONA = ZoneId.of("America/Mexico_City");
    static final String QUIEN = "MIGRACION";
    static final String CUENTA_MIGRACION = "migracion";
    static final String PROYECTO_ELIMINADO = "Proyectos eliminados (migración)";
    static final String AMBIENTE = "EQUIPO";
    private static final Pattern HORA = Pattern.compile("([01][0-9]|2[0-3]):[0-5][0-9]");
    private static final Pattern USUARIO_SICE = Pattern.compile("^[a-z0-9][a-z0-9._-]{0,49}$");
    private static final String ESTADOS_DISENADO_DEFAULT = "Ready, Closed, Listo, Cerrado, Diseñado, Design Complete";
    /** De config no se cargan: secretos, rutas de la PC, marcas de la demo y lo que solo usaba la app de la 4.13 en la PC. */
    static final Set<String> CONFIG_EXCLUIDA = Set.of("clave_sesion", "equipo_carpeta", "equipo_ultima_pub", "demo_preparado", "demo_version",
            "humo_ultimo", "outlook_modo", "metodo_envio", "modo_prueba");
    private static final Map<String, String> ESTADO_TAREA = Map.of("Concluido", "concluido", "En proceso", "en_proceso", "Pendiente", "pendiente",
            "Bloqueado", "bloqueado", "Cancelado", "cancelado");
    private static final Map<String, String> SALUDO = Map.of("auto", "auto", "Buenos días", "buenos_dias", "Buenas tardes", "buenas_tardes",
            "Buenas noches", "buenas_noches");
    private static final Map<String, String> DISPARO = Map.of("manual", "manual", "programado", "programado", "prueba a mí", "prueba_propia");
    private static final Map<String, String> ESTADO_ENVIO = Map.of("enviado", "enviado", "borrador", "borrador", "modo prueba", "modo_prueba",
            "error", "error");
    private static final Map<String, String> MIME = Map.of(".png", "image/png", ".jpg", "image/jpeg", ".jpeg", "image/jpeg",
            ".xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", ".csv", "text/csv");

    /** Lo que decide la persona. {@code migrarHuerfanos} no tiene valor por omisión (H-10): lo elige quien carga. */
    record Opciones(Path sqlite, Path adjuntos, Path nfs, boolean migrarHuerfanos, Map<String, String> mapa, boolean ejecutar) {
    }

    /** Conteos por tabla de la 4.13, avisos y si se hizo commit. */
    static final class Reporte {
        final Map<String, Integer> leidas = new TreeMap<>();
        final Map<String, Integer> cargadas = new TreeMap<>();
        final Map<String, Map<String, Integer>> omitidas = new TreeMap<>();
        final List<String> avisos = new ArrayList<>();
        boolean ejecutado;

        void omitir(String tabla, String motivo) {
            omitidas.computeIfAbsent(tabla, k -> new LinkedHashMap<>()).merge(motivo, 1, Integer::sum);
        }

        void cargada(String tabla) {
            cargadas.merge(tabla, 1, Integer::sum);
        }

        List<String> lineas() {
            List<String> l = new ArrayList<>();
            l.add(ejecutado ? "Modo: CARGA HECHA (commit)" : "Modo: SIMULACIÓN (nada se guardó ni se copió)");
            l.add(String.format("%-22s %7s %9s  %s", "tabla de la 4.13", "leídas", "cargadas", "omitidas"));
            Set<String> todas = new TreeSet<>(leidas.keySet());
            todas.addAll(cargadas.keySet());
            todas.addAll(omitidas.keySet());
            for (String t : todas) {
                Map<String, Integer> om = omitidas.getOrDefault(t, Map.of());
                String texto = om.isEmpty() ? "-" : String.join(", ", om.entrySet().stream().map(e -> e.getKey() + ": " + e.getValue()).toList());
                l.add(String.format("%-22s %7d %9d  %s", t, leidas.getOrDefault(t, 0), cargadas.getOrDefault(t, 0), texto));
            }
            for (String a : avisos) l.add("AVISO: " + a);
            return l;
        }
    }

    private record Archivo(Path origen, Path destino, String sha) {
    }

    private final Connection pg;
    private final Connection lite;
    private final Opciones o;
    private final Reporte r = new Reporte();
    private final Map<String, Integer> cat = new HashMap<>();
    private final Map<Long, Long> cuentaDeUsuario = new HashMap<>();
    private final Map<String, Long> cuentaDeLogin = new HashMap<>();
    private final Map<Long, Long> proyecto = new HashMap<>();
    private final List<Archivo> archivos = new ArrayList<>();
    private Long cuentaMigracion;
    private Long proyectoEliminado;

    private Carga413(Connection pg, Connection lite, Opciones o) {
        this.pg = pg;
        this.lite = lite;
        this.o = o;
    }

    /**
     * Carga la copia. La conexión a PostgreSQL es la del dueño de la base del servidor; el esquema es {@code estatus}.
     *
     * @param copias carpeta donde se deja la copia de trabajo del {@code estatus.db}
     */
    static Reporte cargar(Semilla.Conexion conexion, Opciones o, Path copias) throws IOException, SQLException {
        if (!Files.isRegularFile(o.sqlite())) throw new IOException("No existe " + o.sqlite() + ".");
        String huella = sha256(o.sqlite());
        Files.createDirectories(copias);
        // Se trabaja sobre una copia: la 4.13 puede seguir abierta en esa PC y su archivo no se toca.
        Path copia = copias.resolve("estatus-4.13-" + huella.substring(0, 12) + ".db");
        Files.copy(o.sqlite(), copia, StandardCopyOption.REPLACE_EXISTING);
        try (Connection lite = abrirSqlite(copia); Connection pg = conexion.abrir()) {
            pg.setAutoCommit(false);
            try (var s = pg.createStatement()) {
                s.execute("SET search_path = estatus");
            }
            Carga413 c = new Carga413(pg, lite, o);
            try {
                c.exigirBase();
                c.exigirNoCargada(huella);
                c.todo();
                if (o.ejecutar()) {
                    c.marcarCargada(huella);
                    c.copiarArchivos();
                    pg.commit();
                    c.r.ejecutado = true;
                } else {
                    pg.rollback();
                }
            } catch (IOException | SQLException | RuntimeException e) {
                pg.rollback();
                throw e;
            }
            if (o.ejecutar() && !c.archivos.isEmpty())
                c.r.avisos.add(c.archivos.size() + " archivo(s) copiados a " + o.nfs() + " y comprobados con su SHA-256.");
            return c.r;
        } finally {
            Files.deleteIfExists(copia);
        }
    }

    /** Antes de respaldar: si esta copia ya se cargó, el mensaje de por qué no se carga otra vez; si no, null. */
    static String yaCargada(Semilla.Conexion conexion, Path sqlite) throws IOException, SQLException {
        try (Connection pg = conexion.abrir();
             PreparedStatement p = pg.prepareStatement("SELECT ref_valor FROM estatus.sicep_parametro WHERE cve_parametro = ? AND stp_baja IS NULL")) {
            p.setString(1, clave(sha256(sqlite)));
            try (ResultSet rs = p.executeQuery()) {
                return rs.next() ? "Esta copia de la 4.13 ya se cargó (" + rs.getString(1) + "). Cargarla otra vez duplicaría sus proyectos." : null;
            }
        } catch (SQLException e) {
            return null; // sin tablas todavía: lo dice exigirBase al cargar
        }
    }

    private static Connection abrirSqlite(Path copia) throws SQLException {
        org.sqlite.SQLiteConfig cfg = new org.sqlite.SQLiteConfig();
        cfg.setReadOnly(true);
        return DriverManager.getConnection("jdbc:sqlite:" + copia.toAbsolutePath(), cfg.toProperties());
    }

    // ------------------------------------------------------------------ apoyo

    private void exigirBase() throws SQLException, IOException {
        try (PreparedStatement p = pg.prepareStatement("SELECT to_regclass('estatus.sicet_cuenta') IS NOT NULL"); ResultSet rs = p.executeQuery()) {
            rs.next();
            if (!rs.getBoolean(1)) throw new IOException("La base de SICE servidor aún no tiene sus tablas: abre SICE servidor una vez, ciérralo y vuelve a cargar.");
        }
    }

    private void exigirNoCargada(String huella) throws SQLException, IOException {
        Object[] f = uno("SELECT ref_valor FROM sicep_parametro WHERE cve_parametro = ? AND stp_baja IS NULL", clave(huella));
        if (f != null)
            throw new IOException("Esta copia de la 4.13 ya se cargó (" + f[0] + "). Cargarla otra vez duplicaría sus proyectos.");
    }

    private static String clave(String huella) {
        return "carga_4_13_" + huella.substring(0, 40);
    }

    private void marcarCargada(String huella) throws SQLException {
        ejecutar("INSERT INTO sicep_parametro (cve_parametro, ref_valor, cve_usuario_alta) VALUES (?, ?, ?)", clave(huella),
                "cargada el " + LocalDateTime.now(ZONA).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) + " desde " + o.sqlite().getFileName(), QUIEN);
    }

    private Object[] uno(String sql, Object... args) throws SQLException {
        try (PreparedStatement p = preparar(sql, args); ResultSet rs = p.execute() ? p.getResultSet() : null) {
            if (rs == null || !rs.next()) return null;
            Object[] fila = new Object[rs.getMetaData().getColumnCount()];
            for (int i = 0; i < fila.length; i++) fila[i] = rs.getObject(i + 1);
            return fila;
        }
    }

    private void ejecutar(String sql, Object... args) throws SQLException {
        try (PreparedStatement p = preparar(sql, args)) {
            p.execute();
        }
    }

    private PreparedStatement preparar(String sql, Object... args) throws SQLException {
        PreparedStatement p = pg.prepareStatement(sql);
        for (int i = 0; i < args.length; i++) {
            Object v = args[i] instanceof Json j ? j.texto() : args[i];
            if (v == null) p.setNull(i + 1, java.sql.Types.OTHER);
            else p.setObject(i + 1, v);
        }
        return p;
    }

    /** Un texto ya validado como JSON: va con CAST a jsonb. */
    private record Json(String texto) {
    }

    /** INSERT con auditoría; devuelve el id generado. */
    private long alta(String tabla, Map<String, Object> datos) throws SQLException {
        List<String> cols = new ArrayList<>(datos.keySet());
        cols.add("cve_usuario_alta");
        List<Object> valores = new ArrayList<>(datos.values());
        valores.add(QUIEN);
        StringBuilder marcas = new StringBuilder();
        for (Object v : valores) marcas.append(marcas.isEmpty() ? "" : ", ").append(v instanceof Json ? "CAST(? AS jsonb)" : "?");
        String id = "id_" + tabla.substring(tabla.indexOf('_') + 1);
        Object[] f = uno("INSERT INTO " + tabla + " (" + String.join(", ", cols) + ") VALUES (" + marcas + ") RETURNING " + id, valores.toArray());
        return ((Number) f[0]).longValue();
    }

    private int idCat(String mn, String cve) throws SQLException {
        Integer id = cat.get(mn + "|" + cve);
        if (id == null) {
            Object[] f = uno("SELECT id_" + mn + " FROM sicec_" + mn + " WHERE cve_" + mn + " = ? AND stp_baja IS NULL", cve);
            if (f == null) throw new SQLException("Falta la clave '" + cve + "' en sicec_" + mn + ": la base no tiene sus catálogos.");
            id = ((Number) f[0]).intValue();
            cat.put(mn + "|" + cve, id);
        }
        return id;
    }

    private List<Map<String, Object>> filas(String tabla) throws SQLException {
        try (PreparedStatement p = lite.prepareStatement("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?")) {
            p.setString(1, tabla);
            try (ResultSet rs = p.executeQuery()) {
                if (!rs.next()) return List.of();
            }
        }
        List<Map<String, Object>> salida = new ArrayList<>();
        try (var s = lite.createStatement(); ResultSet rs = s.executeQuery("config".equals(tabla) ? "SELECT * FROM config" : "SELECT * FROM " + tabla + " ORDER BY id")) {
            ResultSetMetaData md = rs.getMetaData();
            while (rs.next()) {
                Map<String, Object> f = new HashMap<>();
                for (int i = 1; i <= md.getColumnCount(); i++) f.put(md.getColumnName(i).toLowerCase(Locale.ROOT), rs.getObject(i));
                salida.add(f);
            }
        }
        r.leidas.merge(tabla, salida.size(), Integer::sum);
        return salida;
    }

    private static String s(Map<String, Object> f, String col) {
        Object v = f.get(col);
        return v == null ? null : v.toString();
    }

    private static String sv(Map<String, Object> f, String col) {
        String v = s(f, col);
        return v == null ? "" : v;
    }

    private static Long n(Map<String, Object> f, String col) {
        Object v = f.get(col);
        if (v instanceof Number x) return x.longValue();
        if (v == null || v.toString().isBlank()) return null;
        try {
            return Long.valueOf(v.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer entero(Map<String, Object> f, String col) {
        Long v = n(f, col);
        return v == null ? null : v.intValue();
    }

    /** Verdadero de SQLite: un número distinto de 0 (como bool() de Python sobre un entero). */
    private static boolean b(Map<String, Object> f, String col) {
        Object v = f.get(col);
        if (v instanceof Number x) return x.longValue() != 0;
        return v != null && !v.toString().isEmpty() && !v.toString().equals("0");
    }

    private static String recortar(String v, int max) {
        return v == null ? null : v.length() > max ? v.substring(0, max) : v;
    }

    private static String vacioANull(String v) {
        return v == null || v.isEmpty() ? null : v;
    }

    /** Texto de fecha de la 4.13 (hora local de México) → con zona, o null. */
    static OffsetDateTime ts(String valor) {
        if (valor == null || valor.isEmpty()) return null;
        String v = valor.length() > 19 ? valor.substring(0, 19) : valor;
        for (String fmt : new String[]{"yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm:ss"}) {
            try {
                return LocalDateTime.parse(v, DateTimeFormatter.ofPattern(fmt)).atZone(ZONA).toOffsetDateTime();
            } catch (RuntimeException e) {
                // siguiente formato
            }
        }
        try {
            return LocalDate.parse(v, DateTimeFormatter.ofPattern("yyyy-MM-dd")).atStartOfDay(ZONA).toOffsetDateTime();
        } catch (RuntimeException e) {
            return null;
        }
    }

    static LocalDate fecha(String valor) {
        OffsetDateTime d = ts(valor);
        return d == null ? null : d.atZoneSameInstant(ZONA).toLocalDate();
    }

    /** JSON de la 4.13: si PostgreSQL no lo acepta, nulo y aviso (como json_o_none). Se prueba en un savepoint. */
    private Json json(String valor, String donde) throws SQLException {
        if (valor == null || valor.isEmpty()) return null;
        Savepoint sp = pg.setSavepoint();
        try (PreparedStatement p = pg.prepareStatement("SELECT CAST(? AS jsonb)")) {
            p.setString(1, valor);
            p.execute();
            pg.releaseSavepoint(sp);
            return new Json(valor);
        } catch (SQLException e) {
            pg.rollback(sp);
            r.avisos.add(donde + ": no es JSON válido; se carga nulo");
            return null;
        }
    }

    /** «titulo | url» por línea → arreglo JSON (mapeo, H-13). */
    static String dashboardsJson(String texto) {
        List<String> filas = new ArrayList<>();
        for (String linea : (texto == null ? "" : texto).split("\\R")) {
            if (linea.isBlank()) continue;
            int i = linea.indexOf('|');
            String titulo = i < 0 ? linea : linea.substring(0, i);
            String url = i < 0 ? "" : linea.substring(i + 1);
            filas.add("{\"titulo\": " + cadenaJson(titulo.strip()) + ", \"url\": " + cadenaJson(url.strip()) + "}");
        }
        return filas.isEmpty() ? null : "[" + String.join(", ", filas) + "]";
    }

    static String cadenaJson(String v) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : v.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
                }
            }
        }
        return b.append('"').toString();
    }

    /** Destinatario: nombre (o null) y correo en minúsculas. */
    record Correo(String nombre, String correo) {
    }

    /**
     * Como separar_correos() de la 4.13 (getaddresses de Python): «;» y saltos de línea cuentan como coma; «Nombre &lt;correo&gt;»
     * o solo el correo; sin repetidos. Una coma entre comillas no separa.
     */
    static List<Correo> correos(String texto) {
        String t = (texto == null ? "" : texto).replace(';', ',').replace('\n', ',').replace('\r', ',');
        List<String> partes = new ArrayList<>();
        StringBuilder act = new StringBuilder();
        boolean comillas = false;
        int angulo = 0;
        for (char c : t.toCharArray()) {
            if (c == '"') comillas = !comillas;
            else if (c == '<' && !comillas) angulo++;
            else if (c == '>' && !comillas && angulo > 0) angulo--;
            if (c == ',' && !comillas && angulo == 0) {
                partes.add(act.toString());
                act.setLength(0);
            } else act.append(c);
        }
        partes.add(act.toString());
        Set<String> vistos = new HashSet<>();
        List<Correo> salida = new ArrayList<>();
        for (String p : partes) {
            String nombre = null;
            String correo;
            int a = p.indexOf('<');
            int z = p.lastIndexOf('>');
            if (a >= 0 && z > a) {
                correo = p.substring(a + 1, z);
                nombre = p.substring(0, a).strip().replaceAll("^\"|\"$", "").strip();
            } else {
                correo = p.replace("\"", "");
            }
            correo = correo.strip().toLowerCase(Locale.ROOT);
            if (!correo.isEmpty() && vistos.add(correo)) salida.add(new Correo(nombre == null || nombre.isEmpty() ? null : nombre, correo));
        }
        return salida;
    }

    private static Set<String> conjunto(String texto) {
        Set<String> c = new HashSet<>();
        for (String x : (texto == null ? "" : texto).split(",")) if (!x.isBlank()) c.add(x.strip().toLowerCase(Locale.ROOT));
        return c;
    }

    /** Último tramo de una ruta escrita con / o \. Sin {@code Path}: con un sistema sin UTF-8, Path rechaza «ñ». */
    static String nombreBase(String ruta) {
        String r = ruta == null ? "" : ruta;
        return r.substring(Math.max(r.lastIndexOf('/'), r.lastIndexOf('\\')) + 1);
    }

    static String nombreSeguro(String nombre) {
        String base = nombreBase(nombre);
        base = Normalizer.normalize(base, Normalizer.Form.NFKD).replaceAll("[^\\x00-\\x7F]", "");
        base = base.replaceAll("[^A-Za-z0-9._-]+", "_").replaceAll("^[._]+|[._]+$", "");
        return base.isEmpty() ? "archivo" : base;
    }

    static String sha256(Path ruta) throws IOException {
        try (InputStream in = Files.newInputStream(ruta)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[1 << 16];
            for (int n; (n = in.read(buf)) > 0; ) md.update(buf, 0, n);
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** CSV «usuario_4_13,usuario_sice» (con o sin encabezado) → mapa en minúsculas. */
    static Map<String, String> leerMapa(Path ruta) throws IOException {
        Map<String, String> mapa = new HashMap<>();
        if (ruta == null) return mapa;
        for (String linea : Files.readAllLines(ruta, StandardCharsets.UTF_8)) {
            String[] f = linea.split(",");
            if (f.length < 2 || f[0].isBlank() || f[0].strip().toLowerCase(Locale.ROOT).startsWith("usuario_4_13")) continue;
            String nuevo = f[1].strip().toLowerCase(Locale.ROOT);
            if (!USUARIO_SICE.matcher(nuevo).matches()) throw new IOException("Usuario inválido en el mapa de cuentas: «" + nuevo + "».");
            mapa.put(f[0].strip().toLowerCase(Locale.ROOT), nuevo);
        }
        return mapa;
    }

    private long cuentaMigracion() throws SQLException {
        if (cuentaMigracion == null) {
            Object[] f = uno("SELECT id_cuenta FROM sicet_cuenta WHERE cve_cuenta = ? AND stp_baja IS NULL", CUENTA_MIGRACION);
            if (f != null) cuentaMigracion = ((Number) f[0]).longValue();
            else {
                Map<String, Object> d = new LinkedHashMap<>();
                d.put("cve_cuenta", CUENTA_MIGRACION);
                d.put("nom_cuenta", "Datos sin dueño (migración)");
                d.put("id_rol", idCat("rol", "operativo"));
                d.put("ind_pendiente", true);
                cuentaMigracion = alta("sicet_cuenta", d);
            }
        }
        return cuentaMigracion;
    }

    private long proyectoEliminado() throws SQLException {
        if (proyectoEliminado == null) {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("id_cuenta", cuentaMigracion());
            d.put("nom_proyecto", PROYECTO_ELIMINADO);
            d.put("id_saludo", idCat("saludo", "auto"));
            d.put("id_agrupacion_caso", idCat("agrupacion_caso", "area"));
            d.put("ind_pausado", true);
            proyectoEliminado = alta("sicet_proyecto", d);
        }
        return proyectoEliminado;
    }

    private Long padreProyecto(String tabla, Long pid) throws SQLException {
        if (pid != null && proyecto.containsKey(pid)) return proyecto.get(pid);
        if (o.migrarHuerfanos()) {
            r.avisos.add(tabla + ": fila de un proyecto que ya no existe (" + pid + ") asignada a «" + PROYECTO_ELIMINADO + "»");
            return proyectoEliminado();
        }
        r.omitir(tabla, "proyecto inexistente (H-10)");
        return null;
    }

    private void archivo(long pidNuevo, String tipo, Path origen, Long idRespaldo) throws SQLException, IOException {
        if (!Files.isRegularFile(origen)) {
            r.avisos.add("archivo no encontrado, no se carga: " + origen.getFileName());
            return;
        }
        String nombre = nombreSeguro(origen.getFileName().toString());
        String relativa = "SICE/" + AMBIENTE + "/" + tipo + "/v1_" + pidNuevo + "_" + nombre;
        Path base = o.nfs().toAbsolutePath().normalize();
        Path destino = base.resolve(relativa).normalize();
        if (!destino.startsWith(base)) throw new IOException("Ruta fuera de la carpeta de archivos: " + relativa);
        String huella = sha256(origen);
        int punto = nombre.lastIndexOf('.');
        String ext = punto < 0 ? "" : nombre.substring(punto).toLowerCase(Locale.ROOT);
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("id_proyecto", pidNuevo);
        d.put("id_tipo_archivo", idCat("tipo_archivo", tipo));
        d.put("id_respaldo", idRespaldo);
        d.put("nom_original", recortar(origen.getFileName().toString(), 255));
        d.put("ref_ruta_relativa", relativa);
        d.put("ref_mime", MIME.getOrDefault(ext, "application/octet-stream"));
        d.put("num_bytes", Files.size(origen));
        d.put("cve_sha256", huella);
        alta("sicet_archivo", d);
        archivos.add(new Archivo(origen, destino, huella));
        r.cargada("archivos");
    }

    // ------------------------------------------------------------------ tablas

    private void todo() throws SQLException, IOException {
        config();
        cuentas();
        proyectos();
        tareas();
        casos();
        historial();
        tfsItems();
        estatusSemanal();
        respaldos();
        evaluaciones();
        frases();
        agenda();
        integrantes();
        for (int i = 0; i < filas("restablecimientos").size(); i++) r.omitir("restablecimientos", "no aplica: no se cargan contraseñas");
        if (r.leidas.getOrDefault("cuentas", 0) > 0) r.omitir("cuentas.hash", "no se carga: el jefe da una temporal con «Restablecer contraseña»");
    }

    private void config() throws SQLException {
        for (Map<String, Object> f : filas("config")) {
            if (CONFIG_EXCLUIDA.contains(s(f, "clave"))) {
                r.omitir("config", "secreto, ruta local, marca de demo o solo de la app de la 4.13");
                continue;
            }
            Object[] x = uno("INSERT INTO sicep_parametro (cve_parametro, ref_valor, cve_usuario_alta) VALUES (?, ?, ?) "
                    + "ON CONFLICT (cve_parametro) DO NOTHING RETURNING 1", s(f, "clave"), recortar(sv(f, "valor"), 1000), QUIEN);
            if (x != null) r.cargada("config");
            else r.omitir("config", "ya existía (se conserva lo de SICE)");
        }
    }

    private void cuentas() throws SQLException {
        Map<Long, Map<String, Object>> usuarios = new LinkedHashMap<>();
        for (Map<String, Object> u : filas("usuarios")) usuarios.put(n(u, "id"), u);
        int rolOperativo = idCat("rol", "operativo");
        for (Map<String, Object> c : filas("cuentas")) {
            String viejo = sv(c, "usuario").strip().toLowerCase(Locale.ROOT);
            String cve = o.mapa().getOrDefault(viejo, viejo);
            Map<String, Object> u = usuarios.get(n(c, "usuario_id"));
            Object[] existente = uno("SELECT id_cuenta FROM sicet_cuenta WHERE cve_cuenta = ? AND stp_baja IS NULL", cve);
            long nuevo;
            if (existente != null) {
                nuevo = ((Number) existente[0]).longValue();
                r.omitir("cuentas", "ya existía en SICE (se une con la de la 4.13)");
            } else {
                String correo = vacioANull(sv(c, "correo").isEmpty() ? (u == null ? "" : sv(u, "correo")).strip().toLowerCase(Locale.ROOT)
                        : sv(c, "correo").strip().toLowerCase(Locale.ROOT));
                String rol = sv(c, "rol");
                Map<String, Object> d = new LinkedHashMap<>();
                d.put("cve_cuenta", cve);
                d.put("nom_cuenta", s(c, "nombre"));
                d.put("ref_correo", correo);
                d.put("id_rol", rol.equals("operativo") || rol.equals("jefe") ? idCat("rol", rol) : rolOperativo);
                d.put("stp_ultimo_acceso", ts(s(c, "ultimo_acceso")));
                d.put("ind_pendiente", b(c, "pendiente"));
                d.put("des_firma", u == null ? null : s(u, "firma"));
                nuevo = alta("sicet_cuenta", d);
                if (!USUARIO_SICE.matcher(cve).matches())
                    r.avisos.add("cuenta «" + cve + "»: su usuario no es válido en SICE y no podrá entrar; pon uno válido en el mapa de cuentas");
                if (c.containsKey("activo") && !b(c, "activo"))
                    ejecutar("UPDATE sicet_cuenta SET stp_baja = CURRENT_TIMESTAMP, cve_usuario_baja = ? WHERE id_cuenta = ?", QUIEN, nuevo);
                r.cargada("cuentas");
            }
            cuentaDeLogin.put(viejo, nuevo);
            Long uid = n(c, "usuario_id");
            if (uid != null) cuentaDeUsuario.put(uid, nuevo);
        }
        for (Long uid : usuarios.keySet()) {
            if (cuentaDeUsuario.containsKey(uid)) r.cargada("usuarios");
            else if (o.migrarHuerfanos()) {
                cuentaDeUsuario.put(uid, cuentaMigracion());
                r.avisos.add("usuario " + uid + " sin cuenta: sus proyectos van a la cuenta «" + CUENTA_MIGRACION + "»");
                r.cargada("usuarios");
            } else r.omitir("usuarios", "sin cuenta (H-10); sus proyectos también se omiten");
        }
    }

    private void proyectos() throws SQLException, IOException {
        for (Map<String, Object> p : filas("proyectos")) {
            Long cuenta = cuentaDeUsuario.get(n(p, "usuario_id"));
            Long id = n(p, "id");
            if (cuenta == null) {
                r.omitir("proyectos", "usuario sin cuenta (H-10)");
                continue;
            }
            String hora = sv(p, "hora_envio");
            if (!HORA.matcher(hora).matches()) {
                r.avisos.add("proyecto " + id + ": hora de envío «" + hora + "» inválida; se carga 18:00");
                hora = "18:00";
            }
            String saludo = SALUDO.get(s(p, "saludo") == null || s(p, "saludo").isEmpty() ? "auto" : s(p, "saludo"));
            if (saludo == null) {
                r.avisos.add("proyecto " + id + ": saludo «" + s(p, "saludo") + "» fuera de catálogo; se carga auto");
                saludo = "auto";
            }
            String agrupar = s(p, "tfs_casos_agrupar") == null || s(p, "tfs_casos_agrupar").isEmpty() ? "area" : s(p, "tfs_casos_agrupar");
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("id_cuenta", cuenta);
            d.put("nom_proyecto", s(p, "nombre"));
            d.put("nom_destinatario", s(p, "destinatario_nombre"));
            d.put("des_asunto", s(p, "asunto"));
            d.put("id_saludo", idCat("saludo", saludo));
            d.put("des_intro", s(p, "intro"));
            d.put("des_horario", s(p, "horario"));
            d.put("des_titulo_cp", s(p, "titulo_cp"));
            d.put("des_nota", s(p, "nota"));
            d.put("des_cierre", s(p, "cierre"));
            d.put("ref_hora_envio", hora);
            d.put("ind_pausado", p.containsKey("activo") && !b(p, "activo"));
            d.put("fec_ultimo_envio", fecha(s(p, "ultimo_envio")));
            d.put("cve_huella_envio", s(p, "huella_envio"));
            d.put("nom_proyecto_tfs", s(p, "tfs_proyecto"));
            d.put("ref_consulta_hallazgos", s(p, "tfs_q_hallazgos"));
            d.put("ref_consulta_tareas", s(p, "tfs_q_tareas"));
            d.put("ref_consulta_casos", s(p, "tfs_q_casos"));
            d.put("id_agrupacion_caso", idCat("agrupacion_caso", agrupar));
            d.put("ind_sync_antes", !p.containsKey("tfs_sync_antes") || b(p, "tfs_sync_antes"));
            d.put("ind_incluir_hallazgos", !p.containsKey("incluir_hallazgos") || b(p, "incluir_hallazgos"));
            d.put("ind_limpiar_concluidas", b(p, "limpiar_concluidas"));
            d.put("stp_ultima_sync", ts(s(p, "tfs_ultima_sync")));
            d.put("des_error_sync", s(p, "tfs_error"));
            d.put("ref_patron_hallazgo", s(p, "import_pat_hallazgo"));
            d.put("ref_patron_tarea", s(p, "import_pat_tarea"));
            d.put("ref_patron_caso", s(p, "import_pat_caso"));
            d.put("ref_patron_hu", s(p, "import_pat_hu"));
            d.put("ref_importaciones", json(s(p, "tfs_importaciones"), "proyecto " + id + " importaciones"));
            d.put("ref_avance", json(s(p, "avance_json"), "proyecto " + id + " avance"));
            d.put("ref_enlace_tfs", s(p, "tfs_enlace"));
            String dash = dashboardsJson(s(p, "tfs_dashboards"));
            d.put("ref_dashboards", dash == null ? null : new Json(dash));
            d.put("ref_consulta_url", s(p, "tfs_consulta_url"));
            d.put("stp_dashboards", ts(s(p, "tfs_dash_fecha")));
            d.put("nom_sprint_actual", s(p, "sprint_actual"));
            long nuevo = alta("sicet_proyecto", d);
            proyecto.put(id, nuevo);
            r.cargada("proyectos");
            if (s(p, "import_carpeta") != null && !s(p, "import_carpeta").isEmpty())
                r.omitir("proyectos.import_carpeta", "ruta local de la PC (no aplica en SICE)");
            for (String[] te : new String[][]{{"semanal", "dias_envio"}, {"daily", "dias_daily"}}) {
                Set<String> dias = new TreeSet<>();
                for (String x : sv(p, te[1]).split(",")) if (!x.isBlank()) dias.add(x.strip());
                for (String dia : dias) {
                    if (!dia.matches("[0-6]")) continue;
                    Map<String, Object> de = new LinkedHashMap<>();
                    de.put("id_proyecto", nuevo);
                    de.put("id_tipo_envio", idCat("tipo_envio", te[0]));
                    de.put("id_dia_semana", idCat("dia_semana", dia));
                    alta("sicet_dia_envio", de);
                    r.cargada("dias de envío");
                }
            }
            for (String[] tc : new String[][]{{"para", "para"}, {"cc", "cc"}}) {
                int orden = 0;
                for (Correo c : correos(s(p, tc[1]))) {
                    Map<String, Object> de = new LinkedHashMap<>();
                    de.put("id_proyecto", nuevo);
                    de.put("id_tipo_destinatario", idCat("tipo_destinatario", tc[0]));
                    de.put("nom_destinatario", c.nombre());
                    de.put("ref_correo", c.correo());
                    de.put("num_orden", ++orden);
                    alta("sicet_destinatario", de);
                    r.cargada("destinatarios");
                }
            }
            Set<String> estados = conjunto(s(p, "tfs_estados_disenado"));
            if (!estados.isEmpty() && !estados.equals(conjunto(ESTADOS_DISENADO_DEFAULT))) {
                for (String e : new TreeSet<>(estados)) {
                    Map<String, Object> de = new LinkedHashMap<>();
                    de.put("id_proyecto", nuevo);
                    de.put("nom_estado_tfs", recortar(e, 100));
                    alta("sicet_estado_disenado", de);
                    r.cargada("estados diseñado");
                }
            }
            if (o.adjuntos() != null) {
                if (s(p, "tfs_imagen") != null && !s(p, "tfs_imagen").isEmpty())
                    archivo(nuevo, "imagen_tfs", o.adjuntos().resolve(nombreBase(s(p, "tfs_imagen"))), null);
                for (int k = 1; k <= 20; k++) {
                    Path ruta = o.adjuntos().resolve("proyecto_" + id + "_dashboard_" + k + ".png");
                    if (Files.isRegularFile(ruta)) archivo(nuevo, "dashboard", ruta, null);
                }
            }
        }
    }

    private void tareas() throws SQLException {
        for (Map<String, Object> t : filas("tareas")) {
            Long pid = padreProyecto("tareas", n(t, "proyecto_id"));
            if (pid == null) continue;
            String estado = ESTADO_TAREA.get(sv(t, "estado"));
            if (estado == null) {
                r.avisos.add("tarea " + n(t, "id") + ": estado «" + s(t, "estado") + "» se carga como pendiente");
                estado = "pendiente";
            }
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("id_proyecto", pid);
            d.put("num_orden", entero(t, "orden"));
            d.put("des_tarea", s(t, "descripcion"));
            d.put("id_estado_tarea", idCat("estado_tarea", estado));
            d.put("des_observacion", s(t, "observaciones"));
            d.put("id_origen_registro", idCat("origen_registro", "tfs".equals(s(t, "origen")) ? "tfs" : "manual"));
            d.put("num_item_tfs", n(t, "tfs_id"));
            d.put("ind_recurrente", b(t, "recurrente"));
            alta("sicet_tarea", d);
            r.cargada("tareas");
        }
    }

    private void casos() throws SQLException {
        for (Map<String, Object> c : filas("casos")) {
            Long pid = padreProyecto("casos", n(c, "proyecto_id"));
            if (pid == null) continue;
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("id_proyecto", pid);
            d.put("num_orden", entero(c, "orden"));
            d.put("nom_area", s(c, "nombre"));
            d.put("num_identificados", entero(c, "identificados") == null ? 0 : entero(c, "identificados"));
            d.put("num_disenados", entero(c, "disenados") == null ? 0 : entero(c, "disenados"));
            d.put("id_origen_registro", idCat("origen_registro", "tfs".equals(s(c, "origen")) ? "tfs" : "manual"));
            alta("sicet_avance_caso_area", d);
            r.cargada("casos");
        }
    }

    private void historial() throws SQLException {
        for (Map<String, Object> h : filas("historial")) {
            Long pid;
            if (n(h, "proyecto_id") == null) {
                if (!"Resumen del equipo".equals(sv(h, "proyecto_nombre"))) {
                    r.omitir("historial", "sin proyecto y no es el resumen del equipo (H-19)");
                    continue;
                }
                pid = null;
            } else {
                pid = padreProyecto("historial", n(h, "proyecto_id"));
                if (pid == null) continue;
            }
            String disparo = DISPARO.get(sv(h, "origen"));
            String estado = ESTADO_ENVIO.get(sv(h, "estado"));
            if (disparo == null || estado == null) {
                r.omitir("historial", "valor sin catálogo (" + s(h, "origen") + "/" + s(h, "estado") + ")");
                continue;
            }
            OffsetDateTime momento = ts(s(h, "fecha"));
            if (momento == null) {
                r.omitir("historial", "fecha ilegible");
                continue;
            }
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("id_proyecto", pid);
            d.put("nom_proyecto", sv(h, "proyecto_nombre").isEmpty() ? "(sin nombre)" : s(h, "proyecto_nombre"));
            d.put("id_disparo_envio", idCat("disparo_envio", disparo));
            d.put("ref_destinatarios", vacioANull(recortar(sv(h, "destinatarios"), 4100)));
            d.put("des_asunto", s(h, "asunto"));
            d.put("id_estado_envio", idCat("estado_envio", estado));
            d.put("des_detalle", vacioANull(recortar(sv(h, "detalle"), 4000)));
            d.put("ind_sin_cambios", b(h, "sin_cambios"));
            d.put("stp_envio", momento);
            alta("sicet_envio", d);
            r.cargada("historial");
        }
    }

    private void tfsItems() throws SQLException {
        Set<String> vistos = new HashSet<>();
        for (Map<String, Object> i : filas("tfs_items")) {
            Long pid = padreProyecto("tfs_items", n(i, "proyecto_id"));
            if (pid == null) continue;
            String tipo = sv(i, "tipo");
            if (!Set.of("hu", "hallazgo", "tarea", "caso").contains(tipo) || n(i, "tfs_id") == null) {
                r.omitir("tfs_items", "tipo o número de TFS inválido");
                continue;
            }
            if (!vistos.add(pid + "|" + tipo + "|" + n(i, "tfs_id"))) {
                r.omitir("tfs_items", "repetido en la misma copia");
                continue;
            }
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("id_proyecto", pid);
            d.put("id_tipo_item_tfs", idCat("tipo_item_tfs", tipo));
            d.put("num_item_tfs", n(i, "tfs_id"));
            d.put("des_titulo", s(i, "titulo"));
            d.put("tip_work_item_tfs", s(i, "tipo_wi"));
            d.put("nom_estado_tfs", s(i, "estado"));
            d.put("nom_asignado", s(i, "asignado"));
            d.put("nom_severidad", s(i, "severidad"));
            d.put("nom_prioridad", s(i, "prioridad"));
            d.put("nom_area", s(i, "area"));
            d.put("des_etiquetas", s(i, "etiquetas"));
            d.put("stp_creado_tfs", ts(s(i, "creado")));
            d.put("stp_modificado_tfs", ts(s(i, "modificado")));
            d.put("ref_url", s(i, "url"));
            d.put("nom_iteracion", s(i, "iteracion"));
            alta("sicet_item_tfs", d);
            r.cargada("tfs_items");
        }
    }

    private void estatusSemanal() throws SQLException {
        for (Map<String, Object> e : filas("estatus_semanal")) {
            Long pid = padreProyecto("estatus_semanal", n(e, "proyecto_id"));
            if (pid == null) continue;
            LocalDate lunes = fecha(s(e, "semana"));
            OffsetDateTime momento = ts(s(e, "fecha"));
            if (lunes == null || lunes.getDayOfWeek().getValue() != 1 || momento == null) {
                r.omitir("estatus_semanal", "semana que no es lunes o fecha ilegible");
                continue;
            }
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("id_proyecto", pid);
            d.put("fec_semana", lunes);
            d.put("stp_estatus", momento);
            d.put("num_cp_identificados", entero(e, "cp_identificados"));
            d.put("num_cp_disenados", entero(e, "cp_disenados"));
            d.put("por_avance_cp", entero(e, "avance_cp"));
            d.put("num_hallazgos_abiertos", entero(e, "hallazgos_abiertos"));
            d.put("num_hallazgos_total", entero(e, "hallazgos_total"));
            d.put("ref_tareas", json(s(e, "tareas_json"), "estatus semanal " + n(e, "id") + " tareas"));
            d.put("ref_casos", json(s(e, "casos_json"), "estatus semanal " + n(e, "id") + " casos"));
            d.put("des_nota", s(e, "nota"));
            alta("sicet_estatus_semanal", d);
            r.cargada("estatus_semanal");
        }
    }

    private void respaldos() throws SQLException, IOException {
        for (Map<String, Object> x : filas("respaldos")) {
            Long pid = padreProyecto("respaldos", n(x, "proyecto_id"));
            if (pid == null) continue;
            String tipo = sv(x, "tipo");
            if (!tipo.equals("estatus") && !tipo.equals("tfs")) {
                r.omitir("respaldos", "tipo sin catálogo (" + tipo + ")");
                continue;
            }
            Json datos = json(s(x, "datos"), "respaldo " + n(x, "id"));
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("id_proyecto", pid);
            d.put("id_tipo_respaldo", idCat("tipo_respaldo", tipo));
            d.put("ref_datos", datos == null ? new Json("{}") : datos);
            long nuevo = alta("sicet_respaldo", d);
            r.cargada("respaldos");
            if (o.adjuntos() != null) {
                Path carpeta = o.adjuntos().resolve("respaldos").resolve(String.valueOf(n(x, "id")));
                if (Files.isDirectory(carpeta)) {
                    try (var lista = Files.list(carpeta)) {
                        for (Path a : lista.sorted().toList()) archivo(pid, "respaldo_tfs", a, nuevo);
                    }
                }
            }
        }
    }

    private void evaluaciones() throws SQLException {
        for (Map<String, Object> v : filas("evaluaciones")) {
            Long cuenta = cuentaDeLogin.get(sv(v, "cuenta").strip().toLowerCase(Locale.ROOT));
            if (cuenta == null) {
                if (!o.migrarHuerfanos()) {
                    r.omitir("evaluaciones", "cuenta inexistente (H-10)");
                    continue;
                }
                cuenta = cuentaMigracion();
            }
            String opinion = sv(v, "opinion");
            if (!Set.of("util", "mejorar", "descartar").contains(opinion)) {
                r.omitir("evaluaciones", "opinión sin catálogo");
                continue;
            }
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("id_cuenta", cuenta);
            d.put("cve_pantalla", recortar(sv(v, "pantalla"), 60));
            d.put("id_opinion", idCat("opinion", opinion));
            d.put("des_comentario", vacioANull(recortar(sv(v, "comentario"), 1000)));
            alta("sicet_evaluacion", d);
            r.cargada("evaluaciones");
        }
    }

    private void frases() throws SQLException {
        for (Map<String, Object> f : filas("frases")) {
            String tipo = sv(f, "tipo");
            if (!Set.of("tarea", "observacion", "nota").contains(tipo) || sv(f, "texto").isBlank()) {
                r.omitir("frases", "tipo sin catálogo o texto vacío");
                continue;
            }
            Object[] x = uno("INSERT INTO sicet_frase (id_tipo_frase, des_frase, num_orden, cve_usuario_alta) VALUES (?, ?, ?, ?) "
                            + "ON CONFLICT (id_tipo_frase, des_frase) WHERE stp_baja IS NULL DO NOTHING RETURNING 1",
                    idCat("tipo_frase", tipo), recortar(sv(f, "texto").strip(), 1000), entero(f, "orden"), QUIEN);
            if (x != null) r.cargada("frases");
            else r.omitir("frases", "ya existía");
        }
    }

    private void agenda() throws SQLException {
        for (Map<String, Object> g : filas("agenda")) {
            Object[] x = uno("INSERT INTO sicet_contacto (nom_contacto, ref_correo, nom_puesto, cve_usuario_alta) VALUES (?, ?, ?, ?) "
                            + "ON CONFLICT (ref_correo) WHERE stp_baja IS NULL DO NOTHING RETURNING 1",
                    s(g, "nombre"), sv(g, "correo").strip().toLowerCase(Locale.ROOT), s(g, "puesto"), QUIEN);
            if (x != null) r.cargada("agenda");
            else r.omitir("agenda", "correo ya existía");
        }
    }

    private void integrantes() throws SQLException {
        for (Map<String, Object> i : filas("integrantes")) {
            Long pid = padreProyecto("integrantes", n(i, "proyecto_id"));
            if (pid == null) continue;
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("id_proyecto", pid);
            d.put("nom_integrante", s(i, "nombre"));
            d.put("ref_correo", sv(i, "correo").strip().toLowerCase(Locale.ROOT));
            d.put("ind_lider", b(i, "lider"));
            d.put("ind_copia", b(i, "copia"));
            alta("sicet_integrante", d);
            r.cargada("integrantes");
        }
    }

    /** Copia cada archivo con «.parcial», lo compara con su SHA-256 y solo entonces lo deja con su nombre (regla común 12). */
    private void copiarArchivos() throws IOException {
        for (Archivo a : archivos) {
            Files.createDirectories(a.destino().getParent());
            Path temporal = a.destino().resolveSibling(a.destino().getFileName() + ".parcial");
            Files.copy(a.origen(), temporal, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
            if (!sha256(temporal).equals(a.sha()))
                throw new IOException("La copia de " + a.origen().getFileName() + " no coincide con su SHA-256; no se guardó nada en la base.");
            Files.move(temporal, a.destino(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
    }
}
