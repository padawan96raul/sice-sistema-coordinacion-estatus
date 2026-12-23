package mx.gob.imss.mssice.envios.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;

/**
 * Avance del proyecto para la pantalla de captura (proyecto_avance de la 4.13): tabla de ejecución, resumen de actividades,
 * enlaces y nota. El mismo cuerpo sirve para guardar; {@code calculo}, {@code ind_capturado} e {@code ind_editable} solo salen.
 * Los números llegan como BigDecimal: con Integer, Jackson convierte 2.5 en 2 sin avisar y aquí se valida que sean enteros.
 * <p>
 * {@code tareas} (actividades de la semana) y {@code casos} (CP identificados y diseñados por módulo) viven en sus tablas, no en
 * ref_avance. Al guardar, una lista nula no se toca (como «t_presente» de la 4.13) y una lista reemplaza solo los renglones
 * manuales: los que trae marcados como {@code tfs} se ignoran, porque mssice-tfs los vuelve a escribir en cada sincronización.
 * {@code estados_tarea}, {@code sugerencias_tareas} y {@code frases} (de observación y nota, para insertarlas) solo salen.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AvanceDto(
        @JsonProperty("des_titulo") String desTitulo,
        @JsonProperty("ejecucion") Ejecucion ejecucion,
        @JsonProperty("resumen") Resumen resumen,
        @JsonProperty("enlaces") Enlaces enlaces,
        @JsonProperty("des_nota") String desNota,
        @JsonProperty("ind_capturado") Boolean indCapturado,
        @JsonProperty("ind_editable") Boolean indEditable,
        @JsonProperty("calculo") Calculo calculo,
        @JsonProperty("tareas") List<Tarea> tareas,
        @JsonProperty("casos") List<Caso> casos,
        @JsonProperty("ind_limpiar_concluidas") Boolean indLimpiarConcluidas,
        @JsonProperty("estados_tarea") List<EstadoTarea> estadosTarea,
        @JsonProperty("sugerencias_tareas") List<String> sugerenciasTareas,
        @JsonProperty("frases") Frases frases) {

    public AvanceDto(String desTitulo, Ejecucion ejecucion, Resumen resumen, Enlaces enlaces, String desNota, Boolean indCapturado,
                     Boolean indEditable, Calculo calculo, List<Tarea> tareas, List<Caso> casos, Boolean indLimpiarConcluidas,
                     List<EstadoTarea> estadosTarea, List<String> sugerenciasTareas) {
        this(desTitulo, ejecucion, resumen, enlaces, desNota, indCapturado, indEditable, calculo, tareas, casos, indLimpiarConcluidas,
                estadosTarea, sugerenciasTareas, null);
    }

    /** Solo el avance, sin actividades ni casos (no los toca al guardar). */
    public AvanceDto(String desTitulo, Ejecucion ejecucion, Resumen resumen, Enlaces enlaces, String desNota, Boolean indCapturado,
                     Boolean indEditable, Calculo calculo) {
        this(desTitulo, ejecucion, resumen, enlaces, desNota, indCapturado, indEditable, calculo, null, null, null, null, null, null);
    }

    /**
     * {@code cve_estado_tarea} sale de sicec_estado_tarea. {@code id_tarea}, {@code cve_origen} (manual o tfs) y
     * {@code num_item_tfs} solo salen. {@code ind_recurrente}: se repite cada semana y no se limpia al enviar.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Tarea(
            @JsonProperty("id_tarea") Long idTarea,
            @JsonProperty("des_tarea") String desTarea,
            @JsonProperty("cve_estado_tarea") String cveEstadoTarea,
            @JsonProperty("des_observacion") String desObservacion,
            @JsonProperty("ind_recurrente") Boolean indRecurrente,
            @JsonProperty("cve_origen") String cveOrigen,
            @JsonProperty("num_item_tfs") Integer numItemTfs) {
    }

    /** Módulo o área con sus CP identificados y diseñados. {@code id_caso} y {@code cve_origen} solo salen. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Caso(
            @JsonProperty("id_caso") Long idCaso,
            @JsonProperty("nom_area") String nomArea,
            @JsonProperty("num_identificados") BigDecimal numIdentificados,
            @JsonProperty("num_disenados") BigDecimal numDisenados,
            @JsonProperty("cve_origen") String cveOrigen) {
    }

    /** Frases sugeridas (sicet_frase) que la pantalla inserta en las observaciones y en la nota. */
    public record Frases(
            @JsonProperty("observacion") List<String> observacion,
            @JsonProperty("nota") List<String> nota) {
    }

    public record EstadoTarea(
            @JsonProperty("cve_estado_tarea") String cveEstadoTarea,
            @JsonProperty("des_estado_tarea") String desEstadoTarea) {
    }

    /** {@code cve_modo_total}: promedio (de los % por fila) o cp (ejecutados entre total de CP). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Ejecucion(
            @JsonProperty("ind_mostrar") Boolean indMostrar,
            @JsonProperty("cve_modo_total") String cveModoTotal,
            @JsonProperty("num_identificados") BigDecimal numIdentificados,
            @JsonProperty("filas") List<Fila> filas) {
    }

    /** {@code num_pendientes} vacío: se calcula como total − exitosos − fallidos. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Fila(
            @JsonProperty("nom_fila") String nomFila,
            @JsonProperty("num_total") BigDecimal numTotal,
            @JsonProperty("num_exitosos") BigDecimal numExitosos,
            @JsonProperty("num_fallidos") BigDecimal numFallidos,
            @JsonProperty("num_pendientes") BigDecimal numPendientes,
            @JsonProperty("des_observacion") String desObservacion) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Resumen(
            @JsonProperty("ind_mostrar") Boolean indMostrar,
            @JsonProperty("des_titulo") String desTitulo,
            @JsonProperty("actividades") List<Actividad> actividades) {
    }

    /** {@code cve_fuente}: manual, ejecucion o diseno (estas dos se calculan de la tabla de ejecución). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Actividad(
            @JsonProperty("nom_actividad") String nomActividad,
            @JsonProperty("por_avance") BigDecimal porAvance,
            @JsonProperty("num_peso") BigDecimal numPeso,
            @JsonProperty("cve_fuente") String cveFuente) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Enlaces(
            @JsonProperty("ind_mostrar") Boolean indMostrar,
            @JsonProperty("lista") List<Enlace> lista,
            @JsonProperty("des_recordatorio") String desRecordatorio) {
    }

    /** {@code {enlace}} dentro del texto marca dónde va la dirección; sin él, va al final. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Enlace(
            @JsonProperty("des_texto") String desTexto,
            @JsonProperty("ref_url") String refUrl) {
    }

    /** Lo que el correo pintaría con lo guardado. */
    public record Calculo(
            @JsonProperty("filas") List<FilaCalculada> filas,
            @JsonProperty("totales") Totales totales,
            @JsonProperty("actividades") List<BigDecimal> actividades,
            @JsonProperty("por_total_reportar") BigDecimal porTotalReportar,
            @JsonProperty("ind_ejecucion_en_correo") boolean indEjecucionEnCorreo,
            @JsonProperty("ind_resumen_en_correo") boolean indResumenEnCorreo,
            @JsonProperty("ind_enlaces_en_correo") boolean indEnlacesEnCorreo) {
    }

    public record FilaCalculada(
            @JsonProperty("num_pendientes") int numPendientes,
            @JsonProperty("por_ejecucion") int porEjecucion) {
    }

    public record Totales(
            @JsonProperty("num_total") int numTotal,
            @JsonProperty("num_exitosos") int numExitosos,
            @JsonProperty("num_fallidos") int numFallidos,
            @JsonProperty("num_pendientes") int numPendientes,
            @JsonProperty("por_ejecucion") int porEjecucion,
            @JsonProperty("num_identificados") int numIdentificados,
            @JsonProperty("por_diseno") BigDecimal porDiseno) {
    }
}
