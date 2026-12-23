package mx.gob.imss.mssice.tfs.service;

import mx.gob.imss.mssice.tfs.dto.ResponseServiceDto;
import mx.gob.imss.mssice.tfs.dto.SolicitudSincronizacionTfsDto;

/** Configuración de la sincronización automática de TFS (parámetro tfs_sync_minutos). Solo el jefe. */
public interface SincronizacionTfsService {

    ResponseServiceDto consultar();

    ResponseServiceDto guardar(SolicitudSincronizacionTfsDto solicitud);
}
