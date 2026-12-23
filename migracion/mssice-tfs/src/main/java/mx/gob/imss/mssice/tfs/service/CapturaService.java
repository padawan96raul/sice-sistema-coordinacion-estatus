package mx.gob.imss.mssice.tfs.service;

import mx.gob.imss.mssice.tfs.dto.ResponseServiceDto;
import mx.gob.imss.mssice.tfs.exception.IntentionalException;
import org.springframework.web.multipart.MultipartFile;

/** Capturas de TFS del anexo del correo (imagen de la consulta y dashboards), guardadas en el NFS. */
public interface CapturaService {

    /** Dueño o jefe. */
    ResponseServiceDto consultar(Long idProyecto);

    /** Solo el operativo dueño. Reemplaza la imagen vigente. */
    ResponseServiceDto subirImagen(Long idProyecto, MultipartFile archivo);

    ResponseServiceDto quitarImagen(Long idProyecto);

    ResponseServiceDto agregarDashboard(Long idProyecto, String titulo, String url, MultipartFile archivo);

    ResponseServiceDto quitarDashboard(Long idProyecto, Long idArchivo);

    /** El archivo, para verlo en el portal. Dueño o jefe. */
    Contenido contenido(Long idProyecto, Long idArchivo) throws IntentionalException;

    record Contenido(String mime, byte[] bytes) {
    }
}
