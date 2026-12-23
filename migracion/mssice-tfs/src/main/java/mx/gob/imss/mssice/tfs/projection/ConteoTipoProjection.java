package mx.gob.imss.mssice.tfs.projection;

import java.time.Instant;

/** Elementos vigentes de un tipo y cuándo se cargaron por última vez. */
public interface ConteoTipoProjection {

    String getCveTipoItemTfs();

    String getDesTipoItemTfs();

    Integer getNumElementos();

    Instant getStpUltimaCarga();
}
