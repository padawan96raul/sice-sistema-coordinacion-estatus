package mx.gob.imss.mssice.tfs.projection;

import java.time.Instant;

/** Un archivo vigente del proyecto en sicet_archivo. */
public interface ArchivoProjection {
    Long getIdArchivo();
    String getCveTipo();
    String getNomOriginal();
    String getRefRutaRelativa();
    String getRefMime();
    Long getNumBytes();
    String getCveSha256();
    Instant getStpAlta();
}
