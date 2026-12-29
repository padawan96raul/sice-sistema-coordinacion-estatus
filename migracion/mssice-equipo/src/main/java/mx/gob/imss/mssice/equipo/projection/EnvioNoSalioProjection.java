package mx.gob.imss.mssice.equipo.projection;

import java.time.Instant;

/** Proyecto activo cuyo estatus de la semana no salió: el último intento falló o el envío programado de hoy se perdió. */
public interface EnvioNoSalioProjection {
    Long getIdProyecto();
    String getNomProyecto();
    String getCveCuenta();
    String getNomCuenta();
    /** error o sin_registro. */
    String getCveMotivo();
    /** Cuándo falló el último intento; nulo en sin_registro. */
    Instant getStpIntento();
    /** HH:MM del envío semanal. */
    String getRefHoraEnvio();
    /** Lo que guardó el historial del intento fallido, recortado a 300 caracteres. */
    String getDesDetalle();
}
