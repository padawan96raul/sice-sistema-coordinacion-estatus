package mx.gob.imss.mssice.equipo.projection;

import java.time.Instant;

/** Hallazgo abierto de TFS de un proyecto del equipo. */
public interface IncidenciaProjection {
    Integer getNumItem();
    String getDesTitulo();
    String getNomEstado();
    String getNomAsignado();
    String getNomSeveridad();
    String getNomArea();
    Instant getStpCreado();
    String getRefUrl();
    Long getIdProyecto();
    String getNomProyecto();
    String getCveCuenta();
    String getNomCuenta();
}
