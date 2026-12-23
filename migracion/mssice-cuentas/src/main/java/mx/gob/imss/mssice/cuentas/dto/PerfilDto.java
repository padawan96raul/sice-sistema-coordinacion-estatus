package mx.gob.imss.mssice.cuentas.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Datos del encabezado del portal. camelCase, como el resto del contrato de /v1/auth. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PerfilDto {
    private String usuario;
    private String nombreCompleto;
    private String correo;
    private String cveRol;
    private String desRol;
}
