package mx.gob.imss.mssice.envios.service;

import mx.gob.imss.mssice.envios.dto.ArchivoDescarga;
import mx.gob.imss.mssice.envios.dto.AvanceDto;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;
import org.springframework.web.multipart.MultipartFile;

/** Captura del avance del correo (tabla de ejecución, resumen de actividades, enlaces y nota). */
public interface AvanceService {

    /** Lo guardado, con lo que propone la 4.13 si aún no hay nada, y el cálculo. Operativo dueño o jefe. */
    ResponseServiceDto consultar(Long idProyecto);

    /** Reemplaza el avance y la nota. Solo el operativo dueño. */
    ResponseServiceDto guardar(Long idProyecto, AvanceDto avance);

    /** El «Formato de ejecución de CP» (.xlsx) con los criterios y la tabla de ejecución guardada. Operativo dueño o jefe. */
    ArchivoDescarga descargarFormato(Long idProyecto);

    /** Carga el formato lleno (o el SGMP de Diseño y Ejecución): si cumple, reemplaza la tabla de ejecución. Solo el operativo dueño. */
    ResponseServiceDto cargarFormato(Long idProyecto, MultipartFile archivo);
}
