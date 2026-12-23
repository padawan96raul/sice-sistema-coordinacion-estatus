package mx.gob.imss.mssice.tfs.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Sincronización automática de TFS: el periodo vigente y si el programador corre en este ambiente. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SincronizacionTfsDto {

    /** Minutos entre sincronizaciones; 0 = solo antes del envío. */
    @JsonProperty("num_minutos")
    private Integer numMinutos;

    /** false si no hay fila de tfs_sync_minutos y vale el periodo por omisión. */
    @JsonProperty("ind_configurado")
    private Boolean indConfigurado;

    /** PROGRAMADOR_HABILITADO de este micro: apagado, nada se sincroniza solo aunque haya periodo. */
    @JsonProperty("ind_programador")
    private Boolean indProgramador;

    /** TFS_HABILITADO de este micro. */
    @JsonProperty("ind_tfs_habilitado")
    private Boolean indTfsHabilitado;

    @JsonProperty("num_minutos_omision")
    private Integer numMinutosOmision;

    @JsonProperty("num_minutos_maximo")
    private Integer numMinutosMaximo;
}
