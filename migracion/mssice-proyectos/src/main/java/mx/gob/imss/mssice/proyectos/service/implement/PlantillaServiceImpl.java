package mx.gob.imss.mssice.proyectos.service.implement;

import static mx.gob.imss.mssice.proyectos.constants.ConstantsResponseService.MSG_ERROR_ACTUALIZACION;
import static mx.gob.imss.mssice.proyectos.constants.ConstantsResponseService.MSG_ERROR_CONSULTA;
import static mx.gob.imss.mssice.proyectos.constants.ConstantsResponseService.MSG_ERROR_ELIMINACION;
import static mx.gob.imss.mssice.proyectos.constants.ConstantsResponseService.MSG_ERROR_REGISTRO;
import static mx.gob.imss.mssice.proyectos.constants.ConstantsResponseService.MSG_EXITO_ACTUALIZACION;
import static mx.gob.imss.mssice.proyectos.constants.ConstantsResponseService.MSG_EXITO_CONSULTA;
import static mx.gob.imss.mssice.proyectos.constants.ConstantsResponseService.MSG_EXITO_ELIMINACION;
import static mx.gob.imss.mssice.proyectos.constants.ConstantsResponseService.MSG_EXITO_REGISTRO;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.proyectos.dto.PlantillaDto;
import mx.gob.imss.mssice.proyectos.dto.ResponseServiceDto;
import mx.gob.imss.mssice.proyectos.entity.PlantillaEntity;
import mx.gob.imss.mssice.proyectos.exception.IntentionalException;
import mx.gob.imss.mssice.proyectos.helpers.HelpersResponseService;
import mx.gob.imss.mssice.proyectos.repository.PlantillaRepository;
import mx.gob.imss.mssice.proyectos.repository.ProyectoRepository;
import mx.gob.imss.mssice.proyectos.service.PlantillaService;
import mx.gob.imss.mssice.proyectos.util.TokenUtil;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

@Slf4j
@Service
@RequiredArgsConstructor
public class PlantillaServiceImpl implements PlantillaService {

    private final PlantillaRepository repositorio;
    private final ProyectoRepository proyectoRepository;
    private final HelpersResponseService helpers;

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto consultar() {
        try {
            List<PlantillaDto> lista = repositorio.vigentes().stream().map(p -> PlantillaDto.builder()
                    .idPlantillaCorreo(p.getIdPlantillaCorreo()).nomPlantilla(p.getNomPlantilla()).desAsunto(p.getDesAsunto())
                    .cveSaludo(p.getCveSaludo()).desIntro(p.getDesIntro()).desCierre(p.getDesCierre()).build()).toList();
            return helpers.buildExito(MSG_EXITO_CONSULTA, lista);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_CONSULTA);
        }
    }

    @Override
    @Transactional
    public ResponseServiceDto registrar(PlantillaDto s) {
        try {
            String usuario = usuario();
            PlantillaEntity p = new PlantillaEntity();
            aplicar(p, s, null);
            p.setStpAlta(Instant.now());
            p.setCveUsuarioAlta(usuario);
            PlantillaEntity guardada = repositorio.saveAndFlush(p);
            ResponseServiceDto r = helpers.buildExito(MSG_EXITO_REGISTRO, aDto(guardada, s));
            r.setCode(HttpStatus.CREATED.value());
            return r;
        } catch (IntentionalException ie) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpers.buildError(MSG_ERROR_REGISTRO);
        }
    }

    @Override
    @Transactional
    public ResponseServiceDto actualizar(Long id, PlantillaDto s) {
        try {
            String usuario = usuario();
            PlantillaEntity p = repositorio.findByIdPlantillaCorreoAndStpBajaIsNull(id).orElseThrow(() -> noExiste(id));
            aplicar(p, s, id);
            p.setStpModifica(Instant.now());
            p.setCveUsuarioModifica(usuario);
            repositorio.saveAndFlush(p);
            return helpers.buildExito(MSG_EXITO_ACTUALIZACION, aDto(p, s));
        } catch (IntentionalException ie) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpers.buildError(MSG_ERROR_ACTUALIZACION);
        }
    }

    @Override
    @Transactional
    public ResponseServiceDto darDeBaja(Long id) {
        try {
            String usuario = usuario();
            PlantillaEntity p = repositorio.findByIdPlantillaCorreoAndStpBajaIsNull(id).orElseThrow(() -> noExiste(id));
            p.setStpBaja(Instant.now());
            p.setCveUsuarioBaja(usuario);
            repositorio.saveAndFlush(p);
            return helpers.buildExito(MSG_EXITO_ELIMINACION, null);
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpers.buildError(MSG_ERROR_ELIMINACION);
        }
    }

    private void aplicar(PlantillaEntity p, PlantillaDto s, Long excepto) throws IntentionalException {
        if (s == null) throw IntentionalException.badRequest("Falta el cuerpo de la solicitud.");
        String nombre = texto(s.getNomPlantilla(), 100, "El nombre de la plantilla");
        if (nombre == null) throw IntentionalException.badRequest("Escribe el nombre de la plantilla.");
        if (repositorio.existeNombre(nombre, excepto)) {
            throw new IntentionalException("Ya hay una plantilla con el nombre «" + nombre + "».", HttpStatus.CONFLICT, "PLANTILLA_REPETIDA");
        }
        Integer idSaludo = null;
        if (s.getCveSaludo() != null && !s.getCveSaludo().isBlank()) {
            String cve = s.getCveSaludo().trim();
            idSaludo = proyectoRepository.idSaludo(cve).orElseThrow(() -> IntentionalException.badRequest("No existe el saludo «" + cve + "»."));
        }
        String asunto = texto(s.getDesAsunto(), 300, "El asunto");
        String intro = texto(s.getDesIntro(), 4000, "La introducción");
        String cierre = texto(s.getDesCierre(), 2000, "El cierre");
        if (asunto == null && intro == null && cierre == null) {
            throw IntentionalException.badRequest("La plantilla necesita al menos el asunto, la introducción o el cierre.");
        }
        p.setNomPlantilla(nombre);
        p.setDesAsunto(asunto);
        p.setIdSaludo(idSaludo);
        p.setDesIntro(intro);
        p.setDesCierre(cierre);
    }

    private static PlantillaDto aDto(PlantillaEntity p, PlantillaDto s) {
        return PlantillaDto.builder().idPlantillaCorreo(p.getIdPlantillaCorreo()).nomPlantilla(p.getNomPlantilla())
                .desAsunto(p.getDesAsunto()).cveSaludo(p.getIdSaludo() == null ? null : s.getCveSaludo().trim())
                .desIntro(p.getDesIntro()).desCierre(p.getDesCierre()).build();
    }

    private static String texto(String v, int max, String campo) throws IntentionalException {
        if (v == null || v.isBlank()) return null;
        String t = v.trim();
        if (t.length() > max) throw IntentionalException.badRequest(campo + " admite hasta " + max + " caracteres.");
        return t;
    }

    private static IntentionalException noExiste(Long id) {
        return IntentionalException.notFound("No existe la plantilla " + id + ".");
    }

    private static String usuario() throws IntentionalException {
        String sub = TokenUtil.obtenerUsuarioDelToken();
        if (sub == null || sub.isBlank()) throw IntentionalException.forbidden("El token no trae el usuario.");
        return sub.trim().toLowerCase(Locale.ROOT);
    }
}
