package mx.gob.imss.mssice.envios.service;

import mx.gob.imss.mssice.envios.dto.ArchivoDescarga;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;
import mx.gob.imss.mssice.envios.dto.SolicitudEnvioDto;

public interface EnvioService {

    /** El correo como saldría ahora, con sus destinatarios y avisos. Operativo dueño o jefe. */
    ResponseServiceDto vistaPrevia(Long idProyecto);

    /** El .eml para abrir en Outlook y enviar desde el buzón de la persona. Solo el operativo dueño; queda en el historial. */
    ArchivoDescarga generarEml(Long idProyecto);

    /** Envío por el relay SMTP institucional. 503 si el canal está apagado en el ambiente. Solo el operativo dueño. */
    ResponseServiceDto enviar(Long idProyecto, SolicitudEnvioDto solicitud);

    /** Historial, más reciente primero. El jefe ve todos; el operativo, los de sus proyectos. */
    ResponseServiceDto historial(Long idProyecto, int pagina, int tamano);
}
