package mx.gob.imss.mssice.cuentas.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
public class RefreshSolicitudDto {
    @ToString.Exclude
    private String refreshToken;
}
