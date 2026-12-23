package mx.gob.imss.mssice.envios.projection;

public interface CasoCorreoProjection {
    String getNomArea();
    Integer getNumIdentificados();
    Integer getNumDisenados();
    /** manual o tfs: solo los manuales entran a la huella del estatus. */
    String getCveOrigen();
}
