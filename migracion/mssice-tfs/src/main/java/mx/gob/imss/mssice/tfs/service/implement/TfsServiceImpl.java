package mx.gob.imss.mssice.tfs.service.implement;

import static mx.gob.imss.mssice.tfs.constants.ConstantsResponseService.MSG_ERROR_ACTUALIZACION;
import static mx.gob.imss.mssice.tfs.constants.ConstantsResponseService.MSG_ERROR_CONSULTA;
import static mx.gob.imss.mssice.tfs.constants.ConstantsResponseService.MSG_ERROR_REGISTRO;
import static mx.gob.imss.mssice.tfs.constants.ConstantsResponseService.MSG_EXITO_ACTUALIZACION;
import static mx.gob.imss.mssice.tfs.constants.ConstantsResponseService.MSG_EXITO_CONSULTA;

import java.net.URI;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.tfs.config.TfsPropiedades;
import mx.gob.imss.mssice.tfs.dto.ConfiguracionTfsDto;
import mx.gob.imss.mssice.tfs.dto.PageResponseDto;
import mx.gob.imss.mssice.tfs.dto.ResponseServiceDto;
import mx.gob.imss.mssice.tfs.dto.ResultadoCargaDto;
import mx.gob.imss.mssice.tfs.dto.ResumenTfsDto;
import mx.gob.imss.mssice.tfs.exception.IntentionalException;
import mx.gob.imss.mssice.tfs.helpers.HelpersResponseService;
import mx.gob.imss.mssice.tfs.helpers.TfsMapper;
import mx.gob.imss.mssice.tfs.importacion.ElementoTfs;
import mx.gob.imss.mssice.tfs.importacion.ErrorImportacion;
import mx.gob.imss.mssice.tfs.importacion.LectorImportacion;
import mx.gob.imss.mssice.tfs.importacion.ResultadoImportacion;
import mx.gob.imss.mssice.tfs.projection.ProyectoTfsProjection;
import mx.gob.imss.mssice.tfs.repository.ItemTfsRepository;
import mx.gob.imss.mssice.tfs.repository.ProyectoTfsRepository;
import mx.gob.imss.mssice.tfs.security.CodigoRol;
import mx.gob.imss.mssice.tfs.service.TfsService;
import mx.gob.imss.mssice.tfs.tfs.ClienteTfs;
import mx.gob.imss.mssice.tfs.tfs.ErrorTfs;
import mx.gob.imss.mssice.tfs.tfs.UrlTfs;
import mx.gob.imss.mssice.tfs.util.TokenUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
public class TfsServiceImpl implements TfsService {

    private static final int TAMANO_MAXIMO = 200;
    /** Claves de sicec_tipo_item_tfs y su nombre en plural para los mensajes (NOMBRES_TIPO de la 4.13). */
    static final Map<String, String> TIPOS = Map.of("hu", "historias de usuario", "hallazgo", "hallazgos",
            "tarea", "tareas", "caso", "casos de prueba");

    private final ProyectoTfsRepository proyectoRepository;
    private final ItemTfsRepository itemRepository;
    private final AplicadorItems aplicador;
    private final ClienteTfs clienteTfs;
    private final TfsPropiedades propiedades;
    private final TfsMapper mapper;
    private final HelpersResponseService helpers;
    private final LectorImportacion lector;
    private final SincronizadorTfs sincronizador;

    public TfsServiceImpl(ProyectoTfsRepository proyectoRepository, ItemTfsRepository itemRepository, AplicadorItems aplicador,
                          ClienteTfs clienteTfs, TfsPropiedades propiedades, TfsMapper mapper, HelpersResponseService helpers,
                          SincronizadorTfs sincronizador, @Value("${app.zona-horaria}") String zona) {
        this.proyectoRepository = proyectoRepository;
        this.itemRepository = itemRepository;
        this.aplicador = aplicador;
        this.clienteTfs = clienteTfs;
        this.propiedades = propiedades;
        this.mapper = mapper;
        this.helpers = helpers;
        this.lector = new LectorImportacion(ZoneId.of(zona));
        this.sincronizador = sincronizador;
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto consultarResumen(Long idProyecto) {
        try {
            return helpers.buildExito(MSG_EXITO_CONSULTA, resumen(visible(idProyecto)));
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_CONSULTA);
        }
    }

    @Override
    @Transactional
    public ResponseServiceDto actualizarConfiguracion(Long idProyecto, ConfiguracionTfsDto conf) {
        try {
            String usuario = TokenUtil.obtenerUsuarioDelToken();
            propio(idProyecto, usuario);
            String consulta = vacioANulo(conf == null ? null : conf.getRefConsultaUrl());
            String enlace = vacioANulo(conf == null ? null : conf.getRefEnlaceTfs());
            if (consulta != null) {
                if (consulta.length() > 1000) throw new IntentionalException("La URL de la consulta es demasiado larga.", HttpStatus.BAD_REQUEST);
                try {
                    clienteTfs.validar(consulta);
                } catch (ErrorTfs e) {
                    throw new IntentionalException(e.getMessage(), e.getStatus(), e.getErrorCode());
                }
            }
            if (enlace != null && !esUrlWeb(enlace)) {
                throw new IntentionalException("El enlace del proyecto en TFS debe ser una URL que empiece con http:// o https://",
                        HttpStatus.BAD_REQUEST, "URL_TFS_INVALIDA");
            }
            proyectoRepository.guardarConfiguracion(idProyecto, consulta, enlace, java.time.Instant.now(), usuario);
            return helpers.buildExito(MSG_EXITO_ACTUALIZACION, resumen(proyectoRepository.consultar(idProyecto).orElseThrow()));
        } catch (IntentionalException ie) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpers.buildError(MSG_ERROR_ACTUALIZACION);
        }
    }

    /** Sin transacción: la llamada a TFS puede tardar; lo que se guarda va en AplicadorItems (SincronizadorTfs). */
    @Override
    public ResponseServiceDto sincronizar(Long idProyecto) {
        try {
            String usuario = TokenUtil.obtenerUsuarioDelToken();
            ProyectoTfsProjection p = propio(idProyecto, usuario);
            if (vacioANulo(p.getRefConsultaUrl()) == null) {
                throw new IntentionalException("El proyecto no tiene URL de consulta de TFS. Agrégala en la configuración de TFS.",
                        HttpStatus.CONFLICT, "SIN_CONSULTA_TFS");
            }
            if (!propiedades.habilitado()) {
                throw new IntentionalException("La conexión con TFS no está disponible en este ambiente. "
                        + "Exporta la consulta desde TFS y cárgala como archivo.", HttpStatus.SERVICE_UNAVAILABLE, "TFS_NO_HABILITADO");
            }
            ResultadoCargaDto r;
            try {
                r = sincronizador.sincronizar(p, usuario);
            } catch (ErrorTfs e) {
                return helpers.buildError(e.getStatus(), e.getMessage(), e.getErrorCode());
            }
            return helpers.buildExito("TFS: " + r.getNumCargados() + " hallazgos leídos de la consulta." + avisoOmitidos(r), r);
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_REGISTRO);
        }
    }

    @Override
    public ResponseServiceDto importar(Long idProyecto, String tipo, MultipartFile archivo, String texto) {
        try {
            String usuario = TokenUtil.obtenerUsuarioDelToken();
            if (tipo == null || !TIPOS.containsKey(tipo)) {
                throw new IntentionalException("El tipo debe ser hu, hallazgo, tarea o caso.", HttpStatus.BAD_REQUEST);
            }
            ProyectoTfsProjection p = propio(idProyecto, usuario);
            String[] base = baseEnlaces(p.getRefConsultaUrl());
            boolean hayArchivo = archivo != null && !archivo.isEmpty();
            String origen = hayArchivo ? nombreArchivo(archivo.getOriginalFilename()) : "texto pegado";
            ResultadoImportacion leido;
            try {
                if (hayArchivo) leido = lector.importarArchivo(archivo.getOriginalFilename(), archivo.getBytes(), base[0], base[1]);
                else if (texto != null && !texto.isBlank()) leido = lector.importarTexto(texto, base[0], base[1]);
                else throw new IntentionalException("Pega la tabla copiada de TFS o elige el archivo exportado.", HttpStatus.BAD_REQUEST);
            } catch (ErrorImportacion e) {
                throw new IntentionalException(e.getMessage(), HttpStatus.BAD_REQUEST, "IMPORTACION_INVALIDA");
            } catch (RuntimeException e) {
                log.warn("No se pudo leer la importación ({})", e.getClass().getSimpleName());
                throw new IntentionalException("No se pudo leer " + (hayArchivo ? origen : "el texto pegado")
                        + ". Revisa que sea CSV, TSV o XLSX con la fila de encabezados.", HttpStatus.BAD_REQUEST, "IMPORTACION_INVALIDA");
            }
            ResultadoCargaDto r = aplicador.aplicar(p, tipo, leido.elementos(), usuario);
            r.setNomOrigen(origen);
            r.setNomHoja(leido.hoja());
            r.setNumFilaEncabezado(leido.filaEncabezado());
            r.setColumnas(leido.columnas());
            return helpers.buildExito("Se cargaron " + r.getNumCargados() + " " + TIPOS.get(tipo) + " desde " + origen + "."
                    + avisoOmitidos(r), r);
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_REGISTRO);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto consultarElementos(Long idProyecto, String tipo, int pagina, int tamano) {
        try {
            visible(idProyecto);
            String filtro = tipo == null || tipo.isBlank() ? null : tipo.trim();
            if (filtro != null && !TIPOS.containsKey(filtro)) {
                throw new IntentionalException("El tipo debe ser hu, hallazgo, tarea o caso.", HttpStatus.BAD_REQUEST);
            }
            PageRequest solicitud = PageRequest.of(Math.max(pagina, 0), Math.clamp(tamano, 1, TAMANO_MAXIMO));
            return helpers.buildExito(MSG_EXITO_CONSULTA,
                    PageResponseDto.de(itemRepository.buscar(idProyecto, filtro, solicitud), mapper::toItemDto));
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_CONSULTA);
        }
    }

    // ------------------------------------------------------------------ apoyo

    private ResumenTfsDto resumen(ProyectoTfsProjection p) {
        return ResumenTfsDto.builder()
                .idProyecto(p.getIdProyecto()).nomProyecto(p.getNomProyecto())
                .refConsultaUrl(p.getRefConsultaUrl()).refEnlaceTfs(p.getRefEnlaceTfs())
                .stpUltimaSync(p.getStpUltimaSync()).desErrorSync(p.getDesErrorSync())
                .indTfsHabilitado(propiedades.habilitado())
                .conteos(itemRepository.contarPorTipo(p.getIdProyecto()).stream().map(mapper::toConteoDto).toList())
                .build();
    }

    /** Lectura: el jefe ve todos; el operativo solo los suyos. Uno ajeno responde 404, como en mssice-proyectos. */
    private ProyectoTfsProjection visible(Long idProyecto) throws IntentionalException {
        boolean jefe = TokenUtil.obtenerRoles().contains(CodigoRol.JEFE);
        String yo = TokenUtil.obtenerUsuarioDelToken();
        return proyectoRepository.consultar(idProyecto)
                .filter(p -> jefe || p.getCveCuenta().equals(yo))
                .orElseThrow(() -> noExiste(idProyecto));
    }

    /** Escritura: solo el operativo dueño (el rol ya lo exige el controller). */
    private ProyectoTfsProjection propio(Long idProyecto, String usuario) throws IntentionalException {
        return proyectoRepository.consultar(idProyecto)
                .filter(p -> p.getCveCuenta().equals(usuario))
                .orElseThrow(() -> noExiste(idProyecto));
    }

    private static IntentionalException noExiste(Long idProyecto) {
        return new IntentionalException("No existe el proyecto " + idProyecto + ".", HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
    }

    /** Colección y proyecto de la consulta, para armar el enlace de cada elemento importado de archivo. */
    private static String[] baseEnlaces(String consulta) {
        if (consulta == null || consulta.isBlank()) return new String[]{"", ""};
        try {
            UrlTfs u = UrlTfs.de(consulta);
            return new String[]{u.coleccion(), u.proyecto()};
        } catch (ErrorTfs e) {
            return new String[]{"", ""};
        }
    }

    private static String avisoOmitidos(ResultadoCargaDto r) {
        int n = r.getNumOmitidos() == null ? 0 : r.getNumOmitidos();
        return n == 0 ? "" : " Se omitieron " + n + " renglón(es) sin ID numérico de TFS o repetidos.";
    }

    /** Solo el nombre, sin carpeta: algunos navegadores mandan la ruta completa del equipo de la persona. */
    private static String nombreArchivo(String original) {
        if (original == null || original.isBlank()) return "archivo";
        String n = original.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1);
        return n.length() > 150 ? n.substring(0, 150) : n;
    }

    private static boolean esUrlWeb(String url) {
        if (url.length() > 1000) return false;
        try {
            URI u = new URI(url);
            return u.getHost() != null && u.getUserInfo() == null
                    && ("http".equalsIgnoreCase(u.getScheme()) || "https".equalsIgnoreCase(u.getScheme()));
        } catch (Exception e) {
            return false;
        }
    }

    private static String vacioANulo(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
