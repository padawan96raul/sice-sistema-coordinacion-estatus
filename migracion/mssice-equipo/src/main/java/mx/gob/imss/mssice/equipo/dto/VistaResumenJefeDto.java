package mx.gob.imss.mssice.equipo.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** Vista previa del resumen al jefe y su configuración (parámetros resumen_* de sicep_parametro). */
public record VistaResumenJefeDto(
        @JsonProperty("des_asunto") String desAsunto,
        /** A quién se enviaría: resumen_para o, si está vacío, el primer jefe vigente con correo. */
        @JsonProperty("ref_para") List<String> refPara,
        @JsonProperty("des_html") String desHtml,
        @JsonProperty("num_proyectos_activos") int numProyectosActivos,
        /** El relay SMTP está prendido en este ambiente (ENVIO_SMTP_HABILITADO). */
        @JsonProperty("ind_smtp_habilitado") boolean indSmtpHabilitado,
        /** El programador corre en este ambiente (PROGRAMADOR_HABILITADO). */
        @JsonProperty("ind_programador_habilitado") boolean indProgramadorHabilitado,
        /** resumen_activo = 1. */
        @JsonProperty("ind_resumen_activo") boolean indResumenActivo,
        /** Días del envío programado, de lunes a domingo («Viernes»). */
        @JsonProperty("nom_dias") List<String> nomDias,
        /** Los mismos días como número (0 = lunes), para el formulario. */
        @JsonProperty("num_dias") List<Integer> numDias,
        @JsonProperty("ref_hora") String refHora,
        /** resumen_ultimo: «AAAA-MM-DD HH:MM» del último resumen tomado o enviado; nulo si nunca. */
        @JsonProperty("ref_ultimo") String refUltimo,
        /** resumen_para tal como está guardado; nulo = el primer jefe vigente con correo. */
        @JsonProperty("ref_para_configurado") String refParaConfigurado,
        /** Lo que impediría enviarlo, en palabras para el jefe. */
        @JsonProperty("avisos") List<String> avisos) {
}
