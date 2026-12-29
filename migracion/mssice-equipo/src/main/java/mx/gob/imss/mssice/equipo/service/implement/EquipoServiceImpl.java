package mx.gob.imss.mssice.equipo.service.implement;

import static mx.gob.imss.mssice.equipo.constants.ConstantsResponseService.MSG_ERROR_CONSULTA;
import static mx.gob.imss.mssice.equipo.constants.ConstantsResponseService.MSG_EXITO_CONSULTA;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.equipo.calculo.HuellaEstatus;
import mx.gob.imss.mssice.equipo.calculo.Porcentaje;
import mx.gob.imss.mssice.equipo.calculo.ProximoEnvio;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.AlertaConexionDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.AlertaNoSalioDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.AlertaDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.AlertasDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.FiltrosIncidenciaDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.IncidenciaDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.KpiEquipoDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.OperativoEquipoDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.ProyectoEquipoDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.ResumenEquipoDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.SemanaDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.SprintDto;
import mx.gob.imss.mssice.equipo.dto.PageResponseDto;
import mx.gob.imss.mssice.equipo.dto.ResponseServiceDto;
import mx.gob.imss.mssice.equipo.exception.IntentionalException;
import mx.gob.imss.mssice.equipo.helpers.HelpersResponseService;
import mx.gob.imss.mssice.equipo.projection.FiltroProjection;
import mx.gob.imss.mssice.equipo.projection.IncidenciaProjection;
import mx.gob.imss.mssice.equipo.projection.OperativoProjection;
import mx.gob.imss.mssice.equipo.projection.ProyectoEquipoProjection;
import mx.gob.imss.mssice.equipo.projection.SemanaProjection;
import mx.gob.imss.mssice.equipo.projection.CasoHuellaProjection;
import mx.gob.imss.mssice.equipo.projection.TareaHuellaProjection;
import mx.gob.imss.mssice.equipo.repository.EquipoRepository;
import mx.gob.imss.mssice.equipo.security.CodigoRol;
import mx.gob.imss.mssice.equipo.util.TokenUtil;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class EquipoServiceImpl implements mx.gob.imss.mssice.equipo.service.EquipoService {

    static final int TAMANO_MAXIMO = 200;
    /** AVISO_HORAS de la 4.13: el aviso aparece cuando faltan estas horas o menos para el envío. Parámetro aviso_horas. */
    static final int AVISO_HORAS_DEFAULT = 48;
    /** tfs_estados_cerrados de la 4.13 (sice/ajustes.py), el mismo respaldo que usa mssice-envios. */
    static final String ESTADOS_CERRADOS_DEFAULT = "Closed, Done, Resolved, Removed, Cerrado, Resuelto, Terminado, Eliminado, "
            + "Atendido, Corregido, Solucionado, Validado, Concluido, Rechazado";
    static final String ALERTA_SIN_CAMBIOS = "enviado_sin_cambios";
    static final String ALERTA_POR_ENVIAR = "por_enviar_sin_cambios";
    /** La contraseña del Instituto cambia cada mes: los mismos 30 días que pide mssice-cuentas. */
    static final int DIAS_VIGENCIA_CONEXION = 30;
    /** Un intento fallido deja de avisar después de esto: para entonces ya hubo otra semana. */
    static final int DIAS_AVISO_ERROR = 7;
    /** Margen después de la hora del envío programado antes de darlo por perdido (el programador revisa cada minuto). */
    static final int MINUTOS_GRACIA_ENVIO = 15;

    /** Envíos que no salieron. La regla está en {@link EquipoRepository#enviosNoSalieron}; aquí solo se arman hoy, el día y la hora. */
    private List<AlertaNoSalioDto> noSalieron(String usuario, LocalDateTime ahora) {
        java.time.LocalDate hoy = ahora.toLocalDate();
        LocalDateTime limite = ahora.minusMinutes(MINUTOS_GRACIA_ENVIO);
        // Antes de las 00:15 ningún envío de hoy lleva 15 minutos de atraso; la comparación HH:MM como texto no cruza la medianoche.
        String horaLimite = limite.toLocalDate().equals(hoy) ? String.format("%02d:%02d", limite.getHour(), limite.getMinute()) : null;
        String dia = String.valueOf(hoy.getDayOfWeek().getValue() - 1);
        return repositorio.enviosNoSalieron(usuario, reloj.instant().minus(Duration.ofDays(DIAS_AVISO_ERROR)), hoy, dia, horaLimite,
                        hoy.atStartOfDay(reloj.getZone()).toInstant())
                .stream().map(n -> new AlertaNoSalioDto(n.getIdProyecto(), n.getNomProyecto(), n.getCveCuenta(), n.getNomCuenta(),
                        n.getCveMotivo(), n.getStpIntento(), n.getRefHoraEnvio(), n.getDesDetalle())).toList();
    }

    private final EquipoRepository repositorio;
    private final HelpersResponseService helpers;
    private final Clock reloj;

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto resumen() {
        try {
            return helpers.buildExito(MSG_EXITO_CONSULTA, calcularResumen(usuarioVisible()));
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_CONSULTA);
        }
    }

    /**
     * El tablero sin sobre ni token: lo usa también el resumen por correo al jefe, que corre sin petición (programador).
     * @param usuario nulo = todo el equipo; con valor, solo los proyectos de esa cuenta
     */
    @Transactional(readOnly = true)
    public ResumenEquipoDto calcularResumen(String usuario) {
        int avisoHoras = avisoHoras();
        List<ProyectoEquipoProjection> filas = repositorio.proyectos(usuario, estadosCerrados());
        Map<Long, List<HuellaEstatus.Tarea>> tareas = repositorio.tareasManuales(usuario).stream().collect(Collectors.groupingBy(
                TareaHuellaProjection::getIdProyecto, LinkedHashMap::new,
                Collectors.mapping(t -> new HuellaEstatus.Tarea(t.getDesTarea(), t.getDesEstado(), t.getDesObservacion()), Collectors.toList())));
        Map<Long, List<HuellaEstatus.Caso>> casos = repositorio.casosManuales(usuario).stream().collect(Collectors.groupingBy(
                CasoHuellaProjection::getIdProyecto, LinkedHashMap::new,
                Collectors.mapping(c -> new HuellaEstatus.Caso(c.getNomArea(), c.getNumIdentificados(), c.getNumDisenados()), Collectors.toList())));

        LocalDateTime ahora = LocalDateTime.now(reloj);
        List<ProyectoEquipoDto> proyectos = new ArrayList<>();
        List<AlertaDto> sinCambios = new ArrayList<>();
        List<AlertaDto> porEnviar = new ArrayList<>();
        for (ProyectoEquipoProjection p : filas) {
            boolean activo = !Boolean.TRUE.equals(p.getIndPausado());
            String huella = HuellaEstatus.calcular(p.getRefAvance(), p.getDesNota(), tareas.getOrDefault(p.getIdProyecto(), List.of()),
                    casos.getOrDefault(p.getIdProyecto(), List.of()));
            boolean sinActualizar = p.getCveHuellaEnvio() != null && p.getCveHuellaEnvio().equals(huella);
            LocalDateTime proximo = activo ? ProximoEnvio.calcular(p.getDiasSemanal(), p.getRefHoraEnvio(), p.getFecUltimoEnvio(), ahora) : null;
            OffsetDateTime proximoZ = proximo == null ? null : proximo.atZone(reloj.getZone()).toOffsetDateTime();
            boolean ultimoSinCambios = Boolean.TRUE.equals(p.getIndUltimoSinCambios());

            String alerta = null;
            if (activo && ultimoSinCambios && p.getStpUltimoEnvio() != null) {
                alerta = ALERTA_SIN_CAMBIOS;
                sinCambios.add(new AlertaDto(p.getIdProyecto(), p.getNomProyecto(), p.getCveCuenta(), p.getNomCuenta(),
                        p.getStpUltimoEnvio(), p.getDesUltimoAsunto(), null, p.getFecUltimoEnvio()));
            }
            // Como en la 4.13, «por enviar» gana la marca del proyecto: es lo que todavía se puede corregir.
            if (activo && sinActualizar && proximo != null && Duration.between(ahora, proximo).toMinutes() <= avisoHoras * 60L) {
                alerta = ALERTA_POR_ENVIAR;
                porEnviar.add(new AlertaDto(p.getIdProyecto(), p.getNomProyecto(), p.getCveCuenta(), p.getNomCuenta(),
                        null, null, proximoZ, p.getFecUltimoEnvio()));
            }
            proyectos.add(new ProyectoEquipoDto(p.getIdProyecto(), p.getNomProyecto(), p.getCveCuenta(), p.getNomCuenta(), activo,
                    p.getNomSprint(), p.getCveFuenteAvance(), nz(p.getNumAvanceHechas()), nz(p.getNumAvanceTotal()),
                    Porcentaje.de(nz(p.getNumAvanceHechas()), nz(p.getNumAvanceTotal())), nz(p.getNumHallazgos()),
                    nz(p.getNumHallazgosAbiertos()), p.getStpUltimoEnvio(), ultimoSinCambios, proximoZ, sinActualizar, alerta));
        }
        sinCambios.sort(Comparator.comparing(AlertaDto::stpEnvio).reversed());
        porEnviar.sort(Comparator.comparing(AlertaDto::stpProximoEnvio));

        List<OperativoEquipoDto> operativos = operativos(repositorio.operativos(usuario), proyectos, filas);
        List<AlertaConexionDto> conexion = repositorio.conexionesPendientes(usuario, reloj.instant().minus(Duration.ofDays(DIAS_VIGENCIA_CONEXION)))
                .stream().map(c -> new AlertaConexionDto(c.getCveCuenta(), c.getNomCuenta(), c.getCveEstado(), c.getStpDesde(),
                        nz(c.getNumProyectosActivos()))).toList();
        List<AlertaNoSalioDto> noSalieron = noSalieron(usuario, ahora);
        ResumenEquipoDto resumen = new ResumenEquipoDto(kpi(operativos, proyectos, filas,
                sinCambios.size() + porEnviar.size() + conexion.size() + noSalieron.size()),
                operativos, proyectos, sprints(proyectos), new AlertasDto(sinCambios, porEnviar, conexion, noSalieron), avisoHoras);
        return resumen;
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto incidencias(String cveCuenta, Long idProyecto, String severidad, String estado, String asignado, int pagina, int tamano) {
        try {
            PageRequest solicitud = PageRequest.of(Math.max(pagina, 0), Math.clamp(tamano, 1, TAMANO_MAXIMO));
            return helpers.buildExito(MSG_EXITO_CONSULTA, PageResponseDto.de(repositorio.incidencias(usuarioVisible(), estadosCerrados(),
                    vacioANulo(cveCuenta), idProyecto, vacioANulo(severidad), vacioANulo(estado), vacioANulo(asignado), solicitud),
                    EquipoServiceImpl::aIncidencia));
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_CONSULTA);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto filtrosIncidencias() {
        try {
            List<FiltroProjection> filas = repositorio.filtros(usuarioVisible(), estadosCerrados());
            return helpers.buildExito(MSG_EXITO_CONSULTA, new FiltrosIncidenciaDto(valores(filas, "severidad"), valores(filas, "estado"),
                    valores(filas, "asignado")));
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_CONSULTA);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto semanas(Long idProyecto) {
        try {
            if (!repositorio.proyectoVisible(idProyecto, usuarioVisible()))
                throw IntentionalException.notFound("No existe el proyecto " + idProyecto + ".");
            List<SemanaDto> semanas = repositorio.semanas(idProyecto).stream().map(EquipoServiceImpl::aSemana).toList();
            return helpers.buildExito(MSG_EXITO_CONSULTA, semanas);
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_CONSULTA);
        }
    }

    // ------------------------------------------------------------------ apoyo

    /** Nulo para el jefe (todo el equipo); el usuario de red para el operativo (solo lo suyo). */
    private static String usuarioVisible() {
        return TokenUtil.obtenerRoles().contains(CodigoRol.JEFE) ? null : TokenUtil.obtenerUsuarioDelToken();
    }

    /** Minúsculas, sin espacios y separados por coma: así los compara el SQL. */
    String estadosCerrados() {
        String valor = repositorio.parametro("tfs_estados_cerrados").filter(v -> !v.isBlank()).orElse(ESTADOS_CERRADOS_DEFAULT);
        return Arrays.stream(valor.split(",")).map(s -> s.strip().toLowerCase(Locale.ROOT)).filter(s -> !s.isEmpty())
                .distinct().collect(Collectors.joining(","));
    }

    int avisoHoras() {
        return repositorio.parametro("aviso_horas").map(String::strip).filter(v -> v.matches("\\d{1,3}")).map(Integer::valueOf)
                .orElse(AVISO_HORAS_DEFAULT);
    }

    private static List<OperativoEquipoDto> operativos(List<OperativoProjection> cuentas, List<ProyectoEquipoDto> proyectos,
                                                       List<ProyectoEquipoProjection> filas) {
        Map<String, Integer> errores = filas.stream().collect(Collectors.groupingBy(ProyectoEquipoProjection::getCveCuenta,
                Collectors.summingInt(p -> nz(p.getNumErroresRecientes()))));
        Map<String, String> nombres = new LinkedHashMap<>();
        Map<String, String> correos = new LinkedHashMap<>();
        cuentas.forEach(c -> { nombres.put(c.getCveCuenta(), c.getNomCuenta()); correos.put(c.getCveCuenta(), c.getRefCorreo()); });
        // Un proyecto cuyo dueño ya no es operativo (cambió de rol) sigue contando con su nombre.
        proyectos.forEach(p -> nombres.putIfAbsent(p.cveCuenta(), p.nomCuenta()));

        List<OperativoEquipoDto> salida = new ArrayList<>();
        nombres.forEach((cve, nombre) -> {
            List<ProyectoEquipoDto> suyos = proyectos.stream().filter(p -> cve.equals(p.cveCuenta())).toList();
            List<ProyectoEquipoDto> activos = suyos.stream().filter(ProyectoEquipoDto::indActivo).toList();
            Integer avance = activos.isEmpty() ? null
                    : Porcentaje.redondear(activos.stream().mapToInt(ProyectoEquipoDto::porAvance).average().orElse(0));
            salida.add(new OperativoEquipoDto(cve, nombre, correos.get(cve), suyos.size(), activos.size(), avance,
                    suyos.stream().mapToInt(ProyectoEquipoDto::numHallazgosAbiertos).sum(),
                    suyos.stream().map(ProyectoEquipoDto::stpUltimoEnvio).filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null),
                    errores.getOrDefault(cve, 0)));
        });
        salida.sort(Comparator.comparing(o -> o.nomCuenta().toLowerCase(Locale.ROOT)));
        return salida;
    }

    private static KpiEquipoDto kpi(List<OperativoEquipoDto> operativos, List<ProyectoEquipoDto> proyectos,
                                    List<ProyectoEquipoProjection> filas, int alertas) {
        int activos = (int) proyectos.stream().filter(ProyectoEquipoDto::indActivo).count();
        // Promedio de los operativos ponderado por sus proyectos activos (_resumen_equipo de la 4.13).
        int avance = activos == 0 ? 0 : Porcentaje.redondear(operativos.stream().filter(o -> o.porAvance() != null)
                .mapToDouble(o -> o.porAvance() * (double) o.numActivos()).sum() / activos);
        int abiertos = proyectos.stream().mapToInt(ProyectoEquipoDto::numHallazgosAbiertos).sum();
        int cerrados = proyectos.stream().mapToInt(p -> p.numHallazgos() - p.numHallazgosAbiertos()).sum();
        return new KpiEquipoDto(operativos.size(), activos, avance, abiertos, cerrados, Porcentaje.de(cerrados, abiertos + cerrados),
                filas.stream().mapToInt(p -> nz(p.getNumEnviosSemana())).sum(), operativos.stream().mapToInt(OperativoEquipoDto::numErrores).sum(),
                alertas);
    }

    private static List<SprintDto> sprints(List<ProyectoEquipoDto> proyectos) {
        Map<String, List<ProyectoEquipoDto>> porSprint = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        proyectos.stream().filter(ProyectoEquipoDto::indActivo).forEach(p -> porSprint.computeIfAbsent(p.nomSprint(), k -> new ArrayList<>()).add(p));
        return porSprint.entrySet().stream().map(e -> new SprintDto(e.getKey(), e.getValue().size(),
                Porcentaje.redondear(e.getValue().stream().mapToInt(ProyectoEquipoDto::porAvance).average().orElse(0)),
                e.getValue().stream().mapToInt(ProyectoEquipoDto::numHallazgosAbiertos).sum(),
                e.getValue().stream().mapToInt(p -> p.numHallazgos() - p.numHallazgosAbiertos()).sum())).toList();
    }

    private static List<String> valores(List<FiltroProjection> filas, String campo) {
        return filas.stream().filter(f -> campo.equals(f.getCveCampo())).map(FiltroProjection::getValor).toList();
    }

    private static IncidenciaDto aIncidencia(IncidenciaProjection i) {
        return new IncidenciaDto(i.getNumItem(), i.getDesTitulo(), i.getNomEstado(), i.getNomAsignado(), i.getNomSeveridad(), i.getNomArea(),
                i.getStpCreado(), i.getRefUrl(), i.getIdProyecto(), i.getNomProyecto(), i.getCveCuenta(), i.getNomCuenta());
    }

    private static SemanaDto aSemana(SemanaProjection s) {
        return new SemanaDto(s.getFecSemana(), s.getPorAvanceCp(), s.getNumCpIdentificados(), s.getNumCpDisenados(),
                s.getNumHallazgosAbiertos(), s.getNumHallazgosTotal());
    }

    private static String vacioANulo(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static int nz(Integer n) {
        return n == null ? 0 : n;
    }
}
