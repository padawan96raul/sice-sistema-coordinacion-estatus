package mx.gob.imss.mssice.tfs.service.implement;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.tfs.config.TfsPropiedades;
import mx.gob.imss.mssice.tfs.dto.ResultadoCargaDto;
import mx.gob.imss.mssice.tfs.projection.ProyectoTfsProjection;
import mx.gob.imss.mssice.tfs.repository.ProyectoTfsRepository;
import mx.gob.imss.mssice.tfs.tfs.ErrorTfs;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sincronización automática de la consulta de hallazgos (revisar_sincronizaciones de la 4.13). Cada minuto:
 * <ul>
 *   <li>cada {@code tfs_sync_minutos} (sicep_parametro; sin fila, 60; 0 apaga lo periódico) sincroniza los proyectos con URL de
 *       consulta cuya última sincronización es más vieja; y</li>
 *   <li>los proyectos con «sincronizar antes de enviar» (ind_sync_antes) se sincronizan en los {@value #VENTANA_ANTES_MIN}
 *       minutos previos a su envío semanal, si no se sincronizaron en los últimos {@value #FRESCURA_ANTES_MIN}. Así
 *       mssice-envios encuentra los datos frescos sin llamar a este micro.</li>
 * </ul>
 * Cada proyecto se toma con un candado en la base (stp_ultima_sync) y se sincroniza con el usuario «programador». Un error
 * queda en des_error_sync, como el del botón, y no se reintenta hasta el siguiente periodo.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "app.programador", name = "habilitado", havingValue = "true")
public class ProgramadorTfs {

    static final String USUARIO = "programador";
    static final int VENTANA_ANTES_MIN = 15;
    static final int FRESCURA_ANTES_MIN = 30;
    /**
     * Tope de un ciclo. Al pasarlo, los proyectos que faltan esperan al siguiente minuto, que vuelve a consultar y pone primero a
     * los que envían pronto. Sin tope, un TFS lento (cada llamada puede esperar TFS_TIMEOUT_MS) detendría la revisión por horas.
     */
    static final Duration PRESUPUESTO_CICLO = Duration.ofMinutes(5);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final ProyectoTfsRepository proyectoRepository;
    private final AplicadorItems aplicador;
    private final SincronizadorTfs sincronizador;
    private final ZoneId zona;
    private final Clock reloj;

    @Autowired
    public ProgramadorTfs(ProyectoTfsRepository proyectoRepository, AplicadorItems aplicador, SincronizadorTfs sincronizador,
                          TfsPropiedades propiedades, @Value("${app.zona-horaria}") String zonaHoraria) {
        this(proyectoRepository, aplicador, sincronizador, propiedades, zonaHoraria, Clock.systemUTC());
    }

    /** Con reloj propio, para probar el candado y el tope del ciclo con el tiempo avanzando. */
    ProgramadorTfs(ProyectoTfsRepository proyectoRepository, AplicadorItems aplicador, SincronizadorTfs sincronizador,
                   TfsPropiedades propiedades, String zonaHoraria, Clock reloj) {
        // Sin conexión a TFS no hay qué sincronizar: mejor no arrancar que creer que los datos se actualizan solos.
        if (!propiedades.habilitado())
            throw new IllegalStateException("PROGRAMADOR_HABILITADO=true necesita TFS_HABILITADO=true: sin conexión no hay qué sincronizar.");
        this.proyectoRepository = proyectoRepository;
        this.aplicador = aplicador;
        this.sincronizador = sincronizador;
        this.zona = ZoneId.of(zonaHoraria);
        this.reloj = reloj;
        log.info("Sincronización automática de TFS encendida: revisa cada minuto en la zona {}.", zonaHoraria);
    }

    @Scheduled(initialDelay = 20, fixedDelay = 60, timeUnit = TimeUnit.SECONDS)
    public void revisar() {
        try {
            revisar(reloj.instant());
        } catch (Exception e) {
            // Una falla de base no detiene el programador: el siguiente minuto vuelve a intentar.
            log.error("Falla en la sincronización automática de TFS: {}", e.getMessage(), e);
        }
    }

    /** @return los proyectos que este proceso tomó y sincronizó (con éxito o con el error registrado). */
    List<Long> revisar(Instant ahora) {
        int minutos = minutos();
        ZonedDateTime local = ahora.atZone(zona);
        LocalDate hoy = local.toLocalDate();
        String dia = String.valueOf(local.getDayOfWeek().getValue() - 1);
        LocalTime t = local.toLocalTime();
        String desde = t.format(HORA);
        // La ventana no cruza la medianoche: un envío a las 00:05 se sincroniza solo con lo periódico.
        LocalTime fin = t.plusMinutes(VENTANA_ANTES_MIN);
        String hasta = fin.isBefore(t) ? "23:59" : fin.format(HORA);
        Instant limitePeriodico = minutos > 0 ? ahora.minus(Duration.ofMinutes(minutos)) : null;
        Instant limiteAntes = ahora.minus(Duration.ofMinutes(FRESCURA_ANTES_MIN));
        // El candado acepta lo que aceptan los dos criterios: el más corto de los dos plazos.
        Duration plazoCandado = Duration.ofMinutes(minutos > 0 ? Math.min(minutos, FRESCURA_ANTES_MIN) : FRESCURA_ANTES_MIN);

        List<Long> procesados = new ArrayList<>();
        for (Long id : proyectoRepository.pendientesDeSincronizar(limitePeriodico, dia, desde, hasta, hoy, limiteAntes)) {
            // La hora real de cada candado, no la del inicio del ciclo: con la del inicio, en un ciclo largo otro pod vería el
            // candado vencido y sincronizaría el mismo proyecto al mismo tiempo.
            Instant momento = reloj.instant();
            if (Duration.between(ahora, momento).compareTo(PRESUPUESTO_CICLO) > 0) {
                log.info("Ciclo de sincronización de TFS sin tiempo: los proyectos que faltan van en el siguiente.");
                break;
            }
            if (!aplicador.tomarSincronizacion(id, momento, momento.minus(plazoCandado))) continue; // otro pod ya lo tomó
            try {
                sincronizar(id).ifPresent(r -> log.info("Sincronización automática del proyecto {}: {}", id, r));
                procesados.add(id);
            } catch (Exception e) {
                log.error("No se pudo sincronizar el proyecto {}: {}", id, e.getMessage(), e);
                try {
                    aplicador.registrarError(id, "Sincronización automática: no se pudo guardar lo leído de TFS.");
                } catch (Exception e2) {
                    log.error("Tampoco se pudo registrar el error del proyecto {}: {}", id, e2.getMessage());
                }
            }
        }
        return procesados;
    }

    private Optional<String> sincronizar(Long id) {
        Optional<ProyectoTfsProjection> p = proyectoRepository.consultar(id);
        if (p.isEmpty() || p.get().getRefConsultaUrl() == null || p.get().getRefConsultaUrl().isBlank()) return Optional.empty();
        try {
            ResultadoCargaDto r = sincronizador.sincronizar(p.get(), USUARIO);
            return Optional.of(r.getNumCargados() + " hallazgos leídos");
        } catch (ErrorTfs e) {
            return Optional.of("error: " + e.getMessage()); // ya quedó en des_error_sync
        }
    }

    /** tfs_sync_minutos, con las mismas reglas que muestra la pantalla (SincronizacionTfsServiceImpl). */
    int minutos() {
        return SincronizacionTfsServiceImpl.interpretarMinutos(proyectoRepository.minutosSincronizacion());
    }
}
