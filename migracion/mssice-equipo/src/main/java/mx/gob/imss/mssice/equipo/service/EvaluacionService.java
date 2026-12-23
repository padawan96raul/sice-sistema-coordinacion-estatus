package mx.gob.imss.mssice.equipo.service;

import mx.gob.imss.mssice.equipo.dto.ResponseServiceDto;
import mx.gob.imss.mssice.equipo.dto.SolicitudEvaluacionDto;

public interface EvaluacionService {

    ResponseServiceDto registrar(SolicitudEvaluacionDto solicitud);

    ResponseServiceDto listar(String pantalla, int pagina, int tamano);
}
