package mx.gob.imss.mssice.envios.correo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import mx.gob.imss.mssice.envios.projection.CapturaProjection;

/**
 * Lee del NFS las capturas que subió la persona en Datos de TFS (mssice-tfs las escribe). Orden de la 4.13: primero la imagen de la
 * consulta y después los dashboards en el orden de ref_dashboards. Lo que falte en el NFS se omite con un aviso.
 */
public final class LectorCapturas {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public record Resultado(List<DatosCorreo.Captura> capturas, List<String> avisos) {
    }

    private LectorCapturas() {
    }

    public static Resultado leer(Path base, List<CapturaProjection> vigentes, String dashboardsJson, ZoneId zona) {
        List<DatosCorreo.Captura> r = new ArrayList<>();
        List<String> avisos = new ArrayList<>();
        Map<Long, CapturaProjection> porId = vigentes.stream().collect(Collectors.toMap(CapturaProjection::getIdArchivo, Function.identity(), (a, b) -> b));
        vigentes.stream().filter(c -> DatosCorreo.Captura.IMAGEN_TFS.equals(c.getCveTipo())).reduce((a, b) -> b)
                .ifPresent(c -> agregar(base, c, DatosCorreo.Captura.IMAGEN_TFS, null, null, zona, r, avisos));
        for (JsonNode d : lista(dashboardsJson)) {
            CapturaProjection c = porId.get(d.path("id_archivo").asLong(-1));
            if (c != null && DatosCorreo.Captura.DASHBOARD.equals(c.getCveTipo()))
                agregar(base, c, DatosCorreo.Captura.DASHBOARD, d.path("titulo").asText(""), d.path("url").asText(""), zona, r, avisos);
        }
        return new Resultado(List.copyOf(r), List.copyOf(avisos));
    }

    private static void agregar(Path base, CapturaProjection c, String tipo, String titulo, String url, ZoneId zona,
                                List<DatosCorreo.Captura> r, List<String> avisos) {
        String nombre = DatosCorreo.Captura.IMAGEN_TFS.equals(tipo) ? "la imagen de la consulta de TFS" : "el dashboard «" + titulo + "»";
        try {
            byte[] b = Files.readAllBytes(resolver(base, c.getRefRutaRelativa()));
            String fecha = c.getStpAlta() == null ? null : FECHA.format(c.getStpAlta().atZone(zona));
            r.add(new DatosCorreo.Captura(tipo, titulo, url, fecha, c.getRefMime(), b, ancho(b)));
        } catch (IOException | IllegalArgumentException e) {
            avisos.add("No se encontró " + nombre + " en el NFS: el correo sale sin ella. Vuelve a subirla en Datos de TFS.");
        }
    }

    static Path resolver(Path base, String relativa) {
        Path b = base.toAbsolutePath().normalize();
        if (relativa == null || relativa.startsWith("/") || relativa.contains("..") || relativa.contains("\\"))
            throw new IllegalArgumentException("Ruta no válida");
        Path p = b.resolve(relativa).normalize();
        if (!p.startsWith(b)) throw new IllegalArgumentException("Ruta fuera del NFS");
        return p;
    }

    private static List<JsonNode> lista(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            JsonNode n = JSON.readTree(json);
            List<JsonNode> r = new ArrayList<>();
            if (n.isArray()) n.forEach(r::add);
            return r;
        } catch (IOException e) {
            return List.of();
        }
    }

    /** Ancho en píxeles de un PNG o JPEG, hasta 640 (ancho_imagen de la 4.13); 640 si no se puede leer. */
    static int ancho(byte[] d) {
        final int maximo = 640;
        try {
            if (d.length > 24 && (d[0] & 0xff) == 0x89 && d[1] == 'P')
                return Math.min(maximo, ((d[16] & 0xff) << 24) | ((d[17] & 0xff) << 16) | ((d[18] & 0xff) << 8) | (d[19] & 0xff));
            if (d.length > 4 && (d[0] & 0xff) == 0xFF && (d[1] & 0xff) == 0xD8) {
                int i = 2;
                while (i + 9 < d.length) {
                    if ((d[i] & 0xff) != 0xFF) return maximo;
                    int marca = d[i + 1] & 0xff;
                    if (marca >= 0xC0 && marca <= 0xCF && marca != 0xC4 && marca != 0xC8 && marca != 0xCC) {
                        int w = ((d[i + 7] & 0xff) << 8) | (d[i + 8] & 0xff);
                        return w > 0 ? Math.min(maximo, w) : maximo;
                    }
                    i += 2 + (((d[i + 2] & 0xff) << 8) | (d[i + 3] & 0xff));
                }
            }
        } catch (ArrayIndexOutOfBoundsException e) {
            return maximo;
        }
        return maximo;
    }
}
