package mx.gob.imss.mssice.envios.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;

/** Vista previa del correo de estatus tal como saldría ahora. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CorreoDto {

    @JsonProperty("id_proyecto")
    private Long idProyecto;

    @JsonProperty("nom_proyecto")
    private String nomProyecto;

    @JsonProperty("des_asunto")
    private String desAsunto;

    /** «Nombre <correo>» o el correo. */
    @JsonProperty("ref_para")
    private List<String> refPara;

    @JsonProperty("ref_cc")
    private List<String> refCc;

    /** Cuerpo HTML con estilos en línea; el portal lo muestra en un iframe aislado. */
    @JsonProperty("des_html")
    private String desHtml;

    @JsonProperty("des_texto")
    private String desTexto;

    /** Lo capturado (avance, nota y tareas manuales) no cambió desde el último envío. */
    @JsonProperty("ind_sin_cambios")
    private Boolean indSinCambios;

    /** El relay SMTP está prendido en este ambiente; si no, solo hay .eml. */
    @JsonProperty("ind_smtp_habilitado")
    private Boolean indSmtpHabilitado;

    /** Lo que falta o lo que esta versión todavía no incluye en el correo. */
    @JsonProperty("des_avisos")
    private List<String> desAvisos;
}
