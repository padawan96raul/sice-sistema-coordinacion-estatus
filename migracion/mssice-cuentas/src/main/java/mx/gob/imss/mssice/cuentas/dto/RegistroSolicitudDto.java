package mx.gob.imss.mssice.cuentas.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

/** Solicitud de cuenta que hace la propia persona desde el inicio de sesion (modo local). Queda pendiente de que el jefe la apruebe. */
@Data
@NoArgsConstructor
public class RegistroSolicitudDto {
    private String usuario;
    private String nombreCompleto;
    private String correo;
    @ToString.Exclude
    private String password;
}
