package mx.gob.imss.mssice.equipo.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Configuración del resumen al jefe (la sección «Resumen automático» de Configuración en la 4.13). Se guarda en los parámetros
 * resumen_activo, resumen_dias, resumen_hora y resumen_para de sicep_parametro.
 */
public record SolicitudResumenJefeDto(
        @JsonProperty("ind_activo") @NotNull Boolean indActivo,
        /** 0 = lunes … 6 = domingo. */
        @JsonProperty("num_dias") @NotEmpty @Size(max = 7) List<@NotNull @Min(0) @Max(6) Integer> numDias,
        @JsonProperty("ref_hora") @NotNull @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$") String refHora,
        /** Correos separados por coma; vacío = el primer jefe vigente con correo. */
        @JsonProperty("ref_para") @Size(max = 1000) String refPara) {
}
