package mx.gob.imss.mssice.cuentas.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Sobre de los endpoints /v1/auth: mensaje, respuesta, estatus, code (camelCase). Es distinto al
 * ResponseServiceDto de los demas a proposito: es el contrato que espera el portal del arquetipo
 * (igual que msgpia-login). No se unifica para no romper el portal.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RespuestaLoginDto<T> {
    private String mensaje;
    private T respuesta;
    private boolean estatus;
    private int code;
}
