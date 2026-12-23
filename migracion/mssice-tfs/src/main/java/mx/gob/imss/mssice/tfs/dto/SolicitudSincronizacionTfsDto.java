package mx.gob.imss.mssice.tfs.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import java.math.BigDecimal;
import lombok.NoArgsConstructor;

/** Nuevo periodo de la sincronización automática: 0 (solo antes del envío) a 1440 minutos. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SolicitudSincronizacionTfsDto {

    /** BigDecimal a propósito: con Integer, Jackson convierte 2.5 en 2 sin avisar y se guardaría otro valor. */
    @JsonProperty("num_minutos")
    private BigDecimal numMinutos;
}
