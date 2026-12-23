package mx.gob.imss.mssice.cuentas.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Estado de «Mi conexión»: nunca trae la contraseña, ni cifrada. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConexionDto {

    /** Usuario con que se entra a TFS y al correo; si no la ha capturado, el de SICE como sugerencia. */
    @JsonProperty("ref_usuario")
    private String refUsuario;

    @JsonProperty("ind_capturada")
    private boolean indCapturada;

    /** Cuándo la capturó o la cambió por última vez. */
    @JsonProperty("stp_actualizada")
    private Instant stpActualizada;

    @JsonProperty("num_dias")
    private Integer numDias;

    /** Pasaron 30 días o más: en el Instituto la contraseña cambia cada mes. */
    @JsonProperty("ind_vencida")
    private boolean indVencida;

    @JsonProperty("stp_rechazo_tfs")
    private Instant stpRechazoTfs;

    @JsonProperty("stp_rechazo_correo")
    private Instant stpRechazoCorreo;

    /** Hay que pedirla: sin capturar, rechazada por TFS o el correo, o vencida. */
    @JsonProperty("ind_pedir")
    private boolean indPedir;

    @JsonProperty("des_motivo")
    private String desMotivo;
}
