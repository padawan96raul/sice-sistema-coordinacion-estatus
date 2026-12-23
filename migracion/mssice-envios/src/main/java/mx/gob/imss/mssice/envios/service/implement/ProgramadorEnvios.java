package mx.gob.imss.mssice.envios.service.implement;

import java.net.SocketTimeoutException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.envios.config.EnvioPropiedades;
import mx.gob.imss.mssice.envios.projection.ProyectoCorreoProjection;
import mx.gob.imss.mssice.envios.repository.CorreoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Envío semanal automático (revisar_envios de la 4.13). Cada minuto busca los proyectos a los que hoy les toca y ya pasó
 * su hora, toma cada uno con un candado en la base y lo envía por el relay como disparo «programado».
 *
 * <p>Diferencias con la 4.13: el correo sale del buzón de SICE con respuesta a la persona, no de su Outlook; y un
 * destinatario fuera de ENVIO_DOMINIOS_PERMITIDOS detiene el envío y queda como error en el historial.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "app.programador", name = "habilitado", havingValue = "true")
public class ProgramadorEnvios {

    static final String USUARIO = "programador";
    static final String DISPARO = "programado";
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final CorreoRepository correoRepository;
    private final PreparadorCorreo preparador;
    private final RegistroEnvios registro;
    private final CanalSmtp canal;
    private final EnvioPropiedades propiedades;
    private final ZoneId zona;
    private final Clock reloj = Clock.systemUTC();

    public ProgramadorEnvios(CorreoRepository correoRepository, PreparadorCorreo preparador, RegistroEnvios registro,
                             CanalSmtp canal, EnvioPropiedades propiedades, @Value("${app.zona-horaria}") String zonaHoraria) {
        // Sin relay no hay por dónde enviar: mejor no arrancar que creer que los correos salen.
        if (!propiedades.smtpHabilitado())
            throw new IllegalStateException("PROGRAMADOR_HABILITADO=true necesita ENVIO_SMTP_HABILITADO=true: sin relay no hay por dónde enviar.");
        this.correoRepository = correoRepository;
        this.preparador = preparador;
        this.registro = registro;
        this.canal = canal;
        this.propiedades = propiedades;
        this.zona = ZoneId.of(zonaHoraria);
        log.info("Programador de envíos encendido: revisa cada minuto en la zona {}.", zonaHoraria);
    }

    @Scheduled(initialDelay = 30, fixedDelay = 60, timeUnit = TimeUnit.SECONDS)
    public void revisar() {
        try {
            revisar(reloj.instant());
        } catch (Exception e) {
            // Una falla de base no detiene el programador: el siguiente minuto vuelve a intentar.
            log.error("Falla en el programador de envíos: {}", e.getMessage(), e);
        }
    }

    /** @return los proyectos que este proceso tomó y procesó (enviados o con error registrado). */
    List<Long> revisar(Instant ahora) {
        ZonedDateTime local = ahora.atZone(zona);
        LocalDate hoy = local.toLocalDate();
        String dia = String.valueOf(local.getDayOfWeek().getValue() - 1);
        List<Long> procesados = new ArrayList<>();
        for (Long id : correoRepository.pendientesDeEnvio(dia, local.format(HORA), hoy)) {
            if (!registro.tomarEnvioDelDia(id, hoy)) continue; // otro pod ya lo tomó
            try {
                enviar(id, ahora).ifPresent(r -> log.info("Envío programado del proyecto {}: {}", id, r));
                procesados.add(id);
            } catch (Exception e) {
                log.error("No se pudo procesar el envío programado del proyecto {}: {}", id, e.getMessage(), e);
            }
        }
        return procesados;
    }

    private Optional<String> enviar(Long id, Instant ahora) throws jakarta.mail.MessagingException {
        Optional<ProyectoCorreoProjection> proyecto = correoRepository.proyecto(id);
        if (proyecto.isEmpty()) return Optional.empty();
        CorreoPreparado c = preparador.preparar(proyecto.get(), ahora);
        String rechazo = c.persona() == null ? "La cuenta dueña del proyecto no tiene correo registrado; no se envió."
                : c.para().isEmpty() ? "El proyecto no tiene destinatarios «Para»; no se envió."
                : EnvioServiceImpl.fueraDeDominios(propiedades.dominios(), c.para(), c.cc());
        if (rechazo != null) {
            registro.registrar(c, DISPARO, "error", c.para(), c.cc(), rechazo, ahora, USUARIO, false);
            return Optional.of("error: " + rechazo);
        }
        String medio;
        try {
            medio = canal.enviar(c, c.para(), c.cc(), ahora);
        } catch (CanalSmtp.ContrasenaRechazada e) {
            String detalle = "El servidor de correo rechazó la contraseña del Instituto de la persona; se le pedirá otra vez.";
            registro.registrar(c, DISPARO, "error", c.para(), c.cc(), detalle, ahora, USUARIO, false);
            return Optional.of("error: " + detalle);
        } catch (MailException e) {
            boolean tiempo = EnvioServiceImpl.causa(e, SocketTimeoutException.class);
            String detalle = "El servidor de correo no aceptó el envío programado" + (tiempo ? " (tiempo agotado)." : ".");
            registro.registrar(c, DISPARO, "error", c.para(), c.cc(), detalle, ahora, USUARIO, false);
            return Optional.of("error: " + detalle + " " + e.getMessage());
        }
        boolean sinCambios = registro.registrar(c, DISPARO, "enviado", c.para(), c.cc(), "Envío programado. " + medio,
                ahora, USUARIO, true);
        return Optional.of("enviado a " + RegistroEnvios.destinatarios(c.para(), c.cc()) + (sinCambios ? " (sin cambios)" : ""));
    }
}
