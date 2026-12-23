package mx.gob.imss.mssice.tfs.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;

/**
 * Capturas del anexo del correo: la imagen de la consulta de TFS (una por proyecto) y los dashboards (título, liga e imagen), en el
 * orden en que van en el correo. Los archivos viven en el NFS; aquí solo sus datos.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CapturasTfsDto(
        @JsonProperty("imagen") Archivo imagen,
        @JsonProperty("dashboards") List<Dashboard> dashboards,
        @JsonProperty("num_max_dashboards") int numMaxDashboards,
        @JsonProperty("num_max_bytes") long numMaxBytes) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Archivo(
            @JsonProperty("id_archivo") Long idArchivo,
            @JsonProperty("nom_original") String nomOriginal,
            @JsonProperty("ref_mime") String refMime,
            @JsonProperty("num_bytes") Long numBytes,
            @JsonProperty("stp_alta") Instant stpAlta) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Dashboard(
            @JsonProperty("des_titulo") String desTitulo,
            @JsonProperty("ref_url") String refUrl,
            @JsonProperty("archivo") Archivo archivo) {
    }
}
