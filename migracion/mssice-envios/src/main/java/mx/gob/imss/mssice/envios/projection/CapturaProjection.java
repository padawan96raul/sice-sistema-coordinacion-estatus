package mx.gob.imss.mssice.envios.projection;

import java.time.Instant;

/** Una captura vigente del proyecto (sicet_archivo, tipos imagen_tfs y dashboard). */
public interface CapturaProjection {
    Long getIdArchivo();
    String getCveTipo();
    String getRefRutaRelativa();
    String getRefMime();
    Instant getStpAlta();
}
