package mx.gob.imss.mssice.proyectos.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Destinatario del correo; cve_tipo_destinatario es para o cc (sicec_tipo_destinatario). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DestinatarioDto {

    @JsonProperty("cve_tipo_destinatario")
    private String cveTipoDestinatario;

    @JsonProperty("nom_destinatario")
    private String nomDestinatario;

    @JsonProperty("ref_correo")
    private String refCorreo;
}
