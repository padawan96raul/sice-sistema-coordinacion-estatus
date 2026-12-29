package mx.gob.imss.mssice.equipo.projection;

import java.time.Instant;

/** Persona con proyectos activos cuya contraseña del Instituto («Mi conexión») no sirve para el envío automático. */
public interface ConexionPendienteProjection {
    String getCveCuenta();
    String getNomCuenta();
    /** sin_capturar, rechazada o vencida. */
    String getCveEstado();
    /** Desde cuándo: el primer rechazo, o la captura si está vencida; nulo si no está capturada. */
    Instant getStpDesde();
    Integer getNumProyectosActivos();
}
