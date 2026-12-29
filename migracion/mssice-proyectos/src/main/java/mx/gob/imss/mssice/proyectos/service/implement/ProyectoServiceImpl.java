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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.proyectos.dto.DestinatarioDto;
import mx.gob.imss.mssice.proyectos.dto.IntegranteDto;
import mx.gob.imss.mssice.proyectos.dto.PageResponseDto;
import mx.gob.imss.mssice.proyectos.dto.ProyectoDto;
import mx.gob.imss.mssice.proyectos.dto.ProyectoSolicitudDto;
import mx.gob.imss.mssice.proyectos.dto.ResponseServiceDto;
import mx.gob.imss.mssice.proyectos.entity.DestinatarioEntity;
import mx.gob.imss.mssice.proyectos.entity.DiaEnvioEntity;
import mx.gob.imss.mssice.proyectos.entity.IntegranteEntity;
import mx.gob.imss.mssice.proyectos.entity.ProyectoEntity;
import mx.gob.imss.mssice.proyectos.exception.IntentionalException;
import mx.gob.imss.mssice.proyectos.helpers.HelpersResponseService;
import mx.gob.imss.mssice.proyectos.helpers.ProyectoMapper;
import mx.gob.imss.mssice.proyectos.projection.ProyectoProjection;
import mx.gob.imss.mssice.proyectos.repository.DestinatarioRepository;
import mx.gob.imss.mssice.proyectos.repository.DiaEnvioRepository;
import mx.gob.imss.mssice.proyectos.repository.IntegranteRepository;
import mx.gob.imss.mssice.proyectos.repository.ProyectoRepository;
import mx.gob.imss.mssice.proyectos.security.CodigoRol;
import mx.gob.imss.mssice.proyectos.service.ProyectoService;
import mx.gob.imss.mssice.proyectos.util.TokenUtil;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

@Slf4j
@RequiredArgsConstructor
@Service
public class ProyectoServiceImpl implements ProyectoService {

    private static final int TAMANO_MAXIMO = 200;
    private static final Pattern HORA = Pattern.compile("^([01]\\d|2[0-3]):[0-5]\\d$");
    private static final Pattern CORREO = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final String HORA_DEFAULT = "18:00";
    private static final String SALUDO_DEFAULT = "auto";
    private static final String AGRUPACION_DEFAULT = "area";
    private static final String TIPO_DESTINATARIO_DEFAULT = "para";
    /** Jueves, como dias_envio DEFAULT '3' de la 4.13. */
    private static final List<String> DIAS_DEFAULT = List.of("3");
    /** errorCode cuando el usuario de red entra por el Directorio Activo pero no tiene cuenta en SICE. */
    static final String CUENTA_NO_REGISTRADA = "CUENTA_NO_REGISTRADA";

    private final ProyectoRepository proyectoRepository;
    private final DestinatarioRepository destinatarioRepository;
    private final DiaEnvioRepository diaEnvioRepository;
    private final IntegranteRepository integranteRepository;
    private final ProyectoMapper mapper;
    private final HelpersResponseService helpersResponseService;

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto consultarProyectos(String busqueda, int pagina, int tamano) {
        try {
            String filtro = (busqueda == null || busqueda.isBlank()) ? null : busqueda.trim();
            String cuenta = esJefe() ? null : usuarioActual();
            PageRequest solicitud = PageRequest.of(Math.max(pagina, 0), Math.clamp(tamano, 1, TAMANO_MAXIMO));
            Page<ProyectoProjection> encontrados = proyectoRepository.buscar(cuenta, filtro, solicitud);
            return helpersResponseService.buildExito(MSG_EXITO_CONSULTA,
                    PageResponseDto.de(encontrados, mapper::toProyectoDto));
        } catch (IntentionalException ie) {
            return helpersResponseService.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpersResponseService.buildError(MSG_ERROR_CONSULTA);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto consultarProyecto(Long idProyecto) {
        try {
            boolean jefe = esJefe();
            String yo = jefe ? null : usuarioActual();
            ProyectoProjection p = proyectoRepository.consultarPorId(idProyecto)
                    .filter(x -> jefe || x.getCveCuenta().equals(yo))
                    .orElseThrow(() -> noExiste(idProyecto));
            return helpersResponseService.buildExito(MSG_EXITO_CONSULTA, armarDetalle(p));
        } catch (IntentionalException ie) {
            return helpersResponseService.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpersResponseService.buildError(MSG_ERROR_CONSULTA);
        }
    }

    @Override
    @Transactional
    public ResponseServiceDto registrarProyecto(ProyectoSolicitudDto solicitud) {
        try {
            String usuario = usuarioActual();
            Long idCuenta = proyectoRepository.idCuentaVigente(usuario).orElseThrow(this::sinCuenta);
            ProyectoEntity p = new ProyectoEntity();
            p.setIdCuenta(idCuenta);
            p.setIndPausado(false);
            p.setStpAlta(Instant.now());
            p.setCveUsuarioAlta(usuario);
            List<DestinatarioEntity> destinatarios = aplicar(p, solicitud);
            List<Integer> dias = dias(solicitud.getDiasEnvio());
            Map<String, String> integrantes = integrantes(solicitud.getIntegrantes());
            ProyectoEntity guardado = proyectoRepository.saveAndFlush(p);
            guardarDestinatarios(guardado.getIdProyecto(), destinatarios, usuario);
            guardarDias(guardado.getIdProyecto(), dias, usuario, Instant.now());
            if (integrantes != null) guardarIntegrantes(guardado.getIdProyecto(), integrantes, usuario, Instant.now());
            return detalle(guardado.getIdProyecto(), MSG_EXITO_REGISTRO, HttpStatus.CREATED);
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
    public ResponseServiceDto actualizarProyecto(Long idProyecto, ProyectoSolicitudDto solicitud) {
        try {
            String usuario = usuarioActual();
            ProyectoEntity p = propio(idProyecto, usuario);
            List<DestinatarioEntity> destinatarios = aplicar(p, solicitud);
            List<Integer> dias = dias(solicitud.getDiasEnvio());
            Map<String, String> integrantes = integrantes(solicitud.getIntegrantes());
            Instant ahora = Instant.now();
            p.setStpModifica(ahora);
            p.setCveUsuarioModifica(usuario);
            proyectoRepository.saveAndFlush(p);
            List<DestinatarioEntity> anteriores = destinatarioRepository.findByIdProyectoAndStpBajaIsNull(idProyecto);
            anteriores.forEach(d -> {
                d.setStpBaja(ahora);
                d.setCveUsuarioBaja(usuario);
            });
            // Primero la baja: el indice unico de correo solo cuenta los vigentes.
            destinatarioRepository.saveAllAndFlush(anteriores);
            guardarDestinatarios(idProyecto, destinatarios, usuario);
            guardarDias(idProyecto, dias, usuario, ahora);
            if (integrantes != null) guardarIntegrantes(idProyecto, integrantes, usuario, ahora);
            return detalle(idProyecto, MSG_EXITO_ACTUALIZACION, HttpStatus.OK);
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
    public ResponseServiceDto cambiarPausa(Long idProyecto, boolean pausado) {
        try {
            String usuario = usuarioActual();
            ProyectoEntity p = propio(idProyecto, usuario);
            p.setIndPausado(pausado);
            p.setStpModifica(Instant.now());
            p.setCveUsuarioModifica(usuario);
            proyectoRepository.saveAndFlush(p);
            return detalle(idProyecto, MSG_EXITO_ACTUALIZACION, HttpStatus.OK);
        } catch (IntentionalException ie) {
            return helpersResponseService.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpersResponseService.buildError(MSG_ERROR_ACTUALIZACION);
        }
    }

    /**
     * Baja lógica (stp_baja). En la misma transacción se dan de baja sus destinatarios, sus integrantes en copia y sus días de
     * envío (29/12/2026): así nada vigente cuelga de un proyecto dado de baja (consultas del DBA, reportes, el rol de lectura).
     * La baja no tiene vuelta desde la API; un proyecto nuevo trae sus propios destinatarios.
     */
    @Override
    @Transactional
    public ResponseServiceDto darDeBaja(Long idProyecto) {
        try {
            String usuario = usuarioActual();
            ProyectoEntity p = propio(idProyecto, usuario);
            Instant ahora = Instant.now();
            p.setStpBaja(ahora);
            p.setCveUsuarioBaja(usuario);
            proyectoRepository.saveAndFlush(p);
            destinatarioRepository.darDeBajaPorProyecto(idProyecto, usuario, ahora);
            integranteRepository.darDeBajaPorProyecto(idProyecto, usuario, ahora);
            diaEnvioRepository.darDeBajaPorProyecto(idProyecto, usuario, ahora);
            return helpersResponseService.buildExito(MSG_EXITO_ELIMINACION, null);
        } catch (IntentionalException ie) {
            return helpersResponseService.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpersResponseService.buildError(MSG_ERROR_ELIMINACION);
        }
    }

    // ---- reglas ----

    /** Valida la solicitud, la copia a la entidad y devuelve los destinatarios a guardar. */
    private List<DestinatarioEntity> aplicar(ProyectoEntity p, ProyectoSolicitudDto s) throws IntentionalException {
        if (s == null) {
            throw IntentionalException.badRequest("Falta el cuerpo de la solicitud.");
        }
        String nombre = texto(s.getNomProyecto(), 200, "El nombre del proyecto");
        if (nombre == null) {
            throw IntentionalException.badRequest("El nombre del proyecto y al menos un destinatario son obligatorios.");
        }
        String hora = s.getRefHoraEnvio() == null || s.getRefHoraEnvio().isBlank() ? HORA_DEFAULT : s.getRefHoraEnvio().trim();
        if (!HORA.matcher(hora).matches()) {
            throw IntentionalException.badRequest("La hora de envío debe ser HH:MM, de 00:00 a 23:59.");
        }
        String cveSaludo = vacio(s.getCveSaludo()) ? SALUDO_DEFAULT : s.getCveSaludo().trim();
        Integer idSaludo = proyectoRepository.idSaludo(cveSaludo)
                .orElseThrow(() -> IntentionalException.badRequest("No existe el saludo «" + cveSaludo + "»."));
        String cveAgrupacion = vacio(s.getCveAgrupacionCaso()) ? AGRUPACION_DEFAULT : s.getCveAgrupacionCaso().trim();
        Integer idAgrupacion = proyectoRepository.idAgrupacionCaso(cveAgrupacion)
                .orElseThrow(() -> IntentionalException.badRequest("No existe la agrupación «" + cveAgrupacion + "»."));
        List<DestinatarioEntity> destinatarios = destinatarios(s.getDestinatarios());

        p.setNomProyecto(nombre);
        p.setNomDestinatario(texto(s.getNomDestinatario(), 150, "El nombre del destinatario"));
        p.setDesAsunto(texto(s.getDesAsunto(), 300, "El asunto"));
        p.setDesIntro(texto(s.getDesIntro(), 4000, "La introducción"));
        p.setDesCierre(texto(s.getDesCierre(), 2000, "El cierre"));
        p.setRefHoraEnvio(hora);
        p.setIdSaludo(idSaludo);
        p.setIdAgrupacionCaso(idAgrupacion);
        return destinatarios;
    }

    private List<DestinatarioEntity> destinatarios(List<DestinatarioDto> lista) throws IntentionalException {
        if (lista == null || lista.isEmpty()) {
            throw IntentionalException.badRequest("El nombre del proyecto y al menos un destinatario son obligatorios.");
        }
        List<DestinatarioEntity> salida = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        short orden = 1;
        for (DestinatarioDto d : lista) {
            String correo = d == null || d.getRefCorreo() == null ? "" : d.getRefCorreo().trim().toLowerCase(Locale.ROOT);
            if (correo.length() > 254 || !CORREO.matcher(correo).matches()) {
                throw IntentionalException.badRequest("El correo «" + correo + "» no es válido.");
            }
            if (!vistos.add(correo)) {
                throw IntentionalException.badRequest("El correo «" + correo + "» está repetido.");
            }
            String cveTipo = vacio(d.getCveTipoDestinatario()) ? TIPO_DESTINATARIO_DEFAULT : d.getCveTipoDestinatario().trim();
            Integer idTipo = proyectoRepository.idTipoDestinatario(cveTipo)
                    .orElseThrow(() -> IntentionalException.badRequest("No existe el tipo de destinatario «" + cveTipo + "»."));
            DestinatarioEntity e = new DestinatarioEntity();
            e.setIdTipoDestinatario(idTipo);
            e.setNomDestinatario(texto(d.getNomDestinatario(), 150, "El nombre del destinatario"));
            e.setRefCorreo(correo);
            e.setNumOrden(orden++);
            salida.add(e);
        }
        return salida;
    }

    /** Ids de sicec_dia_semana. Null: jueves. Vacío: 400, porque sin día el programador nunca lo enviaría. */
    private List<Integer> dias(List<String> claves) throws IntentionalException {
        List<String> lista = claves == null ? DIAS_DEFAULT : claves;
        if (lista.isEmpty()) {
            throw IntentionalException.badRequest("Elige al menos un día de envío. Si no quieres que salga solo, pausa el proyecto.");
        }
        Set<Integer> ids = new TreeSet<>();
        for (String c : lista) {
            String cve = c == null ? "" : c.trim();
            ids.add(diaEnvioRepository.idDiaSemana(cve)
                    .orElseThrow(() -> IntentionalException.badRequest("No existe el día de envío «" + cve + "».")));
        }
        return new ArrayList<>(ids);
    }

    /** Correo -> nombre, sin repetidos. Null: no se tocan los integrantes que ya tiene. */
    private static Map<String, String> integrantes(List<IntegranteDto> lista) throws IntentionalException {
        if (lista == null) return null;
        Map<String, String> salida = new LinkedHashMap<>();
        for (IntegranteDto i : lista) {
            String correo = i == null || i.getRefCorreo() == null ? "" : i.getRefCorreo().trim().toLowerCase(Locale.ROOT);
            if (correo.length() > 254 || !CORREO.matcher(correo).matches()) {
                throw IntentionalException.badRequest("El correo del integrante «" + correo + "» no es válido.");
            }
            salida.putIfAbsent(correo, texto(i.getNomIntegrante(), 150, "El nombre del integrante"));
        }
        return salida;
    }

    /** Reemplaza los días del envío semanal: baja de los anteriores y alta de los nuevos (el índice único cuenta vigentes). */
    private void guardarDias(Long idProyecto, List<Integer> dias, String usuario, Instant ahora) throws IntentionalException {
        Integer semanal = diaEnvioRepository.idTipoSemanal()
                .orElseThrow(() -> new IntentionalException("Falta el tipo de envío semanal en el catálogo.", HttpStatus.INTERNAL_SERVER_ERROR, null));
        List<DiaEnvioEntity> anteriores = diaEnvioRepository.semanalesVigentes(idProyecto);
        anteriores.forEach(d -> {
            d.setStpBaja(ahora);
            d.setCveUsuarioBaja(usuario);
        });
        diaEnvioRepository.saveAllAndFlush(anteriores);
        List<DiaEnvioEntity> nuevos = dias.stream().map(id -> {
            DiaEnvioEntity d = new DiaEnvioEntity();
            d.setIdProyecto(idProyecto);
            d.setIdTipoEnvio(semanal);
            d.setIdDiaSemana(id);
            d.setStpAlta(ahora);
            d.setCveUsuarioAlta(usuario);
            return d;
        }).toList();
        diaEnvioRepository.saveAllAndFlush(nuevos);
    }

    private void guardarIntegrantes(Long idProyecto, Map<String, String> integrantes, String usuario, Instant ahora) {
        List<IntegranteEntity> anteriores = integranteRepository.findByIdProyectoAndStpBajaIsNull(idProyecto);
        anteriores.forEach(n -> {
            n.setStpBaja(ahora);
            n.setCveUsuarioBaja(usuario);
        });
        integranteRepository.saveAllAndFlush(anteriores);
        List<IntegranteEntity> nuevos = integrantes.entrySet().stream().map(e -> {
            IntegranteEntity n = new IntegranteEntity();
            n.setIdProyecto(idProyecto);
            n.setRefCorreo(e.getKey());
            n.setNomIntegrante(e.getValue());
            n.setIndLider(false);
            n.setIndCopia(true);
            n.setStpAlta(ahora);
            n.setCveUsuarioAlta(usuario);
            return n;
        }).toList();
        integranteRepository.saveAllAndFlush(nuevos);
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto consultarEquipo() {
        try {
            List<IntegranteDto> equipo = integranteRepository.equipo(usuarioActual()).stream().map(mapper::toIntegranteDto).toList();
            return helpersResponseService.buildExito(MSG_EXITO_CONSULTA, equipo);
        } catch (IntentionalException ie) {
            return helpersResponseService.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpersResponseService.buildError(MSG_ERROR_CONSULTA);
        }
    }

    private void guardarDestinatarios(Long idProyecto, List<DestinatarioEntity> destinatarios, String usuario) {
        Instant ahora = Instant.now();
        destinatarios.forEach(d -> {
            d.setIdProyecto(idProyecto);
            d.setStpAlta(ahora);
            d.setCveUsuarioAlta(usuario);
        });
        destinatarioRepository.saveAllAndFlush(destinatarios);
    }

    /** El proyecto vigente del usuario. Si no existe o es de otro: 404, sin decir cual de las dos. */
    private ProyectoEntity propio(Long idProyecto, String usuario) throws IntentionalException {
        ProyectoEntity p = proyectoRepository.findByIdProyectoAndStpBajaIsNull(idProyecto)
                .orElseThrow(() -> noExiste(idProyecto));
        String duenio = proyectoRepository.cveCuenta(p.getIdCuenta()).orElse(null);
        if (!usuario.equals(duenio)) {
            throw noExiste(idProyecto);
        }
        return p;
    }

    private ProyectoDto armarDetalle(ProyectoProjection p) {
        Long id = p.getIdProyecto();
        return mapper.toProyectoDto(p, destinatarioRepository.consultarVigentes(id), integranteRepository.consultarVigentes(id));
    }

    private ResponseServiceDto detalle(Long idProyecto, String mensaje, HttpStatus status) throws IntentionalException {
        ProyectoProjection p = proyectoRepository.consultarPorId(idProyecto).orElseThrow(() -> noExiste(idProyecto));
        ResponseServiceDto r = helpersResponseService.buildExito(mensaje, armarDetalle(p));
        r.setCode(status.value());
        return r;
    }

    private static String texto(String valor, int maximo, String campo) throws IntentionalException {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String limpio = valor.trim();
        if (limpio.length() > maximo) {
            throw IntentionalException.badRequest(campo + " admite hasta " + maximo + " caracteres.");
        }
        return limpio;
    }

    private static boolean vacio(String v) {
        return v == null || v.isBlank();
    }

    private static IntentionalException noExiste(Long idProyecto) {
        return IntentionalException.notFound("No existe el proyecto " + idProyecto + ".");
    }

    private IntentionalException sinCuenta() {
        return new IntentionalException("Tu usuario no tiene cuenta en SICE. Pídele al jefe de área que te dé de alta.",
                HttpStatus.FORBIDDEN, CUENTA_NO_REGISTRADA);
    }

    private static String usuarioActual() throws IntentionalException {
        String sub = TokenUtil.obtenerUsuarioDelToken();
        if (sub == null || sub.isBlank()) {
            throw IntentionalException.forbidden("El token no trae el usuario.");
        }
        return sub.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean esJefe() {
        return TokenUtil.obtenerRoles().contains(CodigoRol.JEFE);
    }
}
