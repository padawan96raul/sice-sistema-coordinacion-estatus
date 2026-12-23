package mx.gob.imss.mssice.envios.projection;

/** CP identificados y diseñados de un módulo o área: manual (editable) o contado de TFS (solo lectura). */
public interface CasoCapturaProjection {
    Long getIdCaso();
    String getNomArea();
    Integer getNumIdentificados();
    Integer getNumDisenados();
    String getCveOrigen();
}
