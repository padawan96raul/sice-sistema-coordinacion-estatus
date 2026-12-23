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
public class ItemTfsDto {

    @JsonProperty("id_item_tfs")
    private Long idItemTfs;

    @JsonProperty("cve_tipo_item_tfs")
    private String cveTipoItemTfs;

    @JsonProperty("num_item_tfs")
    private Integer numItemTfs;

    @JsonProperty("des_titulo")
    private String desTitulo;

    @JsonProperty("tip_work_item_tfs")
    private String tipWorkItemTfs;

    @JsonProperty("nom_estado_tfs")
    private String nomEstadoTfs;

    @JsonProperty("nom_asignado")
    private String nomAsignado;

    @JsonProperty("nom_severidad")
    private String nomSeveridad;

    @JsonProperty("nom_prioridad")
    private String nomPrioridad;

    @JsonProperty("nom_area")
    private String nomArea;

    @JsonProperty("des_etiquetas")
    private String desEtiquetas;

    @JsonProperty("nom_iteracion")
    private String nomIteracion;

    @JsonProperty("stp_creado_tfs")
    private Instant stpCreadoTfs;

    @JsonProperty("stp_modificado_tfs")
    private Instant stpModificadoTfs;

    @JsonProperty("ref_url")
    private String refUrl;
}
