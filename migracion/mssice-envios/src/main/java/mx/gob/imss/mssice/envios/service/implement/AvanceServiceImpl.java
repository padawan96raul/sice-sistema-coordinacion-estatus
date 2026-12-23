package mx.gob.imss.mssice.envios.service.implement;

import static mx.gob.imss.mssice.envios.constants.ConstantsResponseService.MSG_ERROR_CONSULTA;
import static mx.gob.imss.mssice.envios.constants.ConstantsResponseService.MSG_ERROR_REGISTRO;
import static mx.gob.imss.mssice.envios.constants.ConstantsResponseService.MSG_EXITO_CONSULTA;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.envios.correo.Avance;
import mx.gob.imss.mssice.envios.correo.AvanceCalculado;
import mx.gob.imss.mssice.envios.dto.ArchivoDescarga;
import mx.gob.imss.mssice.envios.dto.AvanceDto;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;
import mx.gob.imss.mssice.envios.exception.IntentionalException;
import mx.gob.imss.mssice.envios.formato.ErrorFormato;
import mx.gob.imss.mssice.envios.formato.FormatoEjecucion;
import mx.gob.imss.mssice.envios.formato.GeneradorFormato;
import mx.gob.imss.mssice.envios.helpers.AvanceMapper;
import mx.gob.imss.mssice.envios.helpers.HelpersResponseService;
import mx.gob.imss.mssice.envios.projection.ProyectoCorreoProjection;
import mx.gob.imss.mssice.envios.projection.TareaCapturaProjection;
import mx.gob.imss.mssice.envios.repository.CorreoRepository;
import mx.gob.imss.mssice.envios.security.CodigoRol;
import mx.gob.imss.mssice.envios.service.AvanceService;
import mx.gob.imss.mssice.envios.util.TokenUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Avance del correo (proyecto_avance de la 4.13). Vive en este micro porque es quien arma el correo con él. Se guarda en
 * sicet_proyecto.ref_avance con las claves de la 4.13 y la nota en des_nota; los dos cuentan para la huella de «sin cambios».
 * Las actividades de la semana y los casos manuales se guardan con el mismo botón, en sicet_tarea y sicet_avance_caso_area.
 */
@Slf4j
@Service
public class AvanceServiceImpl implements AvanceService {

    static final String MSG_GUARDADO = "Avance guardado. Los porcentajes y totales se recalcularon.";
    /** Errores del formato que caben en el mensaje; la 4.13 mostraba los mismos 12. */
    static final int MAX_ERRORES_MENSAJE = 12;
    private static final Pattern NO_NOMBRE_ARCHIVO = Pattern.compile("[^\\p{L}\\p{N}_-]+");
    /** Las que la 4.13 proponía en un proyecto nuevo (TAREAS_EJEMPLO); los marcadores los llena el correo. */
    static final List<AvanceDto.Tarea> TAREAS_EJEMPLO = List.of(
            new AvanceDto.Tarea(null, "Asistencia a Dailys toda la semana", "concluido", "{dias_daily}\nHorario de {horario}", true, "manual", null),
            new AvanceDto.Tarea(null, "UX", "concluido", "Se entregó prototipo\n- Visor {proyecto}", false, "manual", null),
            new AvanceDto.Tarea(null, "Diseño de casos prueba", "en_proceso", "Se realiza diseño de casos prueba de acuerdo con el prototipo, no se "
                    + "entregó backlog ni documento de requerimientos", false, "manual", null));

    private final CorreoRepository correoRepository;
    private final HelpersResponseService helpers;
    private final AvanceMapper mapper;
    private final Clock reloj;
    private final ZoneId zona;

    public AvanceServiceImpl(CorreoRepository correoRepository, HelpersResponseService helpers, AvanceMapper mapper,
                             @Value("${app.zona-horaria}") String zonaHoraria) {
        this.correoRepository = correoRepository;
        this.helpers = helpers;
        this.mapper = mapper;
        this.reloj = Clock.systemUTC();
        this.zona = ZoneId.of(zonaHoraria);
    }

    @Override
    public ResponseServiceDto consultar(Long idProyecto) {
        try {
            boolean operativo = TokenUtil.obtenerRoles().contains(CodigoRol.OPERATIVO);
            String yo = TokenUtil.obtenerUsuarioDelToken();
            ProyectoCorreoProjection p = legible(idProyecto);
            return helpers.buildExito(MSG_EXITO_CONSULTA, dto(p, p.getRefAvance(), p.getDesNota(), p.getIndLimpiarConcluidas(),
                    operativo && p.getCveCuenta().equals(yo)));
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_CONSULTA);
        }
    }

    @Override
    @Transactional
    public ResponseServiceDto guardar(Long idProyecto, AvanceDto solicitud) {
        try {
            String usuario = TokenUtil.obtenerUsuarioDelToken();
            ProyectoCorreoProjection p = propioBloqueado(idProyecto, usuario);
            ValidadorAvance.Resultado r = ValidadorAvance.validar(solicitud);
            Set<String> estados = correoRepository.estadosTarea().stream().map(e -> e.getCve()).collect(Collectors.toSet());
            List<ValidadorActividades.Tarea> tareas = ValidadorActividades.tareas(solicitud.tareas(), estados);
            List<ValidadorActividades.Caso> casos = ValidadorActividades.casos(solicitud.casos());
            String json = r.avance().aJson();
            Instant ahora = reloj.instant();
            // Sin el campo en el cuerpo se queda lo guardado (como una lista nula de tareas o casos).
            boolean limpiar = solicitud.indLimpiarConcluidas() != null ? solicitud.indLimpiarConcluidas()
                    : Boolean.TRUE.equals(p.getIndLimpiarConcluidas());
            if (correoRepository.guardarAvance(idProyecto, json, r.nota().isEmpty() ? null : r.nota(), limpiar, usuario, ahora) != 1)
                throw noExiste(idProyecto);
            if (tareas != null) reemplazarTareas(idProyecto, tareas, usuario, ahora);
            if (casos != null) reemplazarCasos(idProyecto, casos, usuario, ahora);
            return helpers.buildExito(MSG_GUARDADO, dto(p, json, r.nota(), limpiar, true));
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_REGISTRO);
        }
    }

    @Override
    public ArchivoDescarga descargarFormato(Long idProyecto) {
        try {
            ProyectoCorreoProjection p = legible(idProyecto);
            Avance a = Avance.leer(p.getRefAvance());
            byte[] datos = GeneradorFormato.generar(p.getNomProyecto(), a.titulo(), a.ejecucion().filas(), LocalDateTime.now(reloj.withZone(zona)));
            return ArchivoDescarga.de(nombreFormato(p.getNomProyecto()), datos);
        } catch (IntentionalException ie) {
            return ArchivoDescarga.conError(helpers.buildIntentionalException(ie));
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return ArchivoDescarga.conError(helpers.buildError(MSG_ERROR_CONSULTA));
        }
    }

    /**
     * avance_cargar_excel de la 4.13: reemplaza las filas de la tabla de ejecución y los CP identificados, la muestra en el correo y, si
     * no había actividades, pone las de siempre. Lo demás del avance (título, modo del total, resumen, enlaces) y la nota no cambian.
     */
    @Override
    @Transactional
    public ResponseServiceDto cargarFormato(Long idProyecto, MultipartFile archivo) {
        try {
            String usuario = TokenUtil.obtenerUsuarioDelToken();
            ProyectoCorreoProjection p = propioBloqueado(idProyecto, usuario);
            if (archivo == null || archivo.isEmpty())
                throw new IntentionalException("Elige el archivo de Excel con el formato lleno.", HttpStatus.BAD_REQUEST, "ARCHIVO_REQUERIDO");
            FormatoEjecucion.Carga carga = leerFormato(archivo);
            Avance a = Avance.leer(p.getRefAvance());
            Avance.Resumen r = a.resumen();
            Avance nuevo = new Avance(a.titulo(),
                    new Avance.Ejecucion(true, a.ejecucion().modoTotal(), carga.identificados(), carga.filas()),
                    r.actividades().isEmpty() ? new Avance.Resumen(r.mostrar(), r.titulo(), Avance.ACTIVIDADES_DEFAULT) : r,
                    a.enlaces());
            String json = nuevo.aJson();
            if (correoRepository.guardarSoloAvance(idProyecto, json, usuario, reloj.instant()) != 1) throw noExiste(idProyecto);
            return helpers.buildExito(mensajeCarga(carga), dto(p, json, p.getDesNota(), p.getIndLimpiarConcluidas(), true));
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_REGISTRO);
        }
    }

    private static FormatoEjecucion.Carga leerFormato(MultipartFile archivo) throws java.io.IOException, IntentionalException {
        try {
            return FormatoEjecucion.leer(archivo.getOriginalFilename(), archivo.getBytes());
        } catch (ErrorFormato ef) {
            List<String> errores = ef.getErrores();
            String lista = String.join("\n• ", errores.subList(0, Math.min(MAX_ERRORES_MENSAJE, errores.size())));
            String extra = errores.size() > MAX_ERRORES_MENSAJE ? "\n… y " + (errores.size() - MAX_ERRORES_MENSAJE) + " más." : "";
            throw new IntentionalException("El archivo no cumple los criterios de aceptación. No se guardó nada. Corrige y vuelve a cargarlo:\n• "
                    + lista + extra, HttpStatus.BAD_REQUEST, "FORMATO_INVALIDO");
        }
    }

    /** El mensaje de la 4.13: qué se cargó, el total, lo ejecutado y, si hay CP identificados sin diseñar, el % de diseño. */
    static String mensajeCarga(FormatoEjecucion.Carga c) {
        int tot = c.filas().stream().mapToInt(Avance.Fila::total).sum();
        int eje = c.filas().stream().mapToInt(f -> f.exitosos() + f.fallidos()).sum();
        Integer ident = c.identificados();
        String dis = ident != null && ident > tot
                ? " Diseño: " + tot + " de " + ident + " CP identificados (" + AvanceCalculado.fmtPct(AvanceCalculado.redondear(tot * 100.0 / ident, 2)) + "%)."
                : "";
        return "Se cargaron " + c.origen() + ". Total: " + tot + " CP, " + eje + " ejecutados." + dis
                + " La tabla de ejecución y los porcentajes ya se actualizaron.";
    }

    /** Formato_ejecucion_CP_<proyecto>.xlsx, con «_» en lugar de lo que no es letra, número o guion (como la 4.13). */
    static String nombreFormato(String proyecto) {
        String base = NO_NOMBRE_ARCHIVO.matcher("Formato_ejecucion_CP_" + proyecto).replaceAll("_").replaceAll("^_+|_+$", "");
        return base + ".xlsx";
    }

    /**
     * El proyecto del operativo, leído después de bloquear su fila: lo que se compara y se reemplaza es lo último que se guardó.
     * Un proyecto ajeno o inexistente responde 404 igual que antes.
     */
    private ProyectoCorreoProjection propioBloqueado(Long idProyecto, String usuario) throws IntentionalException {
        if (correoRepository.bloquearProyecto(idProyecto).isEmpty()) throw noExiste(idProyecto);
        return correoRepository.proyecto(idProyecto).filter(x -> x.getCveCuenta().equals(usuario)).orElseThrow(() -> noExiste(idProyecto));
    }

    private ProyectoCorreoProjection legible(Long idProyecto) throws IntentionalException {
        boolean jefe = TokenUtil.obtenerRoles().contains(CodigoRol.JEFE);
        String yo = TokenUtil.obtenerUsuarioDelToken();
        return correoRepository.proyecto(idProyecto).filter(x -> jefe || x.getCveCuenta().equals(yo)).orElseThrow(() -> noExiste(idProyecto));
    }

    /**
     * Reemplaza las actividades manuales solo si cambiaron: guardar lo mismo no da de baja y vuelve a insertar los renglones, así la
     * auditoría dice quién cambió algo de verdad.
     */
    private void reemplazarTareas(Long idProyecto, List<ValidadorActividades.Tarea> nuevas, String usuario, Instant ahora) {
        List<ValidadorActividades.Tarea> actuales = correoRepository.tareasCaptura(idProyecto).stream().filter(t -> !esTfs(t.getCveOrigen()))
                .map(t -> new ValidadorActividades.Tarea(nz(t.getDesTarea()), t.getCveEstado(), nz(t.getDesObservacion()),
                        Boolean.TRUE.equals(t.getIndRecurrente()))).toList();
        if (actuales.equals(nuevas)) return;
        correoRepository.darDeBajaTareasManuales(idProyecto, ahora, usuario);
        for (int i = 0; i < nuevas.size(); i++) {
            ValidadorActividades.Tarea t = nuevas.get(i);
            if (correoRepository.insertarTarea(idProyecto, i, vacioANulo(t.descripcion()), t.cveEstado(), vacioANulo(t.observacion()),
                    t.recurrente(), usuario, ahora) != 1)
                throw new IllegalStateException("Falta el estado " + t.cveEstado() + " o el origen manual en los catálogos");
        }
    }

    private void reemplazarCasos(Long idProyecto, List<ValidadorActividades.Caso> nuevos, String usuario, Instant ahora) {
        List<ValidadorActividades.Caso> actuales = correoRepository.casosCaptura(idProyecto).stream().filter(c -> !esTfs(c.getCveOrigen()))
                .map(c -> new ValidadorActividades.Caso(nz(c.getNomArea()), n(c.getNumIdentificados()), n(c.getNumDisenados()))).toList();
        if (actuales.equals(nuevos)) return;
        correoRepository.darDeBajaCasosManuales(idProyecto, ahora, usuario);
        for (int i = 0; i < nuevos.size(); i++) {
            ValidadorActividades.Caso c = nuevos.get(i);
            if (correoRepository.insertarCaso(idProyecto, i, c.area(), c.identificados(), c.disenados(), usuario, ahora) != 1)
                throw new IllegalStateException("Falta el origen manual en sicec_origen_registro");
        }
    }

    private AvanceDto dto(ProyectoCorreoProjection p, String refAvance, String nota, Boolean limpiar, boolean editable) {
        Avance guardado = Avance.leer(refAvance);
        AvanceDto a = mapper.toAvanceDto(guardado.paraCaptura(), AvanceCalculado.de(guardado), nota, guardado.capturado(), editable);
        List<TareaCapturaProjection> filasTareas = correoRepository.tareasCaptura(p.getIdProyecto());
        List<AvanceDto.Tarea> tareas = filasTareas.stream().map(mapper::toTareaDto).toList();
        // Como el formulario de un proyecto nuevo de la 4.13: sin actividades ni avance capturado, propone las de ejemplo.
        if (editable && filasTareas.isEmpty() && !guardado.capturado()) tareas = TAREAS_EJEMPLO;
        List<AvanceDto.Caso> casos = correoRepository.casosCaptura(p.getIdProyecto()).stream().map(mapper::toCasoDto).toList();
        List<AvanceDto.EstadoTarea> estados = correoRepository.estadosTarea().stream()
                .map(e -> new AvanceDto.EstadoTarea(e.getCve(), e.getDes())).toList();
        // Las sugerencias y las frases sirven para capturar: solo las recibe quien edita.
        FrasesSugeridas.Vigentes frases = editable ? FrasesSugeridas.vigentes(correoRepository) : null;
        return new AvanceDto(a.desTitulo(), a.ejecucion(), a.resumen(), a.enlaces(), a.desNota(), a.indCapturado(), a.indEditable(),
                a.calculo(), tareas, casos, Boolean.TRUE.equals(limpiar), estados, editable ? sugerencias(p.getCveCuenta(), frases) : null,
                editable ? new AvanceDto.Frases(frases.de(FrasesSugeridas.OBSERVACION), frases.de(FrasesSugeridas.NOTA)) : null);
    }

    /** sugerencias_tareas de la 4.13: las frases de tipo tarea y lo que la persona ya escribió, sin repetir. */
    private List<String> sugerencias(String cveCuenta, FrasesSugeridas.Vigentes frases) {
        Set<String> todas = new LinkedHashSet<>(frases.de(FrasesSugeridas.TAREA));
        todas.addAll(correoRepository.tareasCapturadas(cveCuenta));
        return new ArrayList<>(todas);
    }

    private static boolean esTfs(String origen) {
        return "tfs".equals(origen);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static String vacioANulo(String s) {
        return s.isEmpty() ? null : s;
    }

    private static int n(Integer v) {
        return v == null ? 0 : v;
    }

    private static IntentionalException noExiste(Long idProyecto) {
        return new IntentionalException("No existe el proyecto " + idProyecto + ".", HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
    }
}
