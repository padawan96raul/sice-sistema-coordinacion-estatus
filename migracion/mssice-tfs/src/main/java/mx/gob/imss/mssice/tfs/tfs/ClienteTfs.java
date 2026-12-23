package mx.gob.imss.mssice.tfs.tfs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.tfs.config.TfsPropiedades;
import mx.gob.imss.mssice.tfs.importacion.ElementoTfs;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriUtils;

/**
 * Lee los work items de una consulta guardada de TFS (ClienteTFS de tfs.py). Nunca escribe en TFS: solo GET.
 * Dos formas de entrar, en este orden:
 * <ol>
 *   <li>con la cuenta del Instituto de la persona dueña del proyecto, que capturó en «Mi conexión» (decisión del 22/12/2026):
 *       como la 4.13, que entraba con el usuario de Windows de cada quien. Basic, NTLM o Negotiate, lo que pida TFS;</li>
 *   <li>con el token (PAT) de la cuenta de servicio, si está configurado (plan-migracion.md, sección 4).</li>
 * </ol>
 */
@Slf4j
public class ClienteTfs {

    /** Como la 4.13: más de 2000 elementos en una consulta no caben en un correo de estatus. */
    static final int LIMITE = 2000;
    private static final int LOTE = 200;
    private static final List<String> CAMPOS_BASE = List.of("System.Id", "System.Title", "System.State",
            "System.WorkItemType", "System.AssignedTo", "System.AreaPath", "System.Tags", "System.IterationPath",
            "System.CreatedDate", "System.ChangedDate");
    private static final List<String> CAMPOS_EXTRA = List.of("Microsoft.VSTS.Common.Severity", "Microsoft.VSTS.Common.Priority");

    private final TfsPropiedades propiedades;
    private final RestClient http;
    private final ObjectMapper json = new ObjectMapper();

    public ClienteTfs(TfsPropiedades propiedades, RestClient.Builder builder) {
        this.propiedades = propiedades;
        this.http = builder.build();
    }

    /** Valida la URL (forma y host permitido) sin llamar a TFS. */
    public UrlTfs validar(String urlConsulta) {
        UrlTfs u = UrlTfs.de(urlConsulta);
        if (!propiedades.hosts().contains(u.host())) {
            throw ErrorTfs.urlInvalida("El servidor " + u.host() + " no está en la lista de servidores de TFS permitidos "
                    + "en SICE. Revisa la URL o pide que lo agreguen.");
        }
        return u;
    }

    /** Con el token de la cuenta de servicio. */
    public List<ElementoTfs> consultar(String urlConsulta) {
        return consultar(urlConsulta, null);
    }

    /** Hay con qué entrar: la cuenta de la persona o el token de la cuenta de servicio. */
    public boolean tieneToken() {
        return propiedades.token() != null && !propiedades.token().isBlank();
    }

    /**
     * @param credencial cuenta del Instituto de la persona; null para usar el token.
     * @throws ErrorTfs con {@code CONTRASENA_INSTITUCIONAL_RECHAZADA} si TFS no aceptó la contraseña de la persona.
     */
    public List<ElementoTfs> consultar(String urlConsulta, CredencialTfs credencial) {
        UrlTfs u = validar(urlConsulta);
        if (credencial == null && !tieneToken()) {
            throw new ErrorTfs("Para consultar TFS, captura tu contraseña del Instituto en «Mi conexión».", HttpStatus.CONFLICT,
                    "CONEXION_INSTITUCIONAL_REQUERIDA");
        }
        java.util.function.Function<String, JsonNode> get = url -> credencial == null ? get(url) : getComo(url, u.host(), credencial);
        String proyecto = UriUtils.encodePathSegment(u.proyecto(), StandardCharsets.UTF_8);
        JsonNode res = get.apply(u.coleccion() + "/" + proyecto + "/_apis/wit/wiql/" + u.guid() + "?api-version=" + version());
        List<Integer> ids = ids(res);
        if (ids.size() > LIMITE) ids = ids.subList(0, LIMITE);
        List<ElementoTfs> salida = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += LOTE) {
            String lote = ids.subList(i, Math.min(i + LOTE, ids.size())).stream().map(String::valueOf).collect(Collectors.joining(","));
            JsonNode items;
            try {
                items = get.apply(u.coleccion() + "/_apis/wit/workitems?ids=" + lote + "&fields=" + campos(true)
                        + "&errorPolicy=omit&api-version=" + version());
            } catch (ErrorTfs e) {
                if (RECHAZADA.equals(e.getErrorCode())) throw e;
                // El proceso de TFS puede no tener Severity/Priority: se repite sin ellos, como tfs.py.
                items = get.apply(u.coleccion() + "/_apis/wit/workitems?ids=" + lote + "&fields=" + campos(false)
                        + "&api-version=" + version());
            }
            for (JsonNode w : items.path("value")) {
                if (!w.isNull()) salida.add(elemento(w, u, proyecto));
            }
        }
        return salida;
    }

    private static List<Integer> ids(JsonNode res) {
        Set<Integer> ids = new LinkedHashSet<>();
        res.path("workItems").forEach(w -> ids.add(w.path("id").asInt()));
        if (ids.isEmpty()) {
            // Consultas de árbol o de ligas: los elementos vienen en workItemRelations.
            res.path("workItemRelations").forEach(r -> {
                JsonNode t = r.path("target").path("id");
                if (t.isInt()) ids.add(t.asInt());
            });
        }
        return new ArrayList<>(ids);
    }

    private ElementoTfs elemento(JsonNode w, UrlTfs u, String proyectoCodificado) {
        JsonNode f = w.path("fields");
        int id = w.path("id").isInt() ? w.path("id").asInt() : f.path("System.Id").asInt();
        return new ElementoTfs(id, String.valueOf(id), texto(f, "System.Title"), texto(f, "System.WorkItemType"),
                texto(f, "System.State"), persona(f.path("System.AssignedTo")),
                texto(f, "Microsoft.VSTS.Common.Severity"), texto(f, "Microsoft.VSTS.Common.Priority"),
                texto(f, "System.AreaPath"), texto(f, "System.Tags"), texto(f, "System.IterationPath"),
                fecha(texto(f, "System.CreatedDate")), fecha(texto(f, "System.ChangedDate")),
                u.coleccion() + "/" + proyectoCodificado + "/_workitems/edit/" + id);
    }

    private static String texto(JsonNode f, String campo) {
        JsonNode v = f.path(campo);
        return v.isMissingNode() || v.isNull() ? "" : v.asText();
    }

    /** TFS nuevo manda un objeto; el antiguo, "Nombre Apellido <DOMINIO\\usuario>". */
    static String persona(JsonNode v) {
        if (v == null || v.isMissingNode() || v.isNull()) return "";
        if (v.isObject()) {
            String nombre = v.path("displayName").asText("");
            return nombre.isEmpty() ? v.path("uniqueName").asText("") : nombre;
        }
        return v.asText().replaceAll("\\s*<[^>]*>\\s*$", "").trim();
    }

    private static Instant fecha(String iso) {
        if (iso.isEmpty()) return null;
        try {
            return OffsetDateTime.parse(iso).toInstant();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private String campos(boolean conExtra) {
        List<String> c = new ArrayList<>(CAMPOS_BASE);
        if (conExtra) c.addAll(CAMPOS_EXTRA);
        return String.join(",", c);
    }

    private String version() {
        return UriUtils.encodeQueryParam(propiedades.apiVersion(), StandardCharsets.UTF_8);
    }

    /** errorCode con que SICE marca la contraseña como rechazada y se la vuelve a pedir a la persona. */
    public static final String RECHAZADA = "CONTRASENA_INSTITUCIONAL_RECHAZADA";

    /**
     * GET con la cuenta de la persona. HttpURLConnection y no el HttpClient de Java porque es el que sabe NTLM y Negotiate,
     * los que usa un TFS en las instalaciones. Sin redirecciones: la contraseña no debe viajar a otro servidor.
     */
    JsonNode getComo(String url, String host, CredencialTfs credencial) {
        AutenticadorTfs autenticador = new AutenticadorTfs(host, credencial);
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) URI.create(url).toURL().openConnection();
            c.setAuthenticator(autenticador);
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
            c.setConnectTimeout(propiedades.timeoutMs());
            c.setReadTimeout(propiedades.timeoutMs());
            c.setRequestProperty("Accept", MediaType.APPLICATION_JSON_VALUE);
            int estado = c.getResponseCode();
            if (estado == 401) {
                throw new ErrorTfs("TFS rechazó tu contraseña del Instituto. Si ya la cambiaste, actualízala en «Mi conexión».",
                        HttpStatus.CONFLICT, RECHAZADA);
            }
            String cuerpo;
            try (InputStream in = estado >= 400 ? c.getErrorStream() : c.getInputStream()) {
                cuerpo = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            return interpretar(estado, cuerpo, "tu cuenta del Instituto");
        } catch (SocketTimeoutException e) {
            throw new ErrorTfs("TFS tardó demasiado en responder.", HttpStatus.GATEWAY_TIMEOUT, "TFS_TIEMPO_AGOTADO");
        } catch (IOException e) {
            log.warn("No se pudo conectar con TFS ({})", e.getClass().getSimpleName());
            throw ErrorTfs.respuesta("No se pudo conectar con TFS. Revisa que el servidor esté disponible.");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private JsonNode get(String url) {
        String auth = Base64.getEncoder().encodeToString((":" + propiedades.token()).getBytes(StandardCharsets.UTF_8));
        ResponseEntity<String> r;
        try {
            r = http.get().uri(URI.create(url))
                    .header(HttpHeaders.AUTHORIZATION, "Basic " + auth)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .onStatus(s -> true, (req, resp) -> { })
                    .toEntity(String.class);
        } catch (ResourceAccessException e) {
            if (e.getCause() instanceof HttpTimeoutException || (e.getMessage() != null && e.getMessage().contains("timed out"))) {
                throw new ErrorTfs("TFS tardó demasiado en responder.", HttpStatus.GATEWAY_TIMEOUT, "TFS_TIEMPO_AGOTADO");
            }
            // Sin el detalle de la excepción: puede traer la URL completa con datos de la consulta.
            log.warn("No se pudo conectar con TFS ({})", e.getClass().getSimpleName());
            throw ErrorTfs.respuesta("No se pudo conectar con TFS. Revisa que el servidor esté disponible.");
        }
        return interpretar(r.getStatusCode().value(), r.getBody() == null ? "" : r.getBody(), "la cuenta de servicio de SICE");
    }

    private JsonNode interpretar(int estado, String cuerpo, String quien) {
        if (estado == 401 || estado == 403 || estado == 203) {
            throw ErrorTfs.respuesta("TFS rechazó el acceso de " + quien + ". "
                    + "Revisa que tenga permiso de lectura de Work Items en ese proyecto.");
        }
        if (estado == 404) {
            throw ErrorTfs.respuesta("TFS no encontró esa consulta (404). Revisa la URL de la consulta.");
        }
        if (estado >= 300) {
            throw ErrorTfs.respuesta("TFS respondió con el código " + estado + ".");
        }
        if (cuerpo.stripLeading().startsWith("<")) {
            throw ErrorTfs.respuesta("TFS devolvió una página web en lugar de datos. Revisa la URL de la consulta.");
        }
        try {
            return json.readTree(cuerpo);
        } catch (Exception e) {
            throw ErrorTfs.respuesta("Respuesta de TFS no válida.");
        }
    }
}
