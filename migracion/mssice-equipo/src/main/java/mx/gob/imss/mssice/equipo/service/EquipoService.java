package mx.gob.imss.mssice.equipo.service;

import mx.gob.imss.mssice.equipo.dto.ResponseServiceDto;

public interface EquipoService {

    /** Tablero: KPI, operativos, proyectos, sprints y alertas. El jefe ve a todo el equipo; el operativo, lo suyo. */
    ResponseServiceDto resumen();

    ResponseServiceDto incidencias(String cveCuenta, Long idProyecto, String severidad, String estado, String asignado, int pagina, int tamano);

    ResponseServiceDto filtrosIncidencias();

    ResponseServiceDto semanas(Long idProyecto);
}
