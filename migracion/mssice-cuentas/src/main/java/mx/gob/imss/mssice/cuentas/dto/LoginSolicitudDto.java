package mx.gob.imss.mssice.cuentas.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
public class LoginSolicitudDto {
    /** Usuario de red, sin dominio. */
    private String usuario;
    /** Nunca se registra en bitacora ni se guarda: solo viaja al Directorio Activo. */
    @ToString.Exclude
    private String password;
}
