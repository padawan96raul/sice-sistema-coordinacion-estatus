package mx.gob.imss.mssice.proyectos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Proyecto como lo ve el portal. En el listado no lleva destinatarios; en el detalle si. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ProyectoDto {

    @JsonProperty("id_proyecto")
    private Long idProyecto;

    @JsonProperty("nom_proyecto")
    private String nomProyecto;

    @JsonProperty("cve_cuenta")
    private String cveCuenta;

    @JsonProperty("nom_cuenta")
    private String nomCuenta;

    @JsonProperty("nom_destinatario")
    private String nomDestinatario;

    @JsonProperty("des_asunto")
    private String desAsunto;

    @JsonProperty("cve_saludo")
    private String cveSaludo;

    @JsonProperty("des_intro")
    private String desIntro;

    @JsonProperty("des_cierre")
    private String desCierre;

    @JsonProperty("ref_hora_envio")
    private String refHoraEnvio;

    @JsonProperty("ind_pausado")
    private Boolean indPausado;

    @JsonProperty("cve_agrupacion_caso")
    private String cveAgrupacionCaso;

    @JsonProperty("num_destinatarios")
    private Integer numDestinatarios;

    @JsonProperty("stp_alta")
    private Instant stpAlta;

    @JsonProperty("destinatarios")
    private List<DestinatarioDto> destinatarios;

    @JsonProperty("dias_envio")
    private List<String> diasEnvio;

    @JsonProperty("integrantes")
    private List<IntegranteDto> integrantes;
}
