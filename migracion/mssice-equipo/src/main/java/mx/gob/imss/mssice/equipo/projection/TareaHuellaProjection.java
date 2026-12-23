package mx.gob.imss.mssice.equipo.projection;

/** Tarea manual, solo para calcular la huella del estatus (la misma que mssice-envios). */
public interface TareaHuellaProjection {
    Long getIdProyecto();
    String getDesTarea();
    String getDesEstado();
    String getDesObservacion();
}
