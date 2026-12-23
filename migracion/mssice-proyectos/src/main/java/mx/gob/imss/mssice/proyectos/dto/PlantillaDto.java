package mx.gob.imss.mssice.proyectos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Plantilla de textos del correo (sicet_plantilla_correo). En la solicitud no se manda id_plantilla_correo. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PlantillaDto {

    @JsonProperty("id_plantilla_correo")
    private Long idPlantillaCorreo;

    @JsonProperty("nom_plantilla")
    private String nomPlantilla;

    @JsonProperty("des_asunto")
    private String desAsunto;

    /** Clave de sicec_saludo; nula deja el saludo que tenga el proyecto. */
    @JsonProperty("cve_saludo")
    private String cveSaludo;

    @JsonProperty("des_intro")
    private String desIntro;

    @JsonProperty("des_cierre")
    private String desCierre;
}
