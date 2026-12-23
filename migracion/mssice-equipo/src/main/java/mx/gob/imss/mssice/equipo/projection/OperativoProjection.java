package mx.gob.imss.mssice.equipo.projection;

/** Cuenta vigente con rol operativo, aunque no tenga proyectos. */
public interface OperativoProjection {
    String getCveCuenta();
    String getNomCuenta();
    String getRefCorreo();
}
