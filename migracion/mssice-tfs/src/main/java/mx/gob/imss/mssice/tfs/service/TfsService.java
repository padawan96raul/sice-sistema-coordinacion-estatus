package mx.gob.imss.mssice.tfs.service;

import mx.gob.imss.mssice.tfs.dto.ConfiguracionTfsDto;
import mx.gob.imss.mssice.tfs.dto.ResponseServiceDto;
import org.springframework.web.multipart.MultipartFile;

/** Datos de TFS de un proyecto: configuración, sincronización con la API, importación de archivos y consulta. */
public interface TfsService {

    ResponseServiceDto consultarResumen(Long idProyecto);

    ResponseServiceDto actualizarConfiguracion(Long idProyecto, ConfiguracionTfsDto configuracion);

    ResponseServiceDto sincronizar(Long idProyecto);

    ResponseServiceDto importar(Long idProyecto, String tipo, MultipartFile archivo, String texto);

    ResponseServiceDto consultarElementos(Long idProyecto, String tipo, int pagina, int tamano);
}
