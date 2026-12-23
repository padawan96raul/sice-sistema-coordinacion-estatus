package mx.gob.imss.mssice.tfs.tfs;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Partes de la URL de una consulta guardada de TFS (partes_url de tfs_windows.py):
 * {@code http://servidor:8080/tfs/Coleccion/Proyecto/_queries/query/<guid>/}.
 */
public record UrlTfs(String coleccion, String proyecto, String guid, String host) {

    static final Pattern GUID = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    public static UrlTfs de(String url) {
        String texto = url == null ? "" : url.trim();
        URI uri;
        try {
            uri = new URI(texto);
        } catch (URISyntaxException e) {
            throw ErrorTfs.urlInvalida("La dirección de TFS no es una URL válida.");
        }
        String esquema = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!(esquema.equals("http") || esquema.equals("https")) || uri.getHost() == null) {
            throw ErrorTfs.urlInvalida("La dirección de TFS debe empezar con http:// o https://");
        }
        if (uri.getUserInfo() != null) {
            // Un usuario o contraseña dentro de la URL es una credencial guardada en la base.
            throw ErrorTfs.urlInvalida("La dirección de TFS no debe llevar usuario ni contraseña.");
        }
        List<String> segs = new ArrayList<>();
        for (String s : (uri.getRawPath() == null ? "" : uri.getRawPath()).split("/")) {
            if (!s.isEmpty()) segs.add(URLDecoder.decode(s, StandardCharsets.UTF_8));
        }
        int i = !segs.isEmpty() && segs.get(0).equalsIgnoreCase("tfs") ? 1 : 0;
        if (segs.size() < i + 2 || segs.get(i + 1).startsWith("_")) {
            throw ErrorTfs.urlInvalida("No encuentro la colección y el proyecto en la dirección de TFS "
                    + "(se espera …/tfs/Colección/Proyecto/…).");
        }
        String puerto = uri.getPort() > 0 ? ":" + uri.getPort() : "";
        String coleccion = esquema + "://" + uri.getHost() + puerto + "/" + String.join("/", crudos(uri, i + 1));
        String guid = "";
        List<String> candidatos = new ArrayList<>(segs.subList(i + 2, segs.size()));
        if (uri.getRawQuery() != null) candidatos.addAll(Arrays.asList(uri.getRawQuery().split("[&=]")));
        for (String parte : candidatos) {
            Matcher m = GUID.matcher(parte);
            if (m.find()) {
                guid = m.group();
                break;
            }
        }
        if (guid.isEmpty()) {
            throw ErrorTfs.urlInvalida("La URL de la consulta no trae el identificador de la consulta. Abre la consulta "
                    + "guardada en TFS y copia la dirección (…/_queries/query/xxxxxxxx-…).");
        }
        return new UrlTfs(coleccion, segs.get(i + 1), guid, uri.getHost().toLowerCase(Locale.ROOT));
    }

    /** Los primeros n segmentos tal como vienen (ya codificados), para no recodificar la colección. */
    private static List<String> crudos(URI uri, int n) {
        return Arrays.stream(uri.getRawPath().split("/")).filter(s -> !s.isEmpty()).limit(n).toList();
    }
}
