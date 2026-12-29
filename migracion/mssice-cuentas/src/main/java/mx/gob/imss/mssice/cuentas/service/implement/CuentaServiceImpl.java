package mx.gob.imss.mssice.cuentas.service.implement;

import static mx.gob.imss.mssice.cuentas.constants.ConstantsResponseService.MSG_ERROR_ACTUALIZACION;
import static mx.gob.imss.mssice.cuentas.constants.ConstantsResponseService.MSG_ERROR_CONSULTA;
import static mx.gob.imss.mssice.cuentas.constants.ConstantsResponseService.MSG_ERROR_ELIMINACION;
import static mx.gob.imss.mssice.cuentas.constants.ConstantsResponseService.MSG_ERROR_REGISTRO;
import static mx.gob.imss.mssice.cuentas.constants.ConstantsResponseService.MSG_EXITO_ACTUALIZACION;
import static mx.gob.imss.mssice.cuentas.constants.ConstantsResponseService.MSG_EXITO_CONSULTA;
import static mx.gob.imss.mssice.cuentas.constants.ConstantsResponseService.MSG_EXITO_ELIMINACION;
import static mx.gob.imss.mssice.cuentas.constants.ConstantsResponseService.MSG_EXITO_REGISTRO;

import java.time.Instant;
import java.util.Locale;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.cuentas.contrasena.ContrasenasLocales;
import mx.gob.imss.mssice.cuentas.contrasena.ModoAutenticacion;
import mx.gob.imss.mssice.cuentas.dto.CuentaDto;
import mx.gob.imss.mssice.cuentas.dto.CuentaSolicitudDto;
import mx.gob.imss.mssice.cuentas.dto.PageResponseDto;
import mx.gob.imss.mssice.cuentas.dto.ResponseServiceDto;
import mx.gob.imss.mssice.cuentas.entity.CuentaEntity;
import mx.gob.imss.mssice.cuentas.exception.IntentionalException;
import mx.gob.imss.mssice.cuentas.helpers.CuentaMapper;
import mx.gob.imss.mssice.cuentas.helpers.HelpersResponseService;
import mx.gob.imss.mssice.cuentas.repository.ConexionRepository;
import mx.gob.imss.mssice.cuentas.repository.CuentaRepository;
import mx.gob.imss.mssice.cuentas.service.CuentaService;
import mx.gob.imss.mssice.cuentas.util.TokenUtil;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

/**
 * Administracion de cuentas (solo el jefe). Con el Directorio Activo el alta no da contrasena: entra con la de red.
 * En el modo local (servidor del equipo) el alta y el restablecimiento generan una contrasena temporal que se muestra una vez.
 * Un jefe no puede cambiar su propio rol ni darse de baja, para que el equipo no se quede sin quien administre.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class CuentaServiceImpl implements CuentaService {

    private static final int TAMANO_MAXIMO = 200;
    private static final Pattern CORREO = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final CuentaRepository cuentaRepository;
    private final CuentaMapper mapper;
    private final HelpersResponseService helpersResponseService;
    private final ModoAutenticacion modo;
    private final ContrasenasLocales contrasenas;
    private final ConexionRepository conexionRepository;

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto consultarCuentas(String busqueda, int pagina, int tamano) {
        try {
            String filtro = (busqueda == null || busqueda.isBlank()) ? null : busqueda.trim();
            PageRequest solicitud = PageRequest.of(Math.max(pagina, 0), Math.clamp(tamano, 1, TAMANO_MAXIMO));
            return helpersResponseService.buildExito(MSG_EXITO_CONSULTA,
                    PageResponseDto.de(cuentaRepository.buscar(filtro, solicitud), mapper::toCuentaDto));
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpersResponseService.buildError(MSG_ERROR_CONSULTA);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto consultarCuenta(Long idCuenta) {
        try {
            return helpersResponseService.buildExito(MSG_EXITO_CONSULTA,
                    mapper.toCuentaDto(cuentaRepository.consultarVigente(idCuenta).orElseThrow(() -> noExiste(idCuenta))));
        } catch (IntentionalException ie) {
            return helpersResponseService.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpersResponseService.buildError(MSG_ERROR_CONSULTA);
        }
    }

    @Override
    @Transactional
    public ResponseServiceDto registrarCuenta(CuentaSolicitudDto solicitud) {
        try {
            if (solicitud == null) throw IntentionalException.badRequest("Faltan los datos de la cuenta.");
            String usuario = AuthServiceImpl.normalizar(solicitud.getCveCuenta());
            String yo = TokenUtil.obtenerUsuarioDelToken();
            Instant ahora = Instant.now();
            CuentaEntity c = cuentaRepository.findByCveCuenta(usuario).orElse(null);
            if (c != null && c.getStpBaja() == null)
                throw IntentionalException.conflict("Ya existe una cuenta con el usuario de red " + usuario + ".");
            boolean reactivada = c != null;
            if (c == null) {
                c = new CuentaEntity();
                c.setCveCuenta(usuario);
                c.setCveUsuarioAlta(yo);
                c.setStpAlta(ahora);
            } else {
                // cve_cuenta es unico aun con baja: volver a dar de alta reactiva la cuenta anterior.
                c.setStpBaja(null);
                c.setCveUsuarioBaja(null);
                c.setStpModifica(ahora);
                c.setCveUsuarioModifica(yo);
            }
            aplicar(c, solicitud);
            c.setIndPendiente(false);
            Long id = cuentaRepository.saveAndFlush(c).getIdCuenta();
            // Una cuenta reactivada nunca hereda una contraseña del Instituto (protocolo del 28/12/2026), ni siquiera una
            // que se haya guardado en el mismo instante en que se daba de baja.
            if (reactivada) conexionRepository.darDeBajaPorCuenta(id, yo, ahora);
            CuentaDto dto = mapper.toCuentaDto(cuentaRepository.consultarVigente(id).orElseThrow(() -> noExiste(id)));
            if (modo.isLocal()) {
                String temporal = ContrasenasLocales.generarTemporal();
                contrasenas.establecer(id, temporal, true, yo);
                dto.setIndTieneContrasena(true);
                dto.setContrasenaTemporal(temporal);
            }
            ResponseServiceDto r = helpersResponseService.buildExito(MSG_EXITO_REGISTRO, dto);
            r.setCode(HttpStatus.CREATED.value());
            return r;
        } catch (IntentionalException ie) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpersResponseService.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpersResponseService.buildError(MSG_ERROR_REGISTRO);
        }
    }

    @Override
    @Transactional
    public ResponseServiceDto actualizarCuenta(Long idCuenta, CuentaSolicitudDto solicitud) {
        try {
            if (solicitud == null) throw IntentionalException.badRequest("Faltan los datos de la cuenta.");
            String yo = TokenUtil.obtenerUsuarioDelToken();
            CuentaEntity c = vigente(idCuenta);
            Integer rolAnterior = c.getIdRol();
            aplicar(c, solicitud);
            if (c.getCveCuenta().equals(yo) && !c.getIdRol().equals(rolAnterior))
                throw IntentionalException.conflict("No puedes cambiar tu propio rol. Pídeselo a otro jefe de área.");
            if (solicitud.getIndPendiente() != null) c.setIndPendiente(solicitud.getIndPendiente());
            c.setStpModifica(Instant.now());
            c.setCveUsuarioModifica(yo);
            cuentaRepository.saveAndFlush(c);
            return helpersResponseService.buildExito(MSG_EXITO_ACTUALIZACION,
                    mapper.toCuentaDto(cuentaRepository.consultarVigente(idCuenta).orElseThrow(() -> noExiste(idCuenta))));
        } catch (IntentionalException ie) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpersResponseService.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpersResponseService.buildError(MSG_ERROR_ACTUALIZACION);
        }
    }

    @Override
    @Transactional
    public ResponseServiceDto darDeBaja(Long idCuenta) {
        try {
            String yo = TokenUtil.obtenerUsuarioDelToken();
            CuentaEntity c = vigente(idCuenta);
            if (c.getCveCuenta().equals(yo))
                throw IntentionalException.conflict("No puedes darte de baja a ti mismo.");
            Instant ahora = Instant.now();
            c.setStpBaja(ahora);
            c.setCveUsuarioBaja(yo);
            cuentaRepository.saveAndFlush(c);
            // Protocolo de seguridad (28/12/2026): en la misma transacción se borra su contraseña del Instituto guardada.
            // Si la cuenta se reactiva, la persona la vuelve a capturar.
            conexionRepository.darDeBajaPorCuenta(c.getIdCuenta(), yo, ahora);
            return helpersResponseService.buildExito(MSG_EXITO_ELIMINACION, null);
        } catch (IntentionalException ie) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpersResponseService.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpersResponseService.buildError(MSG_ERROR_ELIMINACION);
        }
    }

    @Override
    @Transactional
    public ResponseServiceDto restablecerContrasena(Long idCuenta) {
        try {
            if (!modo.isLocal())
                throw new IntentionalException("SICE usa la cuenta de red: la contraseña la restablece Mesa de Servicio.", HttpStatus.NOT_FOUND, "NO_DISPONIBLE");
            String yo = TokenUtil.obtenerUsuarioDelToken();
            CuentaEntity c = vigente(idCuenta);
            if (c.getCveCuenta().equals(yo))
                throw IntentionalException.conflict("Tu propia contraseña la cambias desde «Cambiar contraseña», con la actual.");
            String temporal = ContrasenasLocales.generarTemporal();
            contrasenas.establecer(idCuenta, temporal, true, yo);
            // Quien pierde el control de su cuenta de SICE tampoco debe dejar guardada su contraseña del Instituto
            // (protocolo del 28/12/2026): se borra y la persona la vuelve a capturar al entrar.
            boolean conexionQuitada = conexionRepository.darDeBajaPorCuenta(idCuenta, yo, Instant.now()) > 0;
            CuentaDto dto = mapper.toCuentaDto(cuentaRepository.consultarVigente(idCuenta).orElseThrow(() -> noExiste(idCuenta)));
            dto.setIndTieneContrasena(true);
            dto.setContrasenaTemporal(temporal);
            log.info("{} restablecio la contrasena de {}", yo, c.getCveCuenta());
            return helpersResponseService.buildExito("Contraseña restablecida. Entrégala a la persona: la cambiará al entrar."
                    + (conexionQuitada ? " Por seguridad también se quitó su contraseña del Instituto guardada: la capturará de nuevo." : ""), dto);
        } catch (IntentionalException ie) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpersResponseService.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpersResponseService.buildError(MSG_ERROR_ACTUALIZACION);
        }
    }

    private void aplicar(CuentaEntity c, CuentaSolicitudDto s) throws IntentionalException {
        String nombre = s.getNomCuenta() == null ? "" : s.getNomCuenta().trim();
        if (nombre.isEmpty()) throw IntentionalException.badRequest("Escribe el nombre de la persona.");
        if (nombre.length() > 150) throw IntentionalException.badRequest("El nombre admite hasta 150 caracteres.");
        String correo = normalizarCorreo(s.getRefCorreo());
        String rol = s.getCveRol() == null ? "" : s.getCveRol().trim().toLowerCase(Locale.ROOT);
        Integer idRol = cuentaRepository.idRolVigente(rol)
                .orElseThrow(() -> IntentionalException.badRequest("El rol debe ser operativo o jefe."));
        c.setNomCuenta(nombre);
        c.setRefCorreo(correo);
        c.setIdRol(idRol);
    }

    /** null si viene vacio; minusculas; 400 si no tiene forma de correo. */
    static String normalizarCorreo(String valor) throws IntentionalException {
        String correo = valor == null || valor.isBlank() ? null : valor.trim().toLowerCase(Locale.ROOT);
        if (correo != null && (correo.length() > 254 || !CORREO.matcher(correo).matches()))
            throw IntentionalException.badRequest("El correo no es válido.");
        return correo;
    }

    private CuentaEntity vigente(Long idCuenta) throws IntentionalException {
        return cuentaRepository.findById(idCuenta).filter(c -> c.getStpBaja() == null).orElseThrow(() -> noExiste(idCuenta));
    }

    private static IntentionalException noExiste(Long idCuenta) {
        return IntentionalException.notFound("No existe la cuenta " + idCuenta + ".");
    }
}
