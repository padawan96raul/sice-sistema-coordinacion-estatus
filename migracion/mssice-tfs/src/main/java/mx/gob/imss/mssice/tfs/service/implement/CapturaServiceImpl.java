package mx.gob.imss.mssice.tfs.service.implement;

import static mx.gob.imss.mssice.tfs.constants.ConstantsResponseService.MSG_ERROR_CONSULTA;
import static mx.gob.imss.mssice.tfs.constants.ConstantsResponseService.MSG_ERROR_REGISTRO;
import static mx.gob.imss.mssice.tfs.constants.ConstantsResponseService.MSG_EXITO_CONSULTA;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.tfs.captura.AlmacenNfs;
import mx.gob.imss.mssice.tfs.captura.Imagenes;
import mx.gob.imss.mssice.tfs.dto.CapturasTfsDto;
import mx.gob.imss.mssice.tfs.dto.ResponseServiceDto;
import mx.gob.imss.mssice.tfs.exception.IntentionalException;
import mx.gob.imss.mssice.tfs.helpers.HelpersResponseService;
import mx.gob.imss.mssice.tfs.projection.ArchivoProjection;
import mx.gob.imss.mssice.tfs.projection.ProyectoTfsProjection;
import mx.gob.imss.mssice.tfs.repository.CapturaRepository;
import mx.gob.imss.mssice.tfs.repository.ProyectoTfsRepository;
import mx.gob.imss.mssice.tfs.security.CodigoRol;
import mx.gob.imss.mssice.tfs.service.CapturaService;
import mx.gob.imss.mssice.tfs.util.TokenUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.web.multipart.MultipartFile;

/**
 * Imagen de la consulta de TFS y dashboards del anexo (tfs_imagen y tfs_dashboards de la 4.13). En la 4.13 la imagen se pegaba o se
 * subía y los dashboards los capturaba Edge con el usuario de Windows; en el pod no hay sesión de Windows, así que aquí la persona
 * sube las capturas (PNG o JPEG). Los archivos van al NFS (R-11) y sus datos a sicet_archivo con SHA-256; la lista de dashboards
 * (título, liga y archivo) a sicet_proyecto.ref_dashboards.
 */
@Slf4j
@Service
public class CapturaServiceImpl implements CapturaService {

    static final long MAX_BYTES = 5L * 1024 * 1024;
    static final int MAX_DASHBOARDS = 5;
    static final int MAX_TITULO = 150;
    static final int MAX_URL = 1000;
    static final String IMAGEN = "imagen_tfs";
    static final String DASHBOARD = "dashboard";
    private static final String CODIGO = "CAPTURA_INVALIDA";

    private final CapturaRepository repositorio;
    private final ProyectoTfsRepository proyectos;
    private final AlmacenNfs almacen;
    private final HelpersResponseService helpers;
    private final ObjectMapper json = new ObjectMapper();
    private final Clock reloj;

    @Autowired
    public CapturaServiceImpl(CapturaRepository repositorio, ProyectoTfsRepository proyectos, AlmacenNfs almacen, HelpersResponseService helpers) {
        this(repositorio, proyectos, almacen, helpers, Clock.systemUTC());
    }

    CapturaServiceImpl(CapturaRepository repositorio, ProyectoTfsRepository proyectos, AlmacenNfs almacen, HelpersResponseService helpers,
                       Clock reloj) {
        this.repositorio = repositorio;
        this.proyectos = proyectos;
        this.almacen = almacen;
        this.helpers = helpers;
        this.reloj = reloj;
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto consultar(Long idProyecto) {
        try {
            visible(idProyecto);
            return helpers.buildExito(MSG_EXITO_CONSULTA, vista(idProyecto));
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_CONSULTA);
        }
    }

    @Override
    @Transactional
    public ResponseServiceDto subirImagen(Long idProyecto, MultipartFile archivo) {
        return escribir(idProyecto, usuario -> {
            Instant ahora = reloj.instant();
            for (ArchivoProjection a : repositorio.vigentes(idProyecto))
                if (IMAGEN.equals(a.getCveTipo())) repositorio.darDeBaja(idProyecto, a.getIdArchivo(), usuario, ahora);
            guardarArchivo(idProyecto, IMAGEN, archivo, usuario, ahora);
            return "Se guardó la imagen de la consulta de TFS.";
        });
    }

    @Override
    @Transactional
    public ResponseServiceDto quitarImagen(Long idProyecto) {
        return escribir(idProyecto, usuario -> {
            Instant ahora = reloj.instant();
            int n = 0;
            for (ArchivoProjection a : repositorio.vigentes(idProyecto))
                if (IMAGEN.equals(a.getCveTipo())) n += repositorio.darDeBaja(idProyecto, a.getIdArchivo(), usuario, ahora);
            if (n == 0) throw new IntentionalException("El proyecto no tiene imagen de la consulta.", HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
            return "Se quitó la imagen de la consulta de TFS.";
        });
    }

    @Override
    @Transactional
    public ResponseServiceDto agregarDashboard(Long idProyecto, String titulo, String url, MultipartFile archivo) {
        return escribir(idProyecto, usuario -> {
            String t = titulo == null ? "" : titulo.strip();
            String u = url == null ? "" : url.strip();
            if (t.isEmpty()) throw invalido("Escribe el título del dashboard.");
            if (t.length() > MAX_TITULO) throw invalido("El título admite hasta " + MAX_TITULO + " caracteres.");
            if (u.length() > MAX_URL) throw invalido("La liga admite hasta " + MAX_URL + " caracteres.");
            if (!u.isEmpty() && !u.matches("(?i)^https?://\\S+$")) throw invalido("La liga debe empezar con http:// o https://.");
            ArrayNode lista = dashboardsGuardados(idProyecto);
            if (lista.size() >= MAX_DASHBOARDS) throw invalido("Caben hasta " + MAX_DASHBOARDS + " dashboards por proyecto.");
            Instant ahora = reloj.instant();
            Long id = guardarArchivo(idProyecto, DASHBOARD, archivo, usuario, ahora);
            ObjectNode d = lista.addObject();
            d.put("titulo", t);
            d.put("url", u);
            d.put("id_archivo", id);
            repositorio.guardarDashboards(idProyecto, json.writeValueAsString(lista), usuario, ahora);
            return "Se agregó el dashboard «" + t + "».";
        });
    }

    @Override
    @Transactional
    public ResponseServiceDto quitarDashboard(Long idProyecto, Long idArchivo) {
        return escribir(idProyecto, usuario -> {
            ArrayNode lista = dashboardsGuardados(idProyecto);
            ArrayNode nueva = json.createArrayNode();
            for (JsonNode d : lista) if (d.path("id_archivo").asLong(-1) != idArchivo) nueva.add(d);
            if (nueva.size() == lista.size())
                throw new IntentionalException("No existe ese dashboard en el proyecto.", HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
            Instant ahora = reloj.instant();
            repositorio.darDeBaja(idProyecto, idArchivo, usuario, ahora);
            repositorio.guardarDashboards(idProyecto, json.writeValueAsString(nueva), usuario, ahora);
            return "Se quitó el dashboard.";
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Contenido contenido(Long idProyecto, Long idArchivo) throws IntentionalException {
        visible(idProyecto);
        ArchivoProjection a = repositorio.vigentes(idProyecto).stream().filter(x -> x.getIdArchivo().equals(idArchivo)).findFirst()
                .orElseThrow(() -> new IntentionalException("No existe ese archivo en el proyecto.", HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND"));
        try {
            return new Contenido(a.getRefMime(), almacen.leer(a.getRefRutaRelativa()));
        } catch (IOException e) {
            log.error("No se pudo leer {} del NFS: {}", a.getRefRutaRelativa(), e.getMessage());
            throw new IntentionalException("El archivo no está en el NFS. Vuelve a subirlo.", HttpStatus.NOT_FOUND, "ARCHIVO_NO_DISPONIBLE");
        }
    }

    // ---------------------------------------------------------------- internos

    @FunctionalInterface
    private interface Escritura {
        String hacer(String usuario) throws Exception;
    }

    private ResponseServiceDto escribir(Long idProyecto, Escritura e) {
        try {
            String usuario = TokenUtil.obtenerUsuarioDelToken();
            propio(idProyecto, usuario);
            proyectos.bloquearProyecto(idProyecto);
            String mensaje = e.hacer(usuario);
            return helpers.buildExito(mensaje, vista(idProyecto));
        } catch (IntentionalException ie) {
            deshacer();
            return helpers.buildIntentionalException(ie);
        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
            deshacer();
            return helpers.buildError(MSG_ERROR_REGISTRO);
        }
    }

    /** El error se responde en el sobre: sin esto quedaría a medias lo ya escrito (baja de la imagen anterior, lista de dashboards). */
    private static void deshacer() {
        try {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
        } catch (org.springframework.transaction.NoTransactionException sinTransaccion) {
            // Fuera de Spring (pruebas unitarias) no hay transacción que marcar.
        }
    }

    /** Valida, escribe al NFS y registra. El archivo queda en el NFS aunque la transacción se deshaga (no se borra nada). */
    private Long guardarArchivo(Long idProyecto, String tipo, MultipartFile archivo, String usuario, Instant ahora) throws Exception {
        if (archivo == null || archivo.isEmpty())
            throw new IntentionalException("Falta la imagen (parte «archivo»).", HttpStatus.BAD_REQUEST, "ARCHIVO_REQUERIDO");
        if (archivo.getSize() > MAX_BYTES) throw invalido("La imagen pasa de 5 MB.");
        byte[] bytes = archivo.getBytes();
        String mime = Imagenes.mime(bytes);
        if (mime == null) throw invalido("La captura debe ser PNG o JPEG.");
        String ruta = almacen.guardar(tipo, idProyecto, Imagenes.extension(mime), bytes);
        String nombre = archivo.getOriginalFilename() == null || archivo.getOriginalFilename().isBlank()
                ? "captura." + Imagenes.extension(mime) : recortar(archivo.getOriginalFilename().replaceAll("[\\\\/]", "_"), 255);
        return repositorio.insertar(idProyecto, tipo, nombre, ruta, mime, bytes.length, sha256(bytes), usuario, ahora)
                .orElseThrow(() -> new IllegalStateException("Falta el tipo " + tipo + " en sicec_tipo_archivo"));
    }

    private CapturasTfsDto vista(Long idProyecto) throws IOException {
        List<ArchivoProjection> vigentes = repositorio.vigentes(idProyecto);
        Map<Long, ArchivoProjection> porId = vigentes.stream().collect(Collectors.toMap(ArchivoProjection::getIdArchivo, Function.identity()));
        CapturasTfsDto.Archivo imagen = vigentes.stream().filter(a -> IMAGEN.equals(a.getCveTipo())).reduce((a, b) -> b).map(this::dto).orElse(null);
        List<CapturasTfsDto.Dashboard> dash = new ArrayList<>();
        for (JsonNode d : dashboardsGuardados(idProyecto)) {
            ArchivoProjection a = porId.get(d.path("id_archivo").asLong(-1));
            dash.add(new CapturasTfsDto.Dashboard(d.path("titulo").asText(""), d.path("url").asText(""), a == null ? null : dto(a)));
        }
        return new CapturasTfsDto(imagen, List.copyOf(dash), MAX_DASHBOARDS, MAX_BYTES);
    }

    private CapturasTfsDto.Archivo dto(ArchivoProjection a) {
        return new CapturasTfsDto.Archivo(a.getIdArchivo(), a.getNomOriginal(), a.getRefMime(), a.getNumBytes(), a.getStpAlta());
    }

    /** La lista guardada; tolera vacío, JSON roto o la forma de la 4.13 migrada (solo título y liga). */
    private ArrayNode dashboardsGuardados(Long idProyecto) throws IOException {
        String txt = repositorio.dashboards(idProyecto).orElse(null);
        if (txt == null || txt.isBlank()) return json.createArrayNode();
        try {
            JsonNode n = json.readTree(txt);
            return n instanceof ArrayNode a ? a : json.createArrayNode();
        } catch (IOException e) {
            log.warn("ref_dashboards no es una lista JSON en el proyecto {}", idProyecto);
            return json.createArrayNode();
        }
    }

    private ProyectoTfsProjection visible(Long idProyecto) throws IntentionalException {
        boolean jefe = TokenUtil.obtenerRoles().contains(CodigoRol.JEFE);
        String yo = TokenUtil.obtenerUsuarioDelToken();
        return proyectos.consultar(idProyecto).filter(p -> jefe || p.getCveCuenta().equals(yo)).orElseThrow(() -> noExiste(idProyecto));
    }

    private ProyectoTfsProjection propio(Long idProyecto, String usuario) throws IntentionalException {
        return proyectos.consultar(idProyecto).filter(p -> p.getCveCuenta().equals(usuario)).orElseThrow(() -> noExiste(idProyecto));
    }

    private static IntentionalException noExiste(Long idProyecto) {
        return new IntentionalException("No existe el proyecto " + idProyecto + ".", HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
    }

    private static IntentionalException invalido(String m) {
        return new IntentionalException(m, HttpStatus.BAD_REQUEST, CODIGO);
    }

    static String sha256(byte[] b) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
    }

    private static String recortar(String s, int max) {
        return s.length() > max ? s.substring(s.length() - max) : s;
    }
}
