package mx.gob.imss.sice.demo;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Datos de demostración, la primera vez que arranca la demo: cuentas «(demo)» y, por la API de cada micro como lo haría la persona,
 * sus proyectos, datos de TFS, avance, capturas y un envío al buzón simulado. Todo es ficticio y con el dominio ejemplo.mx.
 * Las llamadas usan un token firmado aquí con el secreto de este arranque (el mismo que reciben los micros).
 */
final class Semilla {

    /** Cuenta: usuario de red, nombre, rol. */
    record Persona(String usuario, String nombre, String rol) {
        String correo() {
            return usuario.replace(".demo", "") + ".demo@ejemplo.mx";
        }
    }

    static final List<Persona> PERSONAS = List.of(
            new Persona("jefa.demo", "Mariana Torres (demo)", "jefe"),
            new Persona("ana.demo", "Ana López (demo)", "operativo"),
            new Persona("luis.demo", "Luis Pérez (demo)", "operativo"),
            new Persona("sofia.demo", "Sofía Ramos (demo)", "operativo"));

    /** Conexión a la base sicesdds con un usuario que puede insertar en sicet_cuenta. */
    @FunctionalInterface
    interface Conexion {
        Connection abrir() throws SQLException;
    }

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).proxy(HttpClient.Builder.NO_PROXY).build();
    private final String secreto;
    private final String proyectos;
    private final String tfs;
    private final String envios;

    /** Las direcciones base son las de cada micro, p. ej. http://127.0.0.1:18091 en la PC o http://proyectos:8080 en Compose. */
    Semilla(String secreto, String proyectos, String tfs, String envios) {
        this.secreto = secreto;
        this.proyectos = proyectos;
        this.tfs = tfs;
        this.envios = envios;
    }

    static boolean haceFalta(Conexion bd) throws SQLException {
        try (Connection c = bd.abrir(); ResultSet rs = c.createStatement().executeQuery("SELECT count(*) FROM estatus.sicet_cuenta")) {
            rs.next();
            return rs.getLong(1) == 0;
        }
    }

    /**
     * La consulta de hallazgos de cada proyecto «(demo)» apunta al TFS simulado. Corre en cada arranque de la demo (también con datos
     * de una versión anterior) y no toca una URL que la persona haya cambiado a otro servidor.
     */
    static void conectarTfs(Conexion bd, int puertoTfs) throws SQLException {
        String[][] proyectos = {{"Cartillas digitales (demo)", "Cartillas"}, {"Afiliación en línea (demo)", "Afiliacion"},
                {"Incapacidades (demo)", "Incapacidades"}, {"Citas médicas (demo)", "Citas"}};
        try (Connection c = bd.abrir(); PreparedStatement ps = c.prepareStatement("""
                UPDATE estatus.sicet_proyecto SET ref_consulta_url = ?, ref_enlace_tfs = ?
                 WHERE nom_proyecto = ? AND stp_baja IS NULL
                   AND (ref_consulta_url IS NULL OR ref_consulta_url = '' OR ref_consulta_url LIKE 'http://127.0.0.1:%')""")) {
            for (String[] p : proyectos) {
                ps.setString(1, TfsSimulado.urlConsulta(puertoTfs, p[1]));
                ps.setString(2, "http://127.0.0.1:" + puertoTfs + TfsSimulado.COLECCION + "/" + p[1]);
                ps.setString(3, p[0]);
                ps.executeUpdate();
            }
        }
    }

    void sembrar(Conexion bd) throws Exception {
        cuentas(bd);
        Consola.paso("Datos de demostración: cuentas listas; registrando proyectos, TFS y avance por la API…");

        long cartillas = proyecto("ana.demo", """
                {"nom_proyecto":"Cartillas digitales (demo)","nom_destinatario":"equipo de Cartillas","ref_hora_envio":"17:00",
                 "destinatarios":[{"ref_correo":"lider.cartillas@ejemplo.mx","nom_destinatario":"Líder de Cartillas (demo)"},
                                  {"cve_tipo_destinatario":"cc","ref_correo":"po.cartillas@ejemplo.mx","nom_destinatario":"PO de Cartillas (demo)"}]}""");
        long afiliacion = proyecto("ana.demo", """
                {"nom_proyecto":"Afiliación en línea (demo)","nom_destinatario":"equipo de Afiliación","ref_hora_envio":"16:30",
                 "destinatarios":[{"ref_correo":"lider.afiliacion@ejemplo.mx","nom_destinatario":"Líder de Afiliación (demo)"}]}""");
        long incapacidades = proyecto("luis.demo", """
                {"nom_proyecto":"Incapacidades (demo)","nom_destinatario":"equipo de Incapacidades","ref_hora_envio":"18:00",
                 "destinatarios":[{"ref_correo":"lider.incapacidades@ejemplo.mx","nom_destinatario":"Líder de Incapacidades (demo)"}]}""");
        long citas = proyecto("sofia.demo", """
                {"nom_proyecto":"Citas médicas (demo)","nom_destinatario":"equipo de Citas","ref_hora_envio":"17:30",
                 "destinatarios":[{"ref_correo":"lider.citas@ejemplo.mx","nom_destinatario":"Líder de Citas (demo)"}]}""");

        tfs("ana.demo", cartillas, "hallazgo", """
                ID\tTítulo\tEstado\tAsignado a\tSeveridad
                5101\tNo guarda la cartilla al cambiar de pestaña (demo)\tActive\tCarlos Méndez (demo)\t2 - High
                5102\tEl calendario de vacunas no respeta el huso horario (demo)\tActive\tCarlos Méndez (demo)\t3 - Medium
                5103\tTexto cortado en la ficha del derechohabiente (demo)\tNew\t\t4 - Low
                5104\tBotón Descargar sin etiqueta para lector de pantalla (demo)\tResolved\tLaura Gómez (demo)\t3 - Medium
                5105\tPaginador de citas no avanza (demo)\tClosed\tLaura Gómez (demo)\t3 - Medium
                5106\tMensaje de error en inglés al vencer la sesión (demo)\tClosed\tCarlos Méndez (demo)\t4 - Low
                5107\tLa CURP acepta minúsculas (demo)\tActive\tLaura Gómez (demo)\t2 - High
                5108\tReporte PDF sin logotipo (demo)\tClosed\tCarlos Méndez (demo)\t4 - Low""");
        tfs("ana.demo", cartillas, "hu", """
                ID\tTítulo\tEstado
                4001\tHU-01 Consultar cartilla (demo)\tActive
                4002\tHU-02 Descargar cartilla en PDF (demo)\tResolved
                4003\tHU-03 Agendar vacuna (demo)\tNew""");
        tfs("ana.demo", cartillas, "tarea", """
                ID\tTítulo\tEstado\tAsignado a
                6001\tPreparar datos de prueba de cartillas (demo)\tClosed\tAna López (demo)
                6002\tEjecutar regresión del sprint (demo)\tActive\tAna López (demo)""");
        tfs("ana.demo", afiliacion, "hallazgo", """
                ID\tTítulo\tEstado\tAsignado a\tSeveridad
                5201\tEl NSS no valida el dígito verificador (demo)\tActive\tPedro Ruiz (demo)\t2 - High
                5202\tCorreo de confirmación sin acentos (demo)\tClosed\tPedro Ruiz (demo)\t4 - Low
                5203\tTiempo de respuesta mayor a 5 s en el alta (demo)\tNew\t\t3 - Medium""");
        tfs("luis.demo", incapacidades, "hallazgo", """
                ID\tTítulo\tEstado\tAsignado a\tSeveridad
                5301\tNo calcula los días de incapacidad en año bisiesto (demo)\tActive\tMarta Silva (demo)\t1 - Critical
                5302\tEl folio se repite al dictaminar dos veces (demo)\tActive\tJorge Díaz (demo)\t2 - High
                5303\tFiltro por unidad médica vacío (demo)\tResolved\tMarta Silva (demo)\t3 - Medium
                5304\tExportar a Excel sin encabezados (demo)\tClosed\tJorge Díaz (demo)\t4 - Low
                5305\tLeyenda legal desactualizada (demo)\tNew\t\t4 - Low""");

        avance("ana.demo", cartillas, """
                {"des_titulo":"Sprint 12 (demo)","des_nota":"Sin bloqueos. El ambiente de QA estuvo disponible toda la semana.",
                 "ejecucion":{"ind_mostrar":true,"cve_modo_total":"promedio","filas":[
                   {"nom_fila":"HU-01 Consultar cartilla","num_total":24,"num_exitosos":20,"num_fallidos":2,"des_observacion":"Dos hallazgos abiertos"},
                   {"nom_fila":"HU-02 Descargar en PDF","num_total":12,"num_exitosos":12,"num_fallidos":0},
                   {"nom_fila":"HU-03 Agendar vacuna","num_total":18,"num_exitosos":6,"num_fallidos":1,"des_observacion":"En ejecución"}]},
                 "resumen":{"ind_mostrar":true,"des_titulo":"","actividades":[
                   {"nom_actividad":"Análisis de prototipo","por_avance":100,"num_peso":10,"cve_fuente":"manual"},
                   {"nom_actividad":"Diseño de casos","num_peso":30,"cve_fuente":"diseno"},
                   {"nom_actividad":"Ejecución de pruebas","num_peso":60,"cve_fuente":"ejecucion"}]},
                 "enlaces":{"ind_mostrar":true,"lista":[{"des_texto":"Tablero del sprint (demo):","ref_url":"https://tfs.ejemplo.mx/cartillas/sprint12"}]},
                 "tareas":[
                   {"des_tarea":"Asistencia a Dailys toda la semana","cve_estado_tarea":"concluido","des_observacion":"","ind_recurrente":true},
                   {"des_tarea":"Revisión de criterios con el PO (demo)","cve_estado_tarea":"concluido","des_observacion":"Se ajustaron 3 criterios"},
                   {"des_tarea":"Pruebas de accesibilidad (demo)","cve_estado_tarea":"en_proceso","des_observacion":"Pantallas de consulta"}],
                 "casos":[{"nom_area":"Consulta de cartilla (demo)","num_identificados":24,"num_disenados":24},
                          {"nom_area":"Descarga en PDF (demo)","num_identificados":12,"num_disenados":12},
                          {"nom_area":"Agenda de vacunas (demo)","num_identificados":20,"num_disenados":18}]}""");
        avance("ana.demo", afiliacion, """
                {"des_titulo":"Sprint 3 (demo)","des_nota":"Pendiente el ambiente de QA para la integración con el padrón (demo).",
                 "ejecucion":{"ind_mostrar":true,"cve_modo_total":"promedio","filas":[
                   {"nom_fila":"Alta de afiliación","num_total":15,"num_exitosos":9,"num_fallidos":2}]},
                 "tareas":[{"des_tarea":"Diseño de casos del alta (demo)","cve_estado_tarea":"concluido","des_observacion":""}],
                 "casos":[{"nom_area":"Alta de afiliación (demo)","num_identificados":15,"num_disenados":15}]}""");
        avance("luis.demo", incapacidades, """
                {"des_titulo":"Sprint 8 (demo)","des_nota":"Se escaló el hallazgo crítico 5301 con el líder técnico.",
                 "ejecucion":{"ind_mostrar":true,"cve_modo_total":"promedio","filas":[
                   {"nom_fila":"Dictamen de incapacidad","num_total":30,"num_exitosos":22,"num_fallidos":3},
                   {"nom_fila":"Consulta de folios","num_total":10,"num_exitosos":10,"num_fallidos":0}]},
                 "tareas":[{"des_tarea":"Regresión de dictamen (demo)","cve_estado_tarea":"en_proceso","des_observacion":"Faltan 5 casos"}],
                 "casos":[{"nom_area":"Dictamen (demo)","num_identificados":30,"num_disenados":30},
                          {"nom_area":"Folios (demo)","num_identificados":10,"num_disenados":10}]}""");

        captura("ana.demo", cartillas, "/imagen", "PUT", null, null, ImagenesDemo.consulta("Cartillas digitales (demo)", List.of(
                new String[]{"5101", "No guarda la cartilla al cambiar de pestaña", "Active", "Carlos Méndez"},
                new String[]{"5102", "El calendario de vacunas no respeta el huso horario", "Active", "Carlos Méndez"},
                new String[]{"5103", "Texto cortado en la ficha del derechohabiente", "New", ""},
                new String[]{"5107", "La CURP acepta minúsculas", "Active", "Laura Gómez"},
                new String[]{"5104", "Botón Descargar sin etiqueta para lector de pantalla", "Resolved", "Laura Gómez"})));
        captura("ana.demo", cartillas, "/dashboards", "POST", "Avance del sprint 12 (demo)", "https://tfs.ejemplo.mx/cartillas/dashboards/sprint12",
                ImagenesDemo.dashboard("Avance del sprint 12 (demo)", new String[]{"Lun", "Mar", "Mié", "Jue", "Vie"}, new int[]{12, 20, 31, 40, 46}, 54));
        captura("luis.demo", incapacidades, "/imagen", "PUT", null, null, ImagenesDemo.consulta("Incapacidades (demo)", List.of(
                new String[]{"5301", "No calcula los días de incapacidad en año bisiesto", "Active", "Marta Silva"},
                new String[]{"5302", "El folio se repite al dictaminar dos veces", "Active", "Jorge Díaz"},
                new String[]{"5305", "Leyenda legal desactualizada", "New", ""})));

        // Un correo de ejemplo en el buzón simulado y un borrador en el historial.
        llamar("luis.demo", "POST", envios + "/mssice-envios/v1/proyectos/" + incapacidades + "/correo/eml", "application/json",
                "{}".getBytes(StandardCharsets.UTF_8), 200);
        llamar("ana.demo", "POST", envios + "/mssice-envios/v1/proyectos/" + afiliacion + "/correo/enviar", "application/json",
                "{}".getBytes(StandardCharsets.UTF_8), 200);
        Consola.paso("Datos de demostración listos: 4 proyectos de 3 operativos y la jefa de área.");
        if (citas <= 0) throw new IllegalStateException("No se registró el proyecto de Citas.");
    }

    private void cuentas(Conexion bd) throws SQLException {
        try (Connection c = bd.abrir();
             PreparedStatement ps = c.prepareStatement("""
                     INSERT INTO estatus.sicet_cuenta (cve_cuenta, nom_cuenta, ref_correo, id_rol, des_firma, cve_usuario_alta)
                     SELECT ?, ?, ?, r.id_rol, ?, 'demo' FROM estatus.sicec_rol r WHERE r.cve_rol = ?""")) {
            for (Persona p : PERSONAS) {
                ps.setString(1, p.usuario());
                ps.setString(2, p.nombre());
                ps.setString(3, p.correo());
                ps.setString(4, p.nombre() + "\n" + (p.rol().equals("jefe") ? "Jefa de área de QA" : "Analista de QA") + "\nIMSS (demo)");
                ps.setString(5, p.rol());
                if (ps.executeUpdate() != 1) throw new IllegalStateException("Falta el rol " + p.rol() + " en sicec_rol.");
            }
        }
    }

    private long proyecto(String usuario, String json) throws IOException, InterruptedException {
        String r = llamar(usuario, "POST", proyectos + "/mssice-proyectos/v1/proyectos", "application/json",
                json.getBytes(StandardCharsets.UTF_8), 200, 201);
        Matcher m = Pattern.compile("\"id_proyecto\"\\s*:\\s*(\\d+)").matcher(r);
        if (!m.find()) throw new IllegalStateException("La alta del proyecto no devolvió su id.");
        return Long.parseLong(m.group(1));
    }

    private void tfs(String usuario, long id, String tipo, String tabla) throws IOException, InterruptedException {
        Multipart mp = new Multipart().campo("tipo", tipo).campo("texto", tabla);
        llamar(usuario, "POST", tfs + "/mssice-tfs/v1/proyectos/" + id + "/tfs/importar", mp.tipo(), mp.cuerpo(), 200);
    }

    private void avance(String usuario, long id, String json) throws IOException, InterruptedException {
        llamar(usuario, "PUT", envios + "/mssice-envios/v1/proyectos/" + id + "/avance", "application/json",
                json.getBytes(StandardCharsets.UTF_8), 200);
    }

    private void captura(String usuario, long id, String ruta, String metodo, String titulo, String url, byte[] png)
            throws IOException, InterruptedException {
        Multipart mp = new Multipart();
        if (titulo != null) mp.campo("titulo", titulo).campo("url", url);
        mp.archivo("archivo", "captura.png", "image/png", png);
        llamar(usuario, metodo, tfs + "/mssice-tfs/v1/proyectos/" + id + "/tfs/capturas" + ruta, mp.tipo(), mp.cuerpo(), 200);
    }

    private String llamar(String usuario, String metodo, String url, String tipo, byte[] cuerpo, int... esperados)
            throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(2))
                .header("Authorization", "Bearer " + token(usuario)).header("Content-Type", tipo)
                .method(metodo, HttpRequest.BodyPublishers.ofByteArray(cuerpo)).build();
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        for (int e : esperados) if (r.statusCode() == e) return r.body();
        throw new IllegalStateException(metodo + " " + URI.create(url).getPath() + " respondió " + r.statusCode() + ": "
                + r.body().substring(0, Math.min(300, r.body().length())));
    }

    /** JWT HS256 como los de mssice-cuentas (type=access, roles con prefijo ROLE_). Vive 10 minutos y solo se usa aquí. */
    String token(String usuario) {
        Persona p = PERSONAS.stream().filter(x -> x.usuario().equals(usuario)).findFirst().orElseThrow();
        long ahora = System.currentTimeMillis() / 1000;
        String cab = b64("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String datos = b64(("{\"sub\":\"" + usuario + "\",\"roles\":[\"ROLE_" + p.rol().toUpperCase() + "\"],\"iss\":\"mssice-cuentas\","
                + "\"type\":\"access\",\"jti\":\"" + UUID.randomUUID() + "\",\"iat\":" + ahora + ",\"exp\":" + (ahora + 600) + "}")
                .getBytes(StandardCharsets.UTF_8));
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return cab + "." + datos + "." + b64(mac.doFinal((cab + "." + datos).getBytes(StandardCharsets.US_ASCII)));
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String b64(byte[] b) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    /** multipart/form-data mínimo para la importación de TFS y las capturas. */
    static final class Multipart {
        private final String limite = "----sice" + UUID.randomUUID().toString().replace("-", "");
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        Multipart campo(String nombre, String valor) {
            escribir("--" + limite + "\r\nContent-Disposition: form-data; name=\"" + nombre + "\"\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\n");
            escribir(valor + "\r\n");
            return this;
        }

        Multipart archivo(String nombre, String archivo, String tipo, byte[] datos) {
            escribir("--" + limite + "\r\nContent-Disposition: form-data; name=\"" + nombre + "\"; filename=\"" + archivo + "\"\r\nContent-Type: "
                    + tipo + "\r\n\r\n");
            out.writeBytes(datos);
            escribir("\r\n");
            return this;
        }

        String tipo() {
            return "multipart/form-data; boundary=" + limite;
        }

        byte[] cuerpo() {
            escribir("--" + limite + "--\r\n");
            return out.toByteArray();
        }

        private void escribir(String s) {
            out.writeBytes(s.getBytes(StandardCharsets.UTF_8));
        }
    }
}
