package mx.gob.imss.mssice.equipo.service.implement;

import static mx.gob.imss.mssice.equipo.constants.ConstantsResponseService.MSG_ERROR_CONSULTA;
import static mx.gob.imss.mssice.equipo.constants.ConstantsResponseService.MSG_ERROR_REGISTRO;
import static mx.gob.imss.mssice.equipo.constants.ConstantsResponseService.MSG_ERROR_ACTUALIZACION;
import static mx.gob.imss.mssice.equipo.constants.ConstantsResponseService.MSG_EXITO_CONSULTA;

import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import java.io.UnsupportedEncodingException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.equipo.config.EnvioPropiedades;
import mx.gob.imss.mssice.equipo.correo.CorreoResumen;
import mx.gob.imss.mssice.equipo.correo.Direccion;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.ResumenEquipoDto;
import mx.gob.imss.mssice.equipo.dto.ResponseServiceDto;
import mx.gob.imss.mssice.equipo.dto.SolicitudResumenJefeDto;
import mx.gob.imss.mssice.equipo.dto.VistaResumenJefeDto;
import mx.gob.imss.mssice.equipo.exception.IntentionalException;
import mx.gob.imss.mssice.equipo.helpers.HelpersResponseService;
import mx.gob.imss.mssice.equipo.repository.EquipoRepository;
import mx.gob.imss.mssice.equipo.service.ResumenJefeService;
import mx.gob.imss.mssice.equipo.util.TokenUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

/**
 * Resumen del equipo por correo al jefe (enviar_resumen_equipo y revisar_resumen_jefe de la 4.13). La configuración son los
 * parámetros de la 4.13 en sicep_parametro: resumen_activo, resumen_dias (0 = lunes, separados por coma; «4» = viernes),
 * resumen_hora (HH:MM, «19:00»), resumen_para y resumen_ultimo. Sale por el mismo relay que mssice-envios.
 */
@Slf4j
@Service
public class ResumenJefeServiceImpl implements ResumenJefeService {

    static final String USUARIO_PROGRAMADOR = "programador";
    static final String DIAS_DEFAULT = "4";
    static final String HORA_DEFAULT = "19:00";
    private static final DateTimeFormatter MINUTO = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final String[] DIAS = {"Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"};
    /** Sesión sin servidor: solo arma el mensaje; lo entrega el JavaMailSender. */
    private static final Session SIN_RED = Session.getInstance(new Properties());

    private final EquipoRepository repositorio;
    private final EquipoServiceImpl equipo;
    private final HelpersResponseService helpers;
    private final JavaMailSender clienteCorreo;
    private final EnvioPropiedades propiedades;
    private final Clock reloj;
    private final boolean programadorHabilitado;

    public ResumenJefeServiceImpl(EquipoRepository repositorio, EquipoServiceImpl equipo, HelpersResponseService helpers,
                                  JavaMailSender clienteCorreo, EnvioPropiedades propiedades, Clock reloj,
                                  @Value("${app.programador.habilitado}") boolean programadorHabilitado) {
        this.repositorio = repositorio;
        this.equipo = equipo;
        this.helpers = helpers;
        this.clienteCorreo = clienteCorreo;
        this.propiedades = propiedades;
        this.reloj = reloj;
        this.programadorHabilitado = programadorHabilitado;
    }

    /** Parámetros resumen_* ya interpretados. */
    record Config(boolean activo, List<Integer> dias, String hora, String para, String ultimo) {
    }

    /** El resumen calculado y armado, con sus destinatarios. */
    record Preparado(ResumenEquipoDto resumen, CorreoResumen.Armado correo, List<Direccion> para) {
        int activos() {
            return resumen.kpi().numProyectosActivos();
        }
    }

    @Override
    public ResponseServiceDto vistaPrevia() {
        try {
            Config cfg = config();
            Preparado p = preparar(cfg, reloj.instant());
            List<String> avisos = new ArrayList<>();
            if (p.para().isEmpty())
                avisos.add("No hay a quién enviarlo: el parámetro resumen_para está vacío y ningún jefe vigente tiene correo.");
            else {
                String fuera = fueraDeDominios(propiedades.dominios(), p.para());
                if (fuera != null) avisos.add(fuera);
            }
            if (p.activos() == 0) avisos.add("No hay proyectos activos: el resumen no se envía.");
            if (!propiedades.smtpHabilitado())
                avisos.add("El envío desde SICE no está habilitado en este ambiente (relay SMTP apagado).");
            if (cfg.activo() && !programadorHabilitado)
                avisos.add("El resumen automático está activo, pero el programador está apagado en este ambiente: no saldrá solo.");
            return helpers.buildExito(MSG_EXITO_CONSULTA, new VistaResumenJefeDto(p.correo().asunto(),
                    p.para().stream().map(Direccion::correo).toList(), p.correo().html(), p.activos(), propiedades.smtpHabilitado(),
                    programadorHabilitado, cfg.activo(), cfg.dias().stream().map(d -> DIAS[d]).toList(), cfg.dias(), cfg.hora(), cfg.ultimo(),
                    cfg.para(), avisos));
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_CONSULTA);
        }
    }

    @Override
    public ResponseServiceDto enviar() {
        try {
            String usuario = TokenUtil.obtenerUsuarioDelToken();
            if (!propiedades.smtpHabilitado())
                throw new IntentionalException("El envío desde SICE no está habilitado en este ambiente.",
                        HttpStatus.SERVICE_UNAVAILABLE, "ENVIO_NO_HABILITADO");
            Instant ahora = reloj.instant();
            Preparado p = preparar(config(), ahora);
            if (p.para().isEmpty())
                throw new IntentionalException("No hay a quién enviar el resumen: captura el correo del jefe en Cuentas o pide al DBA el parámetro resumen_para.",
                        HttpStatus.CONFLICT, "SIN_DESTINATARIOS");
            if (p.activos() == 0)
                throw new IntentionalException("No hay proyectos activos: no hay nada que resumir.", HttpStatus.CONFLICT, "SIN_PROYECTOS");
            String fuera = fueraDeDominios(propiedades.dominios(), p.para());
            if (fuera != null) throw new IntentionalException(fuera, HttpStatus.BAD_REQUEST, "DESTINATARIO_NO_PERMITIDO");

            String para = texto(p.para());
            MimeMessage msg;
            try {
                msg = mensaje(p, ahora);
            } catch (MessagingException e) {
                throw new IntentionalException("Un destinatario del resumen no es un correo válido: " + para + ".",
                        HttpStatus.BAD_REQUEST, "DESTINATARIO_INVALIDO");
            }
            try {
                clienteCorreo.send(msg);
            } catch (MailException e) {
                log.warn("El relay no aceptó el resumen del equipo: {}", e.getMessage());
                boolean tiempo = causa(e, SocketTimeoutException.class);
                registrar("manual", "error", para, p, "El servidor de correo no aceptó el envío" + (tiempo ? " (tiempo agotado)." : "."), ahora, usuario);
                throw new IntentionalException(tiempo
                        ? "El servidor de correo no respondió a tiempo. No se envió; quedó en el historial."
                        : "El servidor de correo no aceptó el envío. No se envió; quedó en el historial.",
                        tiempo ? HttpStatus.GATEWAY_TIMEOUT : HttpStatus.BAD_GATEWAY, tiempo ? "SMTP_TIEMPO_AGOTADO" : "ERROR_SMTP");
            }
            registrar("manual", "enviado", para, p, "Relay SMTP institucional.", ahora, usuario);
            repositorio.marcarResumen(minuto(ahora), usuario, ahora);
            return helpers.buildExito("Resumen enviado a " + para + ".", null);
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_REGISTRO);
        }
    }

    @Override
    @Transactional
    public ResponseServiceDto guardarConfiguracion(SolicitudResumenJefeDto solicitud) {
        try {
            String usuario = TokenUtil.obtenerUsuarioDelToken();
            String para = normalizarPara(solicitud.refPara());
            Instant ahora = reloj.instant();
            String dias = solicitud.numDias().stream().distinct().sorted().map(String::valueOf).collect(Collectors.joining(","));
            repositorio.guardarParametro("resumen_activo", Boolean.TRUE.equals(solicitud.indActivo()) ? "1" : "0", usuario, ahora);
            repositorio.guardarParametro("resumen_dias", dias, usuario, ahora);
            repositorio.guardarParametro("resumen_hora", solicitud.refHora(), usuario, ahora);
            repositorio.guardarParametro("resumen_para", para, usuario, ahora);
            return helpers.buildExito("Se guardó la configuración del resumen.", null);
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            // El error se responde en el sobre: sin esto se guardarían a medias los parámetros ya escritos.
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpers.buildError(MSG_ERROR_ACTUALIZACION);
        }
    }

    /**
     * Correos separados por coma, punto y coma o espacio → «a@x, b@y» en minúsculas y sin repetidos; vacío → null (el primer
     * jefe con correo). Un dominio fuera de ENVIO_DOMINIOS_PERMITIDOS sí se guarda: la vista previa lo avisa y el envío lo detiene,
     * porque la lista cambia por ambiente y la configuración viaja con la base.
     */
    static String normalizarPara(String texto) throws IntentionalException {
        if (texto == null || texto.isBlank()) return null;
        List<String> correos = Arrays.stream(texto.split("[,;\\s]+")).map(String::strip).filter(c -> !c.isEmpty())
                .map(c -> c.toLowerCase(java.util.Locale.ROOT)).distinct().toList();
        List<String> malos = correos.stream().filter(c -> !c.matches("^[a-z0-9._%+'-]+@[a-z0-9.-]+\\.[a-z]{2,}$")).toList();
        if (!malos.isEmpty())
            throw new IntentionalException("No son correos válidos: " + String.join(", ", malos) + ".", HttpStatus.BAD_REQUEST, "CORREO_INVALIDO");
        if (correos.size() > 20)
            throw new IntentionalException("El resumen va a 20 destinatarios como máximo.", HttpStatus.BAD_REQUEST, "DEMASIADOS_DESTINATARIOS");
        return String.join(", ", correos);
    }

    /**
     * Lo llama el programador cada minuto. Toca si resumen_activo = 1, hoy está en resumen_dias, ya pasó resumen_hora y
     * resumen_ultimo no es de hoy (revisar_resumen_jefe de la 4.13). Sin destinatarios o sin proyectos activos no hace nada,
     * como la 4.13. Antes de enviar toma el día con un candado en sicep_parametro: con varios pods solo uno lo envía.
     * Un error del relay queda en el historial y no se reintenta ese día (la 4.13 reintentaba cada 30 s).
     *
     * @return true si este proceso tomó el resumen de hoy (enviado o con error registrado)
     */
    public boolean revisarProgramado(Instant ahora) {
        Config cfg = config();
        LocalDateTime local = LocalDateTime.ofInstant(ahora, zona());
        String hoy = local.toLocalDate().toString();
        if (!cfg.activo() || !cfg.dias().contains(local.getDayOfWeek().getValue() - 1)
                || cfg.hora().compareTo(local.format(HORA)) > 0 || (cfg.ultimo() != null && cfg.ultimo().startsWith(hoy)))
            return false;
        Preparado p = preparar(cfg, ahora);
        if (p.para().isEmpty() || p.activos() == 0) {
            log.info("Resumen del equipo: hoy toca, pero {}.", p.para().isEmpty() ? "no hay a quién enviarlo" : "no hay proyectos activos");
            return false;
        }
        if (repositorio.tomarResumenDelDia(minuto(ahora), USUARIO_PROGRAMADOR, ahora) != 1) return false;

        String para = texto(p.para());
        String fuera = fueraDeDominios(propiedades.dominios(), p.para());
        if (fuera != null) {
            registrar("programado", "error", para, p, fuera, ahora, USUARIO_PROGRAMADOR);
            return true;
        }
        try {
            clienteCorreo.send(mensaje(p, ahora));
            registrar("programado", "enviado", para, p, "Envío programado por el relay SMTP institucional.", ahora, USUARIO_PROGRAMADOR);
            log.info("Resumen del equipo enviado a {}.", para);
        } catch (MailException | MessagingException e) {
            log.warn("El relay no aceptó el resumen programado: {}", e.getMessage());
            registrar("programado", "error", para, p, "El servidor de correo no aceptó el envío programado"
                    + (causa(e, SocketTimeoutException.class) ? " (tiempo agotado)." : "."), ahora, USUARIO_PROGRAMADOR);
        }
        return true;
    }

    boolean smtpHabilitado() {
        return propiedades.smtpHabilitado();
    }

    // ------------------------------------------------------------------ apoyo

    Config config() {
        String activo = repositorio.parametro("resumen_activo").map(String::strip).orElse("0");
        String hora = repositorio.parametro("resumen_hora").map(String::strip).filter(h -> h.matches("([01]\\d|2[0-3]):[0-5]\\d")).orElse(HORA_DEFAULT);
        String para = repositorio.parametro("resumen_para").map(String::strip).filter(s -> !s.isEmpty()).orElse(null);
        String ultimo = repositorio.parametro("resumen_ultimo").map(String::strip).filter(s -> !s.isEmpty()).orElse(null);
        return new Config("1".equals(activo), dias(repositorio.parametro("resumen_dias").orElse(null)), hora, para, ultimo);
    }

    /** «0,4» → [0, 4]; vacío o inválido → viernes, el valor por omisión de la 4.13. */
    static List<Integer> dias(String valor) {
        List<Integer> dias = valor == null ? List.of() : Arrays.stream(valor.split(",")).map(String::strip)
                .filter(s -> s.matches("[0-6]")).map(Integer::valueOf).distinct().sorted().toList();
        return dias.isEmpty() ? List.of(Integer.valueOf(DIAS_DEFAULT)) : dias;
    }

    private Preparado preparar(Config cfg, Instant ahora) {
        ResumenEquipoDto resumen = equipo.calcularResumen(null);
        CorreoResumen.Armado correo = CorreoResumen.armar(resumen, LocalDateTime.ofInstant(ahora, zona()), zona());
        return new Preparado(resumen, correo, destinatarios(cfg.para()));
    }

    /** resumen_para (separados por coma, punto y coma o espacio) o, si está vacío, el primer jefe vigente con correo. */
    List<Direccion> destinatarios(String paraConfigurado) {
        List<String> correos = paraConfigurado != null
                ? Arrays.stream(paraConfigurado.split("[,;\\s]+")).filter(s -> s.contains("@")).toList()
                : repositorio.correoJefe().stream().toList();
        return correos.stream().map(c -> new Direccion(null, c)).distinct().toList();
    }

    /** El mismo texto que mssice-envios (EnvioServiceImpl.fueraDeDominios). */
    static String fueraDeDominios(Set<String> permitidos, List<Direccion> para) {
        String fuera = para.stream().filter(d -> !permitidos.contains(d.dominio())).map(Direccion::correo).distinct()
                .collect(Collectors.joining(", "));
        return fuera.isEmpty() ? null : "No se envió: en este ambiente solo se permite enviar a "
                + String.join(", ", permitidos.stream().sorted().toList()) + ". Fuera de la lista: " + fuera + ".";
    }

    private void registrar(String disparo, String estado, String para, Preparado p, String detalle, Instant ahora, String usuario) {
        int n = repositorio.registrarResumen(disparo, estado, recortar(para, 4100), recortar(p.correo().asunto(), 300),
                recortar(detalle, 4000), ahora, usuario);
        if (n != 1) throw new IllegalStateException("Falta '" + disparo + "' o '" + estado + "' en los catálogos de envío (semillas V2).");
    }

    /** Texto plano y HTML como alternativas en base64, como el correo de estatus (armar_mensaje de la 4.13). */
    MimeMessage mensaje(Preparado p, Instant ahora) throws MessagingException {
        MimeMessage msg = new MimeMessage(SIN_RED);
        try {
            msg.setFrom(new InternetAddress(propiedades.remitente(), "SICE · Sistema de Coordinación de Estatus", StandardCharsets.UTF_8.name()));
        } catch (UnsupportedEncodingException e) {
            throw new MessagingException("Codificación no disponible", e);
        }
        InternetAddress[] para = new InternetAddress[p.para().size()];
        for (int i = 0; i < para.length; i++) {
            para[i] = new InternetAddress(p.para().get(i).correo(), true);
            para[i].validate();
        }
        msg.setRecipients(Message.RecipientType.TO, para);
        msg.setSubject(p.correo().asunto(), StandardCharsets.UTF_8.name());
        msg.setSentDate(Date.from(ahora));
        MimeBodyPart texto = new MimeBodyPart();
        texto.setText(p.correo().texto(), StandardCharsets.UTF_8.name());
        texto.setHeader("Content-Transfer-Encoding", "base64");
        MimeBodyPart html = new MimeBodyPart();
        html.setContent(p.correo().html(), "text/html; charset=UTF-8");
        html.setHeader("Content-Transfer-Encoding", "base64");
        MimeMultipart alternativas = new MimeMultipart("alternative");
        alternativas.addBodyPart(texto);
        alternativas.addBodyPart(html);
        msg.setContent(alternativas);
        msg.saveChanges();
        return msg;
    }

    private ZoneId zona() {
        return reloj.getZone();
    }

    private String minuto(Instant ahora) {
        return LocalDateTime.ofInstant(ahora, zona()).format(MINUTO);
    }

    private static String texto(List<Direccion> para) {
        return para.stream().map(Direccion::texto).collect(Collectors.joining(", "));
    }

    private static String recortar(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    static boolean causa(Throwable e, Class<? extends Throwable> tipo) {
        for (Throwable t = e; t != null; t = t.getCause()) if (tipo.isInstance(t)) return true;
        return false;
    }
}
