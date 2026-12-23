package mx.gob.imss.mssice.tfs.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** URL de la consulta guardada de hallazgos y enlace del proyecto en TFS. Vacío borra el valor. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConfiguracionTfsDto {

    @JsonProperty("ref_consulta_url")
    private String refConsultaUrl;

    @JsonProperty("ref_enlace_tfs")
    private String refEnlaceTfs;
}
