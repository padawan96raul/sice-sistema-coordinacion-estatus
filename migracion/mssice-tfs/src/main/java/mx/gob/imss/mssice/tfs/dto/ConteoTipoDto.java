package mx.gob.imss.mssice.tfs.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConteoTipoDto {

    @JsonProperty("cve_tipo_item_tfs")
    private String cveTipoItemTfs;

    @JsonProperty("des_tipo_item_tfs")
    private String desTipoItemTfs;

    @JsonProperty("num_elementos")
    private Integer numElementos;

    /** Nulo si nunca se ha cargado ese tipo. */
    @JsonProperty("stp_ultima_carga")
    private Instant stpUltimaCarga;
}
