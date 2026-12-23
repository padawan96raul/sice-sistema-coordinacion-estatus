package mx.gob.imss.mssice.envios.projection;

/** Una actividad de la semana para la pantalla de captura: manual (editable) o traída de TFS (solo lectura). */
public interface TareaCapturaProjection {
    Long getIdTarea();
    String getDesTarea();
    String getCveEstado();
    String getDesObservacion();
    Boolean getIndRecurrente();
    String getCveOrigen();
    Integer getNumItemTfs();
}
