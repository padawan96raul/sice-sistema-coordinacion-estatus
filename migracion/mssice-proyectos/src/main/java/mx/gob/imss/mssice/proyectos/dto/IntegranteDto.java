package mx.gob.imss.mssice.proyectos.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Integrante del equipo que recibe el correo del proyecto en copia (sicet_integrante), como en la 4.12. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IntegranteDto {

    @JsonProperty("nom_integrante")
    private String nomIntegrante;

    @JsonProperty("ref_correo")
    private String refCorreo;
}
