package mx.gob.imss.mssice.tfs.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Qué se cargó y cómo se leyó, para que la persona confirme que se tomaron las columnas correctas. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ResultadoCargaDto {

    @JsonProperty("cve_tipo_item_tfs")
    private String cveTipoItemTfs;

    @JsonProperty("nom_origen")
    private String nomOrigen;

    @JsonProperty("num_cargados")
    private Integer numCargados;

    /** Renglones sin ID numérico de TFS o repetidos: num_item_tfs es NOT NULL y único por tipo. */
    @JsonProperty("num_omitidos")
    private Integer numOmitidos;

    /** Hasta 10 de los ID omitidos, como venían. */
    @JsonProperty("ref_omitidos")
    private List<String> refOmitidos;

    @JsonProperty("nom_hoja")
    private String nomHoja;

    @JsonProperty("num_fila_encabezado")
    private Integer numFilaEncabezado;

    /** Campo de SICE → encabezado del archivo. */
    @JsonProperty("columnas")
    private Map<String, String> columnas;

    @JsonProperty("num_tareas")
    private Integer numTareas;

    @JsonProperty("num_grupos_casos")
    private Integer numGruposCasos;
}
