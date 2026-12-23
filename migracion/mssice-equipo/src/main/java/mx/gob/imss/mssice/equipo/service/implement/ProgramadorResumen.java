package mx.gob.imss.mssice.equipo.service.implement;

import java.time.Clock;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Resumen semanal automático al jefe (revisar_resumen_jefe de la 4.13). Cada minuto pregunta si hoy toca; los días, la hora
 * y el destinatario salen de sicep_parametro (resumen_*). Solo existe con PROGRAMADOR_HABILITADO=true.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "app.programador", name = "habilitado", havingValue = "true")
public class ProgramadorResumen {

    private final ResumenJefeServiceImpl resumen;
    private final Clock reloj;

    public ProgramadorResumen(ResumenJefeServiceImpl resumen, Clock reloj) {
        // Sin relay no hay por dónde enviar: mejor no arrancar que creer que el resumen sale.
        if (!resumen.smtpHabilitado())
            throw new IllegalStateException("PROGRAMADOR_HABILITADO=true necesita ENVIO_SMTP_HABILITADO=true: sin relay no hay por dónde enviar.");
        this.resumen = resumen;
        this.reloj = reloj;
        log.info("Programador del resumen al jefe encendido: revisa cada minuto en la zona {}.", reloj.getZone());
    }

    @Scheduled(initialDelay = 45, fixedDelay = 60, timeUnit = TimeUnit.SECONDS)
    public void revisar() {
        try {
            resumen.revisarProgramado(reloj.instant());
        } catch (Exception e) {
            // Una falla de base no detiene el programador: el siguiente minuto vuelve a intentar.
            log.error("Falla en el programador del resumen: {}", e.getMessage(), e);
        }
    }
}
