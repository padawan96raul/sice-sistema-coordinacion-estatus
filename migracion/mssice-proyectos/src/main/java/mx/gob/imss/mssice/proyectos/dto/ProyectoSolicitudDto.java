package mx.gob.imss.mssice.proyectos.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Alta o edicion de un proyecto. Las reglas (nombre y al menos un destinatario, como en la 4.13;
 * hora HH:MM; claves de catalogo validas) las aplica el service, que responde 400 con el motivo.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProyectoSolicitudDto {

    @JsonProperty("nom_proyecto")
    private String nomProyecto;

    @JsonProperty("nom_destinatario")
    private String nomDestinatario;

    @JsonProperty("des_asunto")
    private String desAsunto;

    /** auto, buenos_dias, buenas_tardes o buenas_noches. Si falta: auto. */
    @JsonProperty("cve_saludo")
    private String cveSaludo;

    @JsonProperty("des_intro")
    private String desIntro;

    @JsonProperty("des_cierre")
    private String desCierre;

    /** HH:MM de 00:00 a 23:59. Si falta: 18:00, como en la 4.13. */
    @JsonProperty("ref_hora_envio")
    private String refHoraEnvio;

    /** area, tag o titulo. Si falta: area. */
    @JsonProperty("cve_agrupacion_caso")
    private String cveAgrupacionCaso;

    @JsonProperty("destinatarios")
    private List<DestinatarioDto> destinatarios;

    /** Días del envío semanal: 0 = lunes ... 6 = domingo, como la 4.13. Si falta: jueves (3). Vacío no se admite. */
    @JsonProperty("dias_envio")
    private List<String> diasEnvio;

    /** Integrantes del equipo en copia. Si falta, se quedan los que ya tenía el proyecto. */
    @JsonProperty("integrantes")
    private List<IntegranteDto> integrantes;
}
