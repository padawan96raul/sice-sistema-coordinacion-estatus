package mx.gob.imss.mssice.tfs.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Lo que muestra la pantalla de datos de TFS de un proyecto (importar.html de la 4.13). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResumenTfsDto {

    @JsonProperty("id_proyecto")
    private Long idProyecto;

    @JsonProperty("nom_proyecto")
    private String nomProyecto;

    @JsonProperty("ref_consulta_url")
    private String refConsultaUrl;

    @JsonProperty("ref_enlace_tfs")
    private String refEnlaceTfs;

    @JsonProperty("stp_ultima_sync")
    private Instant stpUltimaSync;

    @JsonProperty("des_error_sync")
    private String desErrorSync;

    /** false: en este ambiente no se puede sincronizar; solo cargar archivos. */
    @JsonProperty("ind_tfs_habilitado")
    private Boolean indTfsHabilitado;

    @JsonProperty("conteos")
    private List<ConteoTipoDto> conteos;
}
