package mx.gob.imss.mssice.cuentas.controller;

import java.time.Instant;
import mx.gob.imss.mssice.cuentas.projection.CuentaProjection;

/** Cuenta ficticia para las pruebas. */
record CuentaDemo(Long idCuenta, String cveCuenta, String nomCuenta, String refCorreo, String cveRol, String desRol,
                  Boolean indPendiente) implements CuentaProjection {

    static CuentaDemo operativa(String usuario) {
        return new CuentaDemo(1L, usuario, "Ana (demo)", usuario + "@ejemplo.mx", "operativo", "Operativo", false);
    }

    public Long getIdCuenta() { return idCuenta; }
    public String getCveCuenta() { return cveCuenta; }
    public String getNomCuenta() { return nomCuenta; }
    public String getRefCorreo() { return refCorreo; }
    public String getCveRol() { return cveRol; }
    public String getDesRol() { return desRol; }
    public Boolean getIndPendiente() { return indPendiente; }
    public Instant getStpUltimoAcceso() { return null; }
    public Instant getStpBaja() { return null; }
}
