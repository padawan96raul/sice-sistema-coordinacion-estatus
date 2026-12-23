package mx.gob.imss.mssice.cuentas.projection;

import java.time.Instant;

/** Cuenta con su rol, leida con consulta nativa. */
public interface CuentaProjection {
    Long getIdCuenta();
    String getCveCuenta();
    String getNomCuenta();
    String getRefCorreo();
    String getCveRol();
    String getDesRol();
    Boolean getIndPendiente();
    Instant getStpUltimoAcceso();
    Instant getStpBaja();
}
