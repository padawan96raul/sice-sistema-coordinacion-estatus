package mx.gob.imss.mssice.tfs.projection;

import java.time.Instant;

/** Lo que este micro lee de sicet_proyecto: dueño, configuración de TFS y estado de la última sincronización. */
public interface ProyectoTfsProjection {

    Long getIdProyecto();

    String getNomProyecto();

    String getCveCuenta();

    String getRefConsultaUrl();

    String getRefEnlaceTfs();

    String getCveAgrupacionCaso();

    Instant getStpUltimaSync();

    String getDesErrorSync();
}
