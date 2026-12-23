package mx.gob.imss.mssice.cuentas.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Alta y edicion de una cuenta. En la edicion cve_cuenta se ignora: el usuario de red no cambia. */
@Data
@NoArgsConstructor
public class CuentaSolicitudDto {
    @JsonProperty("cve_cuenta")
    private String cveCuenta;
    @JsonProperty("nom_cuenta")
    private String nomCuenta;
    @JsonProperty("ref_correo")
    private String refCorreo;
    @JsonProperty("cve_rol")
    private String cveRol;
    /** Solo en la edicion: false aprueba una cuenta pendiente. */
    @JsonProperty("ind_pendiente")
    private Boolean indPendiente;
}
