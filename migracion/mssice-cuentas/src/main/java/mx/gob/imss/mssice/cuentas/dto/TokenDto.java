package mx.gob.imss.mssice.cuentas.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TokenDto {
    private String accessToken;
    private String refreshToken;
    private String tokenType;
    /** Vigencia del accessToken en segundos. */
    private long expiresIn;
    /** Solo en el modo local: la contrasena es temporal y se debe cambiar antes de usar SICE. */
    private boolean primerAcceso;
}
