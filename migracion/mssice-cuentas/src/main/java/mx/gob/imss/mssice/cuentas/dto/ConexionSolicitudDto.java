package mx.gob.imss.mssice.cuentas.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ConexionSolicitudDto {

    /** Usuario de red, con o sin DOMINIO\. Si falta, el de SICE. */
    @JsonProperty("ref_usuario")
    private String refUsuario;

    @JsonProperty("password")
    private String password;

    /** Sin la contraseña en el texto: un toString por omisión la mandaría a cualquier log. */
    @Override
    public String toString() {
        return "ConexionSolicitudDto[refUsuario=" + refUsuario + "]";
    }
}
