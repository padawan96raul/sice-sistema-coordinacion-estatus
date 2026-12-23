package mx.gob.imss.mssice.cuentas.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

/** Cambio de la contrasena propia (modo local). */
@Data
@NoArgsConstructor
public class CambioContrasenaDto {
    @ToString.Exclude
    private String passwordActual;
    @ToString.Exclude
    private String passwordNueva;
}
