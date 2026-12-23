package mx.gob.imss.mssice.cuentas.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Como se entra a SICE, para que la pantalla de inicio muestre lo que corresponde. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ModoDto {
    /** directorio (usuario de red) o local (cuenta de SICE). */
    private String modo;
    /** En el modo local se puede solicitar una cuenta desde el inicio de sesion. */
    private boolean registroAbierto;
}
