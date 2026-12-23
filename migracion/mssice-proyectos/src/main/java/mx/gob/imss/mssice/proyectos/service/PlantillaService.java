package mx.gob.imss.mssice.proyectos.service;

import mx.gob.imss.mssice.proyectos.dto.PlantillaDto;
import mx.gob.imss.mssice.proyectos.dto.ResponseServiceDto;

/** Plantillas del equipo para los textos del correo: todos las leen, el jefe las administra. */
public interface PlantillaService {
    ResponseServiceDto consultar();

    ResponseServiceDto registrar(PlantillaDto solicitud);

    ResponseServiceDto actualizar(Long id, PlantillaDto solicitud);

    ResponseServiceDto darDeBaja(Long id);
}
