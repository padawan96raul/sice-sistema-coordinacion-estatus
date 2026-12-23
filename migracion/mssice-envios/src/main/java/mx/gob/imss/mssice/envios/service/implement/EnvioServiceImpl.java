package mx.gob.imss.mssice.envios.service.implement;

import static mx.gob.imss.mssice.envios.constants.ConstantsResponseService.MSG_ERROR_CONSULTA;
import static mx.gob.imss.mssice.envios.constants.ConstantsResponseService.MSG_ERROR_REGISTRO;
import static mx.gob.imss.mssice.envios.constants.ConstantsResponseService.MSG_EXITO_CONSULTA;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.net.SocketTimeoutException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.envios.config.EnvioPropiedades;
import mx.gob.imss.mssice.envios.correo.Direccion;
import mx.gob.imss.mssice.envios.correo.MensajeCorreo;
import mx.gob.imss.mssice.envios.dto.ArchivoDescarga;
import mx.gob.imss.mssice.envios.dto.CorreoDto;
import mx.gob.imss.mssice.envios.dto.PageResponseDto;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;
import mx.gob.imss.mssice.envios.dto.SolicitudEnvioDto;
import mx.gob.imss.mssice.envios.exception.IntentionalException;
import mx.gob.imss.mssice.envios.helpers.EnvioMapper;
import mx.gob.imss.mssice.envios.helpers.HelpersResponseService;
import mx.gob.imss.mssice.envios.projection.ProyectoCorreoProjection;
import mx.gob.imss.mssice.envios.repository.CorreoRepository;
import mx.gob.imss.mssice.envios.repository.EnvioRepository;
import mx.gob.imss.mssice.envios.security.CodigoRol;
import mx.gob.imss.mssice.envios.service.EnvioService;
import mx.gob.imss.mssice.envios.util.TokenUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;

/**
 * Correo de estatus: vista previa, .eml y envío por el relay (enviar_estatus de la 4.13, sin Outlook COM).
 * Una demostración nunca envía (RN-22): el relay está apagado salvo que el ambiente lo prenda, y aun prendido solo
 * manda a los dominios permitidos.
 */
@Slf4j
@Service
public class EnvioServiceImpl implements EnvioService {

    static final int TAMANO_MAXIMO = 200;

    private final CorreoRepository correoRepository;
    private final EnvioRepository envioRepository;
    private final PreparadorCorreo preparador;
    private final RegistroEnvios registro;
    private final CanalSmtp canal;
    private final EnvioPropiedades propiedades;
    private final HelpersResponseService helpers;
    private final EnvioMapper mapper;
    private final Clock reloj;
    private final ZoneId zona;

    public EnvioServiceImpl(CorreoRepository correoRepository, EnvioRepository envioRepository, PreparadorCorreo preparador,
                            RegistroEnvios registro, CanalSmtp canal, EnvioPropiedades propiedades,
                            HelpersResponseService helpers, EnvioMapper mapper, @Value("${app.zona-horaria}") String zonaHoraria) {
        this.correoRepository = correoRepository;
        this.envioRepository = envioRepository;
        this.preparador = preparador;
        this.registro = registro;
        this.canal = canal;
        this.propiedades = propiedades;
        this.helpers = helpers;
        this.mapper = mapper;
        this.reloj = Clock.systemUTC();
        this.zona = ZoneId.of(zonaHoraria);
    }

    @Override
    public ResponseServiceDto vistaPrevia(Long idProyecto) {
        try {
            CorreoPreparado c = preparador.preparar(visible(idProyecto), reloj.instant());
            return helpers.buildExito(MSG_EXITO_CONSULTA, CorreoDto.builder()
                    .idProyecto(idProyecto).nomProyecto(c.proyecto().getNomProyecto()).desAsunto(c.correo().asunto())
                    .refPara(c.para().stream().map(Direccion::texto).toList()).refCc(c.cc().stream().map(Direccion::texto).toList())
                    .desHtml(c.correo().htmlEnLinea()).desTexto(c.correo().texto()).indSinCambios(c.sinCambios())
                    .indSmtpHabilitado(propiedades.smtpHabilitado()).desAvisos(c.avisos()).build());
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_CONSULTA);
        }
    }

    @Override
    public ArchivoDescarga generarEml(Long idProyecto) {
        try {
            String usuario = TokenUtil.obtenerUsuarioDelToken();
            Instant ahora = reloj.instant();
            CorreoPreparado c = preparador.preparar(propio(idProyecto, usuario), ahora);
            exigirEnviable(c);
            // En el .eml el remitente es la persona: Outlook lo abre como mensaje sin enviar y sale de su buzón, como en la 4.13.
            MimeMessage msg = MensajeCorreo.armar(null, c.correo(), c.persona(), null, c.para(), c.cc(), Date.from(ahora), true);
            byte[] datos = MensajeCorreo.eml(msg);
            registro.registrar(c, "manual", "borrador", c.para(), c.cc(),
                    "Archivo .eml para enviar desde Outlook; SICE no lo envió.", ahora, usuario, true);
            return ArchivoDescarga.de(nombreArchivo(c.proyecto().getNomProyecto(), ahora), datos);
        } catch (IntentionalException ie) {
            return ArchivoDescarga.conError(helpers.buildIntentionalException(ie));
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return ArchivoDescarga.conError(helpers.buildError(MSG_ERROR_REGISTRO));
        }
    }

    @Override
    public ResponseServiceDto enviar(Long idProyecto, SolicitudEnvioDto solicitud) {
        try {
            String usuario = TokenUtil.obtenerUsuarioDelToken();
            ProyectoCorreoProjection p = propio(idProyecto, usuario);
            if (!propiedades.smtpHabilitado())
                throw new IntentionalException("El envío desde SICE no está habilitado en este ambiente. Descarga el .eml y envíalo desde Outlook.",
                        HttpStatus.SERVICE_UNAVAILABLE, "ENVIO_NO_HABILITADO");
            Instant ahora = reloj.instant();
            CorreoPreparado c = preparador.preparar(p, ahora);
            boolean soloAMi = solicitud != null && Boolean.TRUE.equals(solicitud.getIndSoloAMi());
            if (c.persona() == null)
                throw new IntentionalException("Tu cuenta no tiene correo registrado: pídele al jefe de área que lo capture en Cuentas.",
                        HttpStatus.CONFLICT, "CUENTA_SIN_CORREO");
            List<Direccion> para = soloAMi ? List.of(c.persona()) : c.para();
            List<Direccion> cc = soloAMi ? List.of() : c.cc();
            if (para.isEmpty())
                throw new IntentionalException("El proyecto no tiene destinatarios «Para». Agrégalos en Proyectos.",
                        HttpStatus.CONFLICT, "SIN_DESTINATARIOS");
            exigirDominios(para, cc);

            String disparo = soloAMi ? "prueba_propia" : "manual";
            String medio;
            try {
                medio = canal.enviar(c, para, cc, ahora);
            } catch (CanalSmtp.ContrasenaRechazada e) {
                registro.registrar(c, disparo, "error", para, cc, "El servidor de correo rechazó la contraseña del Instituto.",
                        ahora, usuario, false);
                throw new IntentionalException(e.getMessage(), HttpStatus.CONFLICT, CanalSmtp.RECHAZADA);
            } catch (MailException e) {
                log.warn("El relay no aceptó el correo del proyecto {}: {}", idProyecto, e.getMessage());
                boolean tiempo = causa(e, SocketTimeoutException.class);
                registro.registrar(c, disparo, "error", para, cc, "El servidor de correo no aceptó el envío"
                        + (tiempo ? " (tiempo agotado)." : "."), ahora, usuario, false);
                throw new IntentionalException(tiempo
                        ? "El servidor de correo no respondió a tiempo. No se envió; quedó en el historial."
                        : "El servidor de correo no aceptó el envío. No se envió; quedó en el historial.",
                        tiempo ? HttpStatus.GATEWAY_TIMEOUT : HttpStatus.BAD_GATEWAY, tiempo ? "SMTP_TIEMPO_AGOTADO" : "ERROR_SMTP");
            }
            boolean sinCambios = registro.registrar(c, disparo, "enviado", para, cc, medio, ahora, usuario, !soloAMi);
            String mensaje = (soloAMi ? "Se envió la prueba a " + c.persona().correo() + "." : "Correo enviado a "
                    + RegistroEnvios.destinatarios(para, cc) + ".") + (sinCambios ? " Aviso: el estatus no cambió desde el envío anterior." : "");
            return helpers.buildExito(mensaje, null);
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_REGISTRO);
        }
    }

    @Override
    public ResponseServiceDto historial(Long idProyecto, int pagina, int tamano) {
        try {
            boolean jefe = TokenUtil.obtenerRoles().contains(CodigoRol.JEFE);
            String usuario = jefe ? null : TokenUtil.obtenerUsuarioDelToken();
            PageRequest solicitud = PageRequest.of(Math.max(pagina, 0), Math.clamp(tamano, 1, TAMANO_MAXIMO));
            return helpers.buildExito(MSG_EXITO_CONSULTA,
                    PageResponseDto.de(envioRepository.buscar(idProyecto, usuario, solicitud), mapper::toEnvioDto));
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_CONSULTA);
        }
    }

    // ------------------------------------------------------------------ apoyo

    private void exigirEnviable(CorreoPreparado c) throws IntentionalException {
        if (c.para().isEmpty())
            throw new IntentionalException("El proyecto no tiene destinatarios «Para». Agrégalos en Proyectos.", HttpStatus.CONFLICT, "SIN_DESTINATARIOS");
        if (c.persona() == null)
            throw new IntentionalException("Tu cuenta no tiene correo registrado: pídele al jefe de área que lo capture en Cuentas.",
                    HttpStatus.CONFLICT, "CUENTA_SIN_CORREO");
    }

    /** Un solo destinatario fuera de la lista detiene el envío completo (RN-22: una prueba no llega a personas reales). */
    private void exigirDominios(List<Direccion> para, List<Direccion> cc) throws IntentionalException {
        String fuera = fueraDeDominios(propiedades.dominios(), para, cc);
        if (fuera != null)
            throw new IntentionalException(fuera, HttpStatus.BAD_REQUEST, "DESTINATARIO_NO_PERMITIDO");
    }

    /** El mensaje de rechazo si algún destinatario no está en los dominios permitidos; null si todos lo están. */
    static String fueraDeDominios(Set<String> permitidos, List<Direccion> para, List<Direccion> cc) {
        List<Direccion> todos = new ArrayList<>(para);
        todos.addAll(cc);
        String fuera = todos.stream().filter(d -> !permitidos.contains(d.dominio())).map(Direccion::correo).distinct()
                .collect(Collectors.joining(", "));
        return fuera.isEmpty() ? null : "No se envió: en este ambiente solo se permite enviar a "
                + String.join(", ", permitidos.stream().sorted().toList()) + ". Fuera de la lista: " + fuera + ".";
    }

    /** Lectura: el jefe ve todos; el operativo solo los suyos. Uno ajeno responde 404, como en los otros micros. */
    private ProyectoCorreoProjection visible(Long idProyecto) throws IntentionalException {
        boolean jefe = TokenUtil.obtenerRoles().contains(CodigoRol.JEFE);
        String yo = TokenUtil.obtenerUsuarioDelToken();
        return correoRepository.proyecto(idProyecto).filter(p -> jefe || p.getCveCuenta().equals(yo)).orElseThrow(() -> noExiste(idProyecto));
    }

    /** Escritura: solo el operativo dueño (el rol ya lo exige el controller). */
    private ProyectoCorreoProjection propio(Long idProyecto, String usuario) throws IntentionalException {
        return correoRepository.proyecto(idProyecto).filter(p -> p.getCveCuenta().equals(usuario)).orElseThrow(() -> noExiste(idProyecto));
    }

    private static IntentionalException noExiste(Long idProyecto) {
        return new IntentionalException("No existe el proyecto " + idProyecto + ".", HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
    }

    private String nombreArchivo(String proyecto, Instant ahora) {
        String limpio = proyecto == null ? "proyecto" : proyecto.replaceAll("[^\\p{L}\\p{N} ._-]+", "").strip().replaceAll("\\s+", " ");
        if (limpio.isEmpty()) limpio = "proyecto";
        if (limpio.length() > 80) limpio = limpio.substring(0, 80).strip();
        return "Estatus " + limpio + " " + ahora.atZone(zona).toLocalDate() + ".eml";
    }

    static String nombreOVacio(Direccion d) {
        return d.nombre() == null ? d.correo() : d.nombre();
    }

    static boolean causa(Throwable e, Class<? extends Throwable> tipo) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (tipo.isInstance(t)) return true;
            if (t instanceof MessagingException me && me.getNextException() != null && tipo.isInstance(me.getNextException())) return true;
        }
        return false;
    }
}
