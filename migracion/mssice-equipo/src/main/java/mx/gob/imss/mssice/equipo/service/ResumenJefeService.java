package mx.gob.imss.mssice.equipo.service;

import mx.gob.imss.mssice.equipo.dto.ResponseServiceDto;
import mx.gob.imss.mssice.equipo.dto.SolicitudResumenJefeDto;

/** Resumen del equipo por correo al jefe de área (enviar_resumen_equipo de la 4.13). */
public interface ResumenJefeService {

    /** El correo tal como saldría hoy, a quién y por qué no saldría. */
    ResponseServiceDto vistaPrevia();

    /** Envío manual por el relay. Una aprobación vale para un envío (regla 14): el portal confirma con los destinatarios. */
    ResponseServiceDto enviar();

    /** Guarda los parámetros resumen_* (activo, días, hora y destinatarios). Solo el jefe. */
    ResponseServiceDto guardarConfiguracion(SolicitudResumenJefeDto solicitud);
}
