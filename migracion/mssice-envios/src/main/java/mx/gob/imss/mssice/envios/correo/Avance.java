package mx.gob.imss.mssice.envios.correo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Avance capturado del proyecto (sicet_proyecto.ref_avance): tabla de ejecución, resumen de actividades y enlaces.
 * Port de leer_avance de sice/avance.py (4.13). Las claves del JSON son las de la 4.13, para que lo migrado se lea igual.
 */
public record Avance(String titulo, Ejecucion ejecucion, Resumen resumen, Enlaces enlaces) {

    public static final String TITULO_RESUMEN_DEFAULT = "Resumen Diario de Actividades y Avance (Estatus reportado al PM)";
    public static final String RECORDATORIO_DEFAULT = "** Recuerda que para consultar en TFS:\n"
            + "* Debes contar con Usuario y Contraseña Metro\n"
            + "* Debes estar dado de alta en el Proyecto\n"
            + "* En caso de que no estés dado de alta, solicitar al Líder Técnico del Proyecto el alta en TFS";
    public static final String ENLACE_SHAREPOINT_TEXTO = "Para el detalle de la documentación del proyecto (casos de prueba, "
            + "evidencias y entregables), consultar el enlace de SharePoint:";
    public static final List<String> ENLACES_DEFAULT = List.of(
            "Para mayor detalle de los issues y/o gráficas del Sprint actual, consultar el enlace:",
            "En caso de que se requiera el detalle de los issues y/o gráficas de todos los Sprint del Proyecto, consultar el enlace:",
            ENLACE_SHAREPOINT_TEXTO);
    public static final List<Actividad> ACTIVIDADES_DEFAULT = List.of(
            new Actividad("Análisis de Prototipo/HU/CU/Requerimiento", 0, 10, "manual"),
            new Actividad("Diseño de casos de prueba", 0, 30, "diseno"),
            new Actividad("Ejecución de pruebas", 0, 60, "ejecucion"));
    public static final List<String> FUENTES = List.of("manual", "ejecucion", "diseno");
    public static final List<String> MODOS_TOTAL = List.of("promedio", "cp");

    static final Pattern RE_SHAREPOINT = Pattern.compile("sharepoint", Pattern.CASE_INSENSITIVE);
    private static final Pattern RE_DISENO = Pattern.compile("dise[nñ]o", Pattern.CASE_INSENSITIVE);
    private static final ObjectMapper JSON = new ObjectMapper();

    /** {@code identificados} null = no capturado (el diseño se mide contra el total de la tabla). */
    public record Ejecucion(boolean mostrar, String modoTotal, Integer identificados, List<Fila> filas) {
    }

    /** {@code pendientes} null = se calcula como total − exitosos − fallidos. */
    public record Fila(String nombre, int total, int exitosos, int fallidos, Integer pendientes, String obs) {
    }

    public record Resumen(boolean mostrar, String titulo, List<Actividad> actividades) {
    }

    /** {@code fuente}: manual (se captura), ejecucion o diseno (se calculan de la tabla de ejecución). */
    public record Actividad(String nombre, double avance, double peso, String fuente) {
    }

    public record Enlaces(boolean mostrar, List<Enlace> lista, String recordatorio) {
    }

    public record Enlace(String texto, String url) {
    }

    public boolean capturado() {
        return !resumen.actividades().isEmpty() || !ejecucion.filas().isEmpty();
    }

    /**
     * Lee lo guardado sin fallar: un JSON roto o ausente es un avance vacío, como en la 4.13. Los números pueden venir como texto
     * («98%», «2,5») porque la 4.13 guardaba lo que se escribía en el formulario.
     */
    public static Avance leer(String json) {
        JsonNode d;
        try {
            d = json == null || json.isBlank() ? JSON.createObjectNode() : JSON.readTree(json);
        } catch (Exception e) {
            d = JSON.createObjectNode();
        }
        if (d == null || !d.isObject()) d = JSON.createObjectNode();
        JsonNode ej = d.path("ejecucion");
        List<Fila> filas = new ArrayList<>();
        for (JsonNode f : ej.path("filas")) {
            JsonNode pend = f.path("pendientes");
            String pendTexto = pend.isMissingNode() || pend.isNull() ? "" : pend.asText().strip();
            filas.add(new Fila(texto(f, "nombre"), entero(f.path("total")), entero(f.path("exitosos")), entero(f.path("fallidos")),
                    pendTexto.isEmpty() ? null : entero(pend), texto(f, "obs")));
        }
        String ident = ej.path("identificados").isMissingNode() || ej.path("identificados").isNull() ? "" : ej.path("identificados").asText().strip();
        Ejecucion ejecucion = new Ejecucion(bool(ej, "mostrar", true), "cp".equals(ej.path("modo_total").asText()) ? "cp" : "promedio",
                ident.isEmpty() || entero(ej.path("identificados")) == 0 ? null : entero(ej.path("identificados")), List.copyOf(filas));

        JsonNode re = d.path("resumen");
        boolean disenoAuto = d.path("diseno_auto_v48").asBoolean(false);
        List<Actividad> acts = new ArrayList<>();
        for (JsonNode a : re.path("actividades")) {
            String nombre = texto(a, "nombre");
            String fuente = a.path("fuente").asText("manual");
            if (!FUENTES.contains(fuente)) fuente = "manual";
            // v4.8 de la 4.13: el Diseño pasó a calcularse de la tabla; lo guardado antes como manual se convierte una vez.
            if (!disenoAuto && "manual".equals(fuente) && RE_DISENO.matcher(nombre).find()) fuente = "diseno";
            acts.add(new Actividad(nombre, numero(a.path("avance"), 0), numero(a.path("peso"), 0), fuente));
        }
        String tituloResumen = re.has("titulo") ? texto(re, "titulo") : TITULO_RESUMEN_DEFAULT;
        Resumen resumen = new Resumen(bool(re, "mostrar", true), tituloResumen, List.copyOf(acts));

        JsonNode en = d.path("enlaces");
        List<Enlace> lista = new ArrayList<>();
        for (JsonNode e : en.path("lista")) lista.add(new Enlace(texto(e, "texto"), texto(e, "url")));
        String recordatorio = en.has("recordatorio") ? texto(en, "recordatorio") : RECORDATORIO_DEFAULT;
        // Sin bloque guardado, apagado: en el correo da igual (sin lista no se pinta) y la pantalla lo propone apagado.
        Enlaces enlaces = new Enlaces(bool(en, "mostrar", false), List.copyOf(lista), recordatorio);
        return new Avance(texto(d, "titulo"), ejecucion, resumen, enlaces);
    }

    /**
     * Lo que muestra la pantalla de captura (proyecto_avance de la 4.13): sin actividades, las tres de siempre; sin enlaces, los
     * tres textos de siempre con el bloque apagado; si falta la fila de SharePoint, se agrega vacía.
     */
    public Avance paraCaptura() {
        List<Actividad> acts = resumen.actividades().isEmpty() ? ACTIVIDADES_DEFAULT : resumen.actividades();
        List<Enlace> lista = new ArrayList<>(enlaces.lista());
        if (lista.isEmpty()) ENLACES_DEFAULT.forEach(t -> lista.add(new Enlace(t, "")));
        else if (lista.stream().noneMatch(e -> RE_SHAREPOINT.matcher(e.texto() + e.url()).find()))
            lista.add(new Enlace(ENLACE_SHAREPOINT_TEXTO, ""));
        Enlaces enl = new Enlaces(enlaces.mostrar(), List.copyOf(lista),
                enlaces.recordatorio().isBlank() ? RECORDATORIO_DEFAULT : enlaces.recordatorio());
        return new Avance(titulo, ejecucion, new Resumen(resumen.mostrar(), resumen.titulo(), acts), enl);
    }

    /** JSON que se guarda: las claves de la 4.13 y diseno_auto_v48 en true, porque ya no hay nada que convertir. */
    public String aJson() {
        ObjectNode d = JSON.createObjectNode();
        d.put("titulo", titulo);
        ObjectNode ej = d.putObject("ejecucion");
        ej.put("mostrar", ejecucion.mostrar());
        ej.put("modo_total", ejecucion.modoTotal());
        if (ejecucion.identificados() == null) ej.put("identificados", "");
        else ej.put("identificados", ejecucion.identificados());
        ArrayNode filas = ej.putArray("filas");
        for (Fila f : ejecucion.filas()) {
            ObjectNode n = filas.addObject();
            n.put("nombre", f.nombre());
            n.put("total", f.total());
            n.put("exitosos", f.exitosos());
            n.put("fallidos", f.fallidos());
            if (f.pendientes() == null) n.put("pendientes", "");
            else n.put("pendientes", f.pendientes());
            n.put("obs", f.obs());
        }
        ObjectNode re = d.putObject("resumen");
        re.put("mostrar", resumen.mostrar());
        re.put("titulo", resumen.titulo());
        ArrayNode acts = re.putArray("actividades");
        for (Actividad a : resumen.actividades()) {
            ObjectNode n = acts.addObject();
            n.put("nombre", a.nombre());
            n.put("avance", a.avance());
            n.put("peso", a.peso());
            n.put("fuente", a.fuente());
        }
        ObjectNode en = d.putObject("enlaces");
        en.put("mostrar", enlaces.mostrar());
        ArrayNode lista = en.putArray("lista");
        for (Enlace e : enlaces.lista()) lista.addObject().put("texto", e.texto()).put("url", e.url());
        en.put("recordatorio", enlaces.recordatorio());
        d.put("diseno_auto_v48", true);
        return d.toString();
    }

    // _num y _ent de la 4.13
    static double numero(JsonNode v, double defecto) {
        if (v == null || v.isMissingNode() || v.isNull()) return defecto;
        if (v.isNumber()) return v.asDouble();
        try {
            return Double.parseDouble(v.asText().replace("%", "").replace(",", ".").strip());
        } catch (NumberFormatException e) {
            return defecto;
        }
    }

    static int entero(JsonNode v) {
        return (int) Math.max(0, Math.rint(numero(v, 0)));
    }

    private static String texto(JsonNode n, String campo) {
        JsonNode v = n.path(campo);
        return v.isMissingNode() || v.isNull() ? "" : v.asText();
    }

    private static boolean bool(JsonNode n, String campo, boolean defecto) {
        JsonNode v = n.path(campo);
        return v.isMissingNode() || v.isNull() ? defecto : v.asBoolean(defecto);
    }
}
