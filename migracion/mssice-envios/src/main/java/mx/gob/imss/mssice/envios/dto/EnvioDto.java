package mx.gob.imss.mssice.envios.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.Instant;

/** Un renglón del historial de envíos. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class EnvioDto {

    @JsonProperty("id_envio")
    private Long idEnvio;

    @JsonProperty("id_proyecto")
    private Long idProyecto;

    @JsonProperty("nom_proyecto")
    private String nomProyecto;

    @JsonProperty("cve_disparo_envio")
    private String cveDisparoEnvio;

    @JsonProperty("des_disparo_envio")
    private String desDisparoEnvio;

    @JsonProperty("cve_estado_envio")
    private String cveEstadoEnvio;

    @JsonProperty("des_estado_envio")
    private String desEstadoEnvio;

    @JsonProperty("ref_destinatarios")
    private String refDestinatarios;

    @JsonProperty("des_asunto")
    private String desAsunto;

    @JsonProperty("des_detalle")
    private String desDetalle;

    @JsonProperty("ind_sin_cambios")
    private Boolean indSinCambios;

    @JsonProperty("stp_envio")
    private Instant stpEnvio;

    @JsonProperty("cve_usuario")
    private String cveUsuario;
}
