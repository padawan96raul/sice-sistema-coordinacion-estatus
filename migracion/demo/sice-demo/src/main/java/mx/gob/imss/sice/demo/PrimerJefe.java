package mx.gob.imss.sice.demo;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.security.crypto.bcrypt.BCrypt;

/**
 * Servidor del equipo: la primera cuenta de jefe y el restablecimiento de su contraseña cuando la olvida (ningún otro jefe se la
 * puede restablecer desde Cuentas). La contraseña temporal solo se muestra en esta ventana: no se escribe en ningún archivo ni
 * registro, y SICE pide cambiarla al entrar.
 * <p>
 * Los datos se piden en la ventana; para correr sin ventana se pueden dar con {@code -Dsice.jefe.usuario} y {@code -Dsice.jefe.nombre}.
 */
final class PrimerJefe {

    static final Pattern USUARIO = Pattern.compile("^[a-z0-9][a-z0-9._-]{0,49}$");
    private static final String ALFABETO = "ABCDEFGHJKMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789";
    private static final Pattern POLITICA = Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d).{8,72}$");
    private static final String QUIEN = "sice-servidor";
    private static final SecureRandom AZAR = new SecureRandom();

    private PrimerJefe() {
    }

    /** Si no hay ningún jefe vigente con contraseña, pide sus datos y lo crea. */
    static void asegurar(Semilla.Conexion conexion) throws SQLException, IOException {
        try (Connection c = conexion.abrir()) {
            if (hayJefe(c)) return;
            Consola.linea("");
            Consola.linea("  Primera vez: SICE necesita la cuenta del jefe de área, que después da de alta al equipo en Cuentas.");
            String usuario = pedirUsuario("  Usuario del jefe (por ejemplo nombre.apellido): ", System.getProperty("sice.jefe.usuario"));
            String nombre = pedir("  Nombre completo del jefe: ", System.getProperty("sice.jefe.nombre"));
            if (nombre.isBlank() || nombre.length() > 150) throw new IOException("El nombre del jefe es obligatorio (hasta 150 caracteres).");
            long idCuenta = guardarJefe(c, usuario, nombre.trim());
            mostrar(usuario, fijarTemporal(c, idCuenta));
        }
    }

    /** Para el jefe que olvidó su contraseña: genera una temporal nueva y desbloquea la cuenta. */
    static void restablecer(Semilla.Conexion conexion) throws SQLException, IOException {
        try (Connection c = conexion.abrir()) {
            String usuario = pedirUsuario("  Usuario del jefe que olvidó su contraseña: ", System.getProperty("sice.jefe.usuario"));
            Long id = null;
            try (PreparedStatement ps = c.prepareStatement("""
                    SELECT c.id_cuenta FROM estatus.sicet_cuenta c JOIN estatus.sicec_rol r ON r.id_rol = c.id_rol
                    WHERE c.cve_cuenta = ? AND r.cve_rol = 'jefe' AND c.stp_baja IS NULL""")) {
                ps.setString(1, usuario);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) id = rs.getLong(1);
                }
            }
            if (id == null) throw new IOException("No hay un jefe de área vigente con el usuario " + usuario + ".");
            mostrar(usuario, fijarTemporal(c, id));
        }
    }

    private static boolean hayJefe(Connection c) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                SELECT 1 FROM estatus.sicet_cuenta c
                JOIN estatus.sicec_rol r ON r.id_rol = c.id_rol
                JOIN estatus.sicet_credencial k ON k.id_cuenta = c.id_cuenta
                WHERE r.cve_rol = 'jefe' AND c.stp_baja IS NULL AND NOT c.ind_pendiente
                LIMIT 1""");
             ResultSet rs = ps.executeQuery()) {
            return rs.next();
        }
    }

    private static long guardarJefe(Connection c, String usuario, String nombre) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO estatus.sicet_cuenta (cve_cuenta, nom_cuenta, id_rol, ind_pendiente, cve_usuario_alta)
                VALUES (?, ?, (SELECT id_rol FROM estatus.sicec_rol WHERE cve_rol = 'jefe'), false, ?)
                ON CONFLICT (cve_cuenta) DO UPDATE SET nom_cuenta = EXCLUDED.nom_cuenta, id_rol = EXCLUDED.id_rol, ind_pendiente = false,
                    stp_baja = NULL, cve_usuario_baja = NULL, stp_modifica = CURRENT_TIMESTAMP, cve_usuario_modifica = ?
                RETURNING id_cuenta""")) {
            ps.setString(1, usuario);
            ps.setString(2, nombre);
            ps.setString(3, QUIEN);
            ps.setString(4, QUIEN);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static String fijarTemporal(Connection c, long idCuenta) throws SQLException {
        String temporal = generarTemporal();
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO estatus.sicet_credencial (id_cuenta, ref_hash, ind_cambiar, cve_usuario_alta)
                VALUES (?, ?, true, ?)
                ON CONFLICT (id_cuenta) DO UPDATE SET ref_hash = EXCLUDED.ref_hash, ind_cambiar = true, num_intentos = 0, stp_bloqueo = NULL,
                    stp_modifica = CURRENT_TIMESTAMP, cve_usuario_modifica = EXCLUDED.cve_usuario_alta""")) {
            ps.setLong(1, idCuenta);
            ps.setString(2, BCrypt.hashpw(temporal, BCrypt.gensalt(12)));
            ps.setString(3, QUIEN);
            ps.executeUpdate();
        }
        return temporal;
    }

    private static void mostrar(String usuario, String temporal) throws IOException {
        if (Ventana.activa()) {
            // En la ventana va solo en el cuadro de diálogo, no en el texto que queda a la vista.
            Consola.linea("");
            Consola.linea("  Cuenta del jefe: " + usuario + ". La contraseña temporal se mostró en un cuadro aparte.");
            try {
                Ventana.mostrarTemporal(usuario, temporal);
            } catch (Exception e) {
                throw new IOException("No se pudo mostrar la contraseña temporal.", e);
            }
            return;
        }
        Consola.linea("");
        Consola.linea("  ---------------------------------------------------------------");
        Consola.linea("   Cuenta del jefe:      " + usuario);
        Consola.linea("   Contraseña temporal:  " + temporal);
        Consola.linea("   Anótala: no se guarda en ningún archivo. Al entrar, SICE te pide cambiarla.");
        Consola.linea("  ---------------------------------------------------------------");
        Consola.linea("");
    }

    static String generarTemporal() {
        StringBuilder sb;
        do {
            sb = new StringBuilder();
            for (int i = 0; i < 10; i++) sb.append(ALFABETO.charAt(AZAR.nextInt(ALFABETO.length())));
        } while (!POLITICA.matcher(sb).matches());
        return sb.toString();
    }

    private static String pedirUsuario(String pregunta, String dado) throws IOException {
        String u = pedir(pregunta, dado).trim().toLowerCase(Locale.ROOT);
        if (!USUARIO.matcher(u).matches())
            throw new IOException("El usuario admite minúsculas, números, punto, guion y guion bajo (por ejemplo nombre.apellido).");
        return u;
    }

    private static String pedir(String pregunta, String dado) throws IOException {
        if (dado != null && !dado.isBlank()) return dado;
        return leer(pregunta);
    }

    /** Pregunta en la ventana. Con consola, Java lee en Unicode (en Windows, ReadConsoleW): así llegan bien los acentos. */
    static String leer(String pregunta) throws IOException {
        if (Ventana.activa()) {
            Consola.linea(pregunta.stripTrailing());
            String r;
            try {
                r = Ventana.preguntar(pregunta);
            } catch (Exception e) {
                throw new IOException("No se pudo preguntar en la ventana.", e);
            }
            if (r == null) throw new IOException("Se canceló la pregunta. Vuelve a abrir SICE para terminar la configuración.");
            return r;
        }
        java.io.Console consola = System.console();
        String linea;
        if (consola != null) {
            linea = consola.readLine("%s", pregunta);
        } else {
            System.out.print(pregunta);
            System.out.flush();
            linea = entrada().readLine();
        }
        if (linea == null) throw new IOException("No se pudo leer la respuesta: abre SICE servidor con doble clic para que pregunte en su ventana.");
        return linea;
    }

    private static BufferedReader lector;

    /**
     * Sin consola (entrada redirigida) se lee en UTF-8 salvo que la JVM diga otra cosa. Un solo lector para todas las preguntas:
     * uno nuevo por pregunta se queda en su búfer las respuestas que siguen.
     */
    private static synchronized BufferedReader entrada() {
        if (lector == null) {
            java.nio.charset.Charset cs;
            try {
                String e = System.getProperty("stdin.encoding");
                cs = e == null ? StandardCharsets.UTF_8 : java.nio.charset.Charset.forName(e);
            } catch (Exception ex) {
                cs = StandardCharsets.UTF_8;
            }
            lector = new BufferedReader(new InputStreamReader(System.in, cs));
        }
        return lector;
    }
}
