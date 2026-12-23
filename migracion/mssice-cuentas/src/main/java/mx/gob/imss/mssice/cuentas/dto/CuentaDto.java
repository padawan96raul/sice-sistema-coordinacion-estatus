package mx.gob.imss.mssice.cuentas.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.ToString;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Cuenta de SICE como la ve el jefe en la administracion. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CuentaDto {
    @JsonProperty("id_cuenta")
    private Long idCuenta;
    @JsonProperty("cve_cuenta")
    private String cveCuenta;
    @JsonProperty("nom_cuenta")
    private String nomCuenta;
    @JsonProperty("ref_correo")
    private String refCorreo;
    @JsonProperty("cve_rol")
    private String cveRol;
    @JsonProperty("des_rol")
    private String desRol;
    @JsonProperty("ind_pendiente")
    private Boolean indPendiente;
    @JsonProperty("stp_ultimo_acceso")
    private Instant stpUltimoAcceso;
    /** Solo en el modo local: si la cuenta tiene contrasena de SICE. */
    @JsonProperty("ind_tiene_contrasena")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean indTieneContrasena;
    /**
     * Solo en el modo local, solo en la respuesta del alta o del restablecimiento: la contrasena temporal que el jefe le
     * entrega a la persona. No se guarda ni se vuelve a mostrar; se cambia al entrar.
     */
    @JsonProperty("contrasena_temporal")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @ToString.Exclude
    private String contrasenaTemporal;
}
