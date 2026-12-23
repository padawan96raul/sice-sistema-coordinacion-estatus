package mx.gob.imss.mssice.proyectos.service;

import mx.gob.imss.mssice.proyectos.dto.ProyectoSolicitudDto;
import mx.gob.imss.mssice.proyectos.dto.ResponseServiceDto;

/**
 * Proyectos de SICE. El operativo trabaja solo con los suyos; el jefe ve los de todos.
 * Quien pide sale del token (subject = usuario de red = cve_cuenta), nunca del cuerpo.
 */
public interface ProyectoService {

    ResponseServiceDto consultarProyectos(String busqueda, int pagina, int tamano);

    ResponseServiceDto consultarProyecto(Long idProyecto);

    ResponseServiceDto registrarProyecto(ProyectoSolicitudDto solicitud);

    ResponseServiceDto actualizarProyecto(Long idProyecto, ProyectoSolicitudDto solicitud);

    ResponseServiceDto cambiarPausa(Long idProyecto, boolean pausado);

    ResponseServiceDto darDeBaja(Long idProyecto);

    /** Cuentas del equipo con correo, para ponerlas en copia. */
    ResponseServiceDto consultarEquipo();
}
