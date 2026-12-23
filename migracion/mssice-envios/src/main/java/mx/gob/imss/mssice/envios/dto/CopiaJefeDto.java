package mx.gob.imss.mssice.envios.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Copia de cada correo de estatus al jefe de área (copia_jefe de la 4.13). Al guardar van {@code ind_activa} y {@code ref_para}
 * (correos separados por coma; vacío = los jefes con correo en su cuenta). {@code destinatarios} (a quién va hoy) y {@code avisos}
 * solo salen.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CopiaJefeDto(
        @JsonProperty("ind_activa") Boolean indActiva,
        @JsonProperty("ref_para") String refPara,
        @JsonProperty("destinatarios") List<String> destinatarios,
        @JsonProperty("avisos") List<String> avisos) {
}
