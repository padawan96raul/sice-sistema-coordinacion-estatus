package mx.gob.imss.mssice.equipo.projection;

/** Caso de prueba manual, solo para calcular la huella del estatus (la misma que mssice-envios). */
public interface CasoHuellaProjection {
    Long getIdProyecto();
    String getNomArea();
    Integer getNumIdentificados();
    Integer getNumDisenados();
}
