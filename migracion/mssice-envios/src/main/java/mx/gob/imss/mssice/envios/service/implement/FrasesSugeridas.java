package mx.gob.imss.mssice.envios.service.implement;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mx.gob.imss.mssice.envios.projection.FraseProjection;
import mx.gob.imss.mssice.envios.repository.CorreoRepository;

/**
 * Las frases sugeridas vigentes por tipo (frases_por_tipo de la 4.13). Mientras nadie haya guardado frases (sicet_frase sin
 * ninguna fila, ni dadas de baja) son las de la 4.13 (FRASES_DEFAULT); la 4.13 las sembraba al crear su base. Después manda lo
 * guardado, aunque un tipo quede vacío: así el jefe puede quitar las de un tipo sin que vuelvan solas.
 */
final class FrasesSugeridas {

    static final String TAREA = "tarea";
    static final String OBSERVACION = "observacion";
    static final String NOTA = "nota";
    static final List<String> TIPOS = List.of(TAREA, OBSERVACION, NOTA);

    /** FRASES_DEFAULT de la 4.13, con el mismo texto (los «\\n» son saltos de línea al insertarlas). */
    static final Map<String, List<String>> PREDETERMINADAS = Map.of(
            TAREA, List.of("Asistencia a Dailys toda la semana", "Diseño de casos prueba", "Ejecución de casos prueba",
                    "Reporte y seguimiento de hallazgos", "Pruebas de regresión", "Revisión de documentación / requerimientos",
                    "Validación de liberación", "UX"),
            OBSERVACION, List.of("{dias_daily}\\nHorario de {horario}", "Se entregó prototipo",
                    "Avance de casos prueba: {cp_disenados} de {cp_identificados} ({avance_cp}%)",
                    "Hallazgos abiertos en TFS: {hallazgos_abiertos} de {hallazgos_total}",
                    "En espera de liberación por parte de desarrollo", "No se entregó backlog ni documento de requerimientos",
                    "Sin bloqueos"),
            NOTA, List.of("se espera a las liberaciones parciales y demos para realizar validaciones de {proyecto}.",
                    "Avance general de casos prueba {avance_cp}%; hallazgos abiertos {hallazgos_abiertos} de {hallazgos_total} registrados en TFS."));

    private FrasesSugeridas() {
    }

    record Vigentes(Map<String, List<String>> porTipo, boolean predeterminadas) {
        List<String> de(String tipo) {
            return porTipo.getOrDefault(tipo, List.of());
        }
    }

    static Vigentes vigentes(CorreoRepository repositorio) {
        if (!repositorio.hayFrasesGuardadas()) return new Vigentes(PREDETERMINADAS, true);
        return new Vigentes(guardadas(repositorio), false);
    }

    /** Solo lo guardado, sin las de la 4.13. */
    static Map<String, List<String>> guardadas(CorreoRepository repositorio) {
        Map<String, List<String>> salida = new LinkedHashMap<>();
        TIPOS.forEach(t -> salida.put(t, new ArrayList<>()));
        for (FraseProjection f : repositorio.frases()) salida.computeIfAbsent(f.getCveTipo(), k -> new ArrayList<>()).add(f.getDesFrase());
        return salida;
    }
}
