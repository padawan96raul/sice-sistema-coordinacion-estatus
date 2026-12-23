package mx.gob.imss.mssice.equipo.service.implement;

import static mx.gob.imss.mssice.equipo.constants.ConstantsResponseService.MSG_ERROR_CONSULTA;
import static mx.gob.imss.mssice.equipo.constants.ConstantsResponseService.MSG_ERROR_REGISTRO;
import static mx.gob.imss.mssice.equipo.constants.ConstantsResponseService.MSG_EXITO_CONSULTA;

import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.EvaluacionDto;
import mx.gob.imss.mssice.equipo.dto.PageResponseDto;
import mx.gob.imss.mssice.equipo.dto.ResponseServiceDto;
import mx.gob.imss.mssice.equipo.dto.SolicitudEvaluacionDto;
import mx.gob.imss.mssice.equipo.entity.EvaluacionEntity;
import mx.gob.imss.mssice.equipo.exception.IntentionalException;
import mx.gob.imss.mssice.equipo.helpers.HelpersResponseService;
import mx.gob.imss.mssice.equipo.projection.EvaluacionProjection;
import mx.gob.imss.mssice.equipo.repository.EvaluacionRepository;
import mx.gob.imss.mssice.equipo.service.EvaluacionService;
import mx.gob.imss.mssice.equipo.util.TokenUtil;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Opiniones sobre las pantallas (la evaluación de la guía de la 4.13). Las deja cualquiera; las lee el jefe. */
@Slf4j
@Service
@RequiredArgsConstructor
public class EvaluacionServiceImpl implements EvaluacionService {

    private final EvaluacionRepository repositorio;
    private final HelpersResponseService helpers;
    private final Clock reloj;

    @Override
    @Transactional
    public ResponseServiceDto registrar(SolicitudEvaluacionDto solicitud) {
        try {
            String usuario = TokenUtil.obtenerUsuarioDelToken();
            Long idCuenta = repositorio.idCuenta(usuario).orElseThrow(() -> new IntentionalException(
                    "Tu cuenta no está dada de alta en SICE.", HttpStatus.NOT_FOUND, "CUENTA_NO_ENCONTRADA"));
            Integer idOpinion = repositorio.idOpinion(solicitud.cveOpinion()).orElseThrow(() -> new IntentionalException(
                    "La opinión no es válida: usa util, mejorar o descartar.", HttpStatus.BAD_REQUEST, "OPINION_NO_VALIDA"));
            EvaluacionEntity e = new EvaluacionEntity();
            e.setIdCuenta(idCuenta);
            e.setCvePantalla(solicitud.cvePantalla());
            e.setIdOpinion(idOpinion);
            String comentario = solicitud.desComentario() == null ? null : solicitud.desComentario().strip();
            e.setDesComentario(comentario == null || comentario.isEmpty() ? null : comentario);
            e.setCveUsuarioAlta(usuario);
            e.setStpAlta(Instant.now(reloj));
            repositorio.save(e);
            return helpers.buildExito("Gracias: se guardó tu opinión.", null);
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
            return helpers.buildError(MSG_ERROR_REGISTRO);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto listar(String pantalla, int pagina, int tamano) {
        try {
            PageRequest solicitud = PageRequest.of(Math.max(pagina, 0), Math.clamp(tamano, 1, EquipoServiceImpl.TAMANO_MAXIMO));
            String filtro = pantalla == null || pantalla.isBlank() ? null : pantalla.strip();
            return helpers.buildExito(MSG_EXITO_CONSULTA, PageResponseDto.de(repositorio.listar(filtro, solicitud), EvaluacionServiceImpl::aDto));
        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
            return helpers.buildError(MSG_ERROR_CONSULTA);
        }
    }

    private static EvaluacionDto aDto(EvaluacionProjection v) {
        return new EvaluacionDto(v.getIdEvaluacion(), v.getCvePantalla(), v.getCveOpinion(), v.getDesOpinion(), v.getDesComentario(),
                v.getCveCuenta(), v.getNomCuenta(), v.getStpAlta());
    }
}
