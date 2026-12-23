package mx.gob.imss.mssice.envios.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Envío por el relay. Con ind_solo_a_mi va solo a la cuenta de la persona, como «Prueba a mí» de la 4.13. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SolicitudEnvioDto {

    @JsonProperty("ind_solo_a_mi")
    private Boolean indSoloAMi;
}
