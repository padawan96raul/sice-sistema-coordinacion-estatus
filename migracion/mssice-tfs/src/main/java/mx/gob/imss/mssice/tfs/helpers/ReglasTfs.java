package mx.gob.imss.mssice.tfs.helpers;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import mx.gob.imss.mssice.tfs.importacion.ElementoTfs;

/**
 * Reglas de la 4.13 que se aplican al cargar elementos. El oráculo es el código Flask:
 * estado_es (sice/texto.py), clave_modulo y conjunto (app.py, sice/ajustes.py).
 */
public final class ReglasTfs {

    private static final Set<String> CONCLUIDO = Set.of("closed", "done", "resolved", "cerrado", "resuelto", "terminado",
            "completado", "completed", "finalizado", "hecho", "concluido", "atendido", "corregido", "validado");
    private static final Set<String> EN_PROCESO = Set.of("active", "in progress", "committed", "activo", "en progreso",
            "en proceso", "doing", "abierto", "open", "en curso");
    private static final Set<String> PENDIENTE = Set.of("new", "to do", "nuevo", "proposed", "propuesto", "pendiente",
            "por hacer", "approved", "aprobado");
    private static final Set<String> CANCELADO = Set.of("removed", "eliminado", "cancelado");
    private static final Pattern SEPARADOR_TITULO = Pattern.compile("\\s+[-–|]\\s+|:");

    private ReglasTfs() {
    }

    /**
     * Clave de sicec_estado_tarea para el estado de TFS. Un estado desconocido queda en_proceso: en la 4.13 se
     * guardaba el texto de TFS tal cual, pero sicet_tarea solo admite valores del catálogo.
     */
    public static String estadoTarea(String estadoTfs) {
        String s = estadoTfs == null ? "" : estadoTfs.strip().toLowerCase(Locale.ROOT);
        if (CONCLUIDO.contains(s)) return "concluido";
        if (PENDIENTE.contains(s)) return "pendiente";
        if (CANCELADO.contains(s)) return "cancelado";
        return "en_proceso"; // incluye EN_PROCESO y los desconocidos
    }

    /** Grupo de un caso para el conteo por área: por etiqueta, por prefijo del título o por área (lo normal). */
    public static String grupoCaso(ElementoTfs it, String modo) {
        if ("tag".equals(modo)) {
            String primera = (it.etiquetas() == null ? "" : it.etiquetas()).split(";")[0].strip();
            return primera.isEmpty() ? "Sin etiqueta" : primera;
        }
        if ("titulo".equals(modo)) {
            String[] partes = SEPARADOR_TITULO.split(it.titulo() == null ? "" : it.titulo(), 2);
            return partes.length > 1 && !partes[0].isBlank() ? partes[0].strip() : "General";
        }
        String corta = it.areaCorta();
        return corta.isEmpty() ? "General" : corta;
    }

    /** "Ready, Closed, Listo" → {"ready", "closed", "listo"}. */
    public static Set<String> conjunto(String texto) {
        return Arrays.stream((texto == null ? "" : texto).split(","))
                .map(x -> x.strip().toLowerCase(Locale.ROOT)).filter(x -> !x.isEmpty())
                .collect(Collectors.toSet());
    }

    /** Recorta al largo de la columna: un título de 600 caracteres no debe tumbar toda la carga. */
    public static String recortar(String texto, int largo) {
        if (texto == null || texto.isBlank()) return null;
        String t = texto.strip();
        return t.length() <= largo ? t : t.substring(0, largo);
    }
}
