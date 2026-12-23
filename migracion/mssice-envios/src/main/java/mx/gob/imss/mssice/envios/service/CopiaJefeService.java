package mx.gob.imss.mssice.envios.service;

import mx.gob.imss.mssice.envios.dto.CopiaJefeDto;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;

/** Copia de cada correo de estatus al jefe de área: una configuración del equipo. Solo el jefe. */
public interface CopiaJefeService {

    /** Lo guardado y a quién va la copia hoy, con avisos. */
    ResponseServiceDto consultar();

    /** Guarda encendido/apagado y los destinatarios. */
    ResponseServiceDto guardar(CopiaJefeDto solicitud);
}
