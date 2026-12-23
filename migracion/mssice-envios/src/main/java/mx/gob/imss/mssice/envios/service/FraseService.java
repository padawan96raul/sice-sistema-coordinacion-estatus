package mx.gob.imss.mssice.envios.service;

import mx.gob.imss.mssice.envios.dto.FrasesDto;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;

/** Frases sugeridas al capturar el avance (frases de la 4.13): una lista para todo el equipo. */
public interface FraseService {

    /** Las vigentes por tipo, o las de la 4.13 si nadie ha guardado. Operativo o jefe. */
    ResponseServiceDto consultar();

    /** Reemplaza las listas que vengan (una nula no se toca). Solo el jefe. */
    ResponseServiceDto guardar(FrasesDto frases);
}
