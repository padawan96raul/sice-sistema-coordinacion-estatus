package mx.gob.imss.mssice.tfs.importacion;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Lee lo que exporta TFS (o cualquier matriz de QA) sin la API: CSV, TSV, XLSX o la tabla pegada.
 * Port de importacion.py de la 4.13, que es el oráculo: las columnas se detectan por nombre en inglés o español.
 */
public final class LectorImportacion {

    /**
     * Topes del lector, muy por encima de lo que admite la carga: filas leídas por hoja, columnas por fila y tamaño de cada parte
     * del .xlsx ya descomprimida. Un archivo de 10 MB puede descomprimirse a cientos de MB y POI arma todo en memoria; con el tope
     * de la parte el libro se rechaza antes de armarse. ZipSecureFile es de toda la JVM: aquí solo se leen libros subidos.
     */
    static final int MAX_FILAS_HOJA = 10_000;
    static final int MAX_COLUMNAS = 200;
    static final long MAX_PARTE_DESCOMPRIMIDA = 100L * 1024 * 1024;

    static {
        if (ZipSecureFile.getMaxEntrySize() > MAX_PARTE_DESCOMPRIMIDA) ZipSecureFile.setMaxEntrySize(MAX_PARTE_DESCOMPRIMIDA);
    }

    /** Una importación más grande no es una matriz de estatus: es un error de archivo. */
    static final int MAX_RENGLONES = 5000;

    /** Campo interno → encabezados aceptados, sin acentos y en minúsculas (SINONIMOS de importacion.py, mismo orden). */
    private static final Map<String, List<String>> SINONIMOS = new LinkedHashMap<>();

    static {
        SINONIMOS.put("tfs_id", List.of("id", "work item id", "id de elemento de trabajo", "identificador", "folio",
                "no", "no.", "num", "numero", "#", "id hallazgo", "id del hallazgo", "id caso", "id del caso", "id cp"));
        SINONIMOS.put("titulo", List.of("title", "titulo", "nombre", "descripcion", "hallazgo", "resumen", "summary",
                "nombre del caso", "caso de prueba", "descripcion del hallazgo", "nombre del caso de prueba"));
        SINONIMOS.put("estado", List.of("state", "estado", "estatus", "status", "estado actual"));
        SINONIMOS.put("severidad", List.of("severity", "severidad", "criticidad", "impacto", "gravedad"));
        SINONIMOS.put("prioridad", List.of("priority", "prioridad"));
        SINONIMOS.put("asignado", List.of("assigned to", "asignado a", "asignado", "responsable", "owner", "desarrollador", "atiende"));
        SINONIMOS.put("tipo", List.of("work item type", "tipo de elemento de trabajo", "tipo", "type", "tipo de hallazgo"));
        SINONIMOS.put("area", List.of("area path", "ruta de area", "ruta de acceso del area", "area", "modulo",
                "funcionalidad", "hu", "historia de usuario", "cu", "componente", "submodulo"));
        SINONIMOS.put("etiquetas", List.of("tags", "etiquetas", "etiqueta"));
        SINONIMOS.put("iteracion", List.of("iteration path", "ruta de iteracion", "ruta de acceso de iteracion", "iteracion",
                "iteration", "sprint", "fase"));
        SINONIMOS.put("creado", List.of("created date", "fecha de creacion", "fecha creacion", "fecha de registro",
                "fecha registro", "fecha de alta", "fecha deteccion", "fecha de deteccion", "fecha"));
        SINONIMOS.put("modificado", List.of("changed date", "fecha de cambio", "fecha de modificacion", "fecha modificacion",
                "fecha de actualizacion", "fecha de cierre"));
    }

    private static final Pattern ENLACE_MD = Pattern.compile("^\\s*\\[([^\\]]+)\\]\\((https?://[^)\\s]+)\\)\\s*$");
    private static final Pattern ENTERO = Pattern.compile("\\d{1,9}(\\.0)?");
    private static final Pattern SERIE_EXCEL = Pattern.compile("\\d{4,5}(\\.\\d+)?");
    private static final Pattern AM_PM = Pattern.compile("\\s*(a\\.?\\s?m\\.?|p\\.?\\s?m\\.?)$", Pattern.CASE_INSENSITIVE);
    private static final List<DateTimeFormatter> FORMATOS = List.of(
            "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd",
            "d/M/yyyy h:mm:ss a", "d/M/yyyy h:mm a", "d/M/yyyy H:mm:ss", "d/M/yyyy H:mm", "d/M/yyyy",
            "M/d/yyyy h:mm:ss a", "M/d/yyyy h:mm a", "M/d/yyyy", "d-M-yyyy").stream()
            .map(p -> new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(p).toFormatter(Locale.US))
            .toList();

    private final ZoneId zona;

    /** @param zona zona de las fechas sin zona del archivo (las de TFS en pantalla son hora local). */
    public LectorImportacion(ZoneId zona) {
        this.zona = zona;
    }

    public ResultadoImportacion importarArchivo(String nombre, byte[] datos, String urlBase, String proyecto) {
        return importar(leerArchivo(nombre, datos), urlBase, proyecto);
    }

    public ResultadoImportacion importarTexto(String texto, String urlBase, String proyecto) {
        Map<String, List<List<String>>> hojas = new LinkedHashMap<>();
        hojas.put("texto pegado", TablaTexto.leer(texto));
        return importar(hojas, urlBase, proyecto);
    }

    private ResultadoImportacion importar(Map<String, List<List<String>>> hojas, String urlBase, String proyecto) {
        Deteccion d = detectar(hojas);
        List<ElementoTfs> elementos = normalizar(d.filas, d.encabezado, d.mapa, urlBase, proyecto);
        if (elementos.size() > MAX_RENGLONES) {
            throw new ErrorImportacion("El archivo trae " + elementos.size() + " renglones; el máximo es " + MAX_RENGLONES
                    + ". Filtra la consulta en TFS antes de exportarla.");
        }
        List<String> enc = d.filas.get(d.encabezado);
        Map<String, String> columnas = new LinkedHashMap<>();
        d.mapa.forEach((campo, i) -> {
            if (i < enc.size()) columnas.put(campo, enc.get(i));
        });
        return new ResultadoImportacion(elementos, d.hoja, d.encabezado + 1, columnas);
    }

    // ---------------------------------------------------------------- lectores

    static Map<String, List<List<String>>> leerArchivo(String nombre, byte[] datos) {
        String ext = nombre == null || nombre.lastIndexOf('.') < 0 ? "" : nombre.substring(nombre.lastIndexOf('.')).toLowerCase(Locale.ROOT);
        boolean zip = datos.length >= 2 && datos[0] == 'P' && datos[1] == 'K';
        if (ext.equals(".xlsx") || ext.equals(".xlsm") || zip) return leerXlsx(datos);
        if (ext.equals(".xls")) {
            throw new ErrorImportacion("Los archivos .xls (Excel 97-2003) no se pueden leer. Ábrelo en Excel "
                    + "y guárdalo como .xlsx o .csv.");
        }
        Map<String, List<List<String>>> hojas = new LinkedHashMap<>();
        hojas.put("datos", TablaTexto.leer(decodificar(datos)));
        return hojas;
    }

    /** UTF-8 (con o sin BOM) si es válido; si no, Windows-1252, que es como guarda Excel en español. */
    static String decodificar(byte[] datos) {
        try {
            String t = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(datos)).toString();
            return t.startsWith("\uFEFF") ? t.substring(1) : t;
        } catch (CharacterCodingException e) {
            return new String(datos, Charset.forName("windows-1252"));
        }
    }

    /** Valores crudos como los leía la 4.13: números sin formato y fechas como número de serie de Excel. */
    static Map<String, List<List<String>>> leerXlsx(byte[] datos) {
        Map<String, List<List<String>>> hojas = new LinkedHashMap<>();
        try (Workbook libro = new XSSFWorkbook(new ByteArrayInputStream(datos))) {
            for (Sheet hoja : libro) {
                List<List<String>> filas = new ArrayList<>();
                for (Row fila : hoja) {
                    // Una plantilla trae filas con formato y sin datos hasta muy abajo: esas se saltan sin guardarlas. Con datos
                    // después del tope se rechaza antes de llenar la memoria con un libro de un millón de filas.
                    if (fila.getRowNum() >= MAX_FILAS_HOJA) {
                        if (tieneDatos(fila)) throw new ErrorImportacion("La hoja «" + hoja.getSheetName() + "» tiene datos después de la fila "
                                + MAX_FILAS_HOJA + ". Deja solo la tabla en el archivo y vuelve a cargarlo.");
                        continue;
                    }
                    while (filas.size() < fila.getRowNum()) filas.add(List.of()); // Excel omite filas vacías
                    List<String> valores = new ArrayList<>();
                    int columnas = Math.min(Math.max(fila.getLastCellNum(), 0), MAX_COLUMNAS);
                    for (int c = 0; c < columnas; c++) valores.add(valor(fila.getCell(c)));
                    filas.add(valores);
                }
                hojas.put(hoja.getSheetName(), filas);
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof ErrorImportacion ei) throw ei;
            throw new ErrorImportacion("El archivo no es un Excel .xlsx válido. Si es .xls antiguo, "
                    + "ábrelo en Excel y guárdalo como .xlsx o .csv.");
        }
        return hojas;
    }

    private static boolean tieneDatos(Row fila) {
        for (Cell celda : fila) if (!valor(celda).isBlank()) return true;
        return false;
    }

    private static String valor(Cell celda) {
        if (celda == null) return "";
        CellType tipo = celda.getCellType() == CellType.FORMULA ? celda.getCachedFormulaResultType() : celda.getCellType();
        return switch (tipo) {
            case NUMERIC -> BigDecimal.valueOf(celda.getNumericCellValue()).stripTrailingZeros().toPlainString();
            case BOOLEAN -> String.valueOf(celda.getBooleanCellValue());
            case STRING -> celda.getStringCellValue();
            default -> "";
        };
    }

    // ---------------------------------------------------------------- detección de columnas

    static String norm(String texto) {
        String t = Normalizer.normalize(texto == null ? "" : texto, Normalizer.Form.NFKD).replaceAll("[^\\p{ASCII}]", "");
        return t.strip().toLowerCase(Locale.ROOT).replace('_', ' ').replaceAll("\\s+", " ");
    }

    static Map<String, Integer> mapearEncabezado(List<String> fila) {
        Map<String, Integer> mapa = new LinkedHashMap<>();
        List<String> normal = fila.stream().map(LectorImportacion::norm).toList();
        // 1) coincidencia exacta  2) el encabezado empieza con el sinónimo
        for (boolean exacta : new boolean[]{true, false}) {
            for (Map.Entry<String, List<String>> e : SINONIMOS.entrySet()) {
                if (mapa.containsKey(e.getKey())) continue;
                buscar:
                for (String sin : e.getValue()) {
                    for (int i = 0; i < normal.size(); i++) {
                        String h = normal.get(i);
                        if (mapa.containsValue(i) || h.isEmpty()) continue;
                        if (exacta ? h.equals(sin) : (sin.length() > 3 && h.startsWith(sin))) {
                            mapa.put(e.getKey(), i);
                            break buscar;
                        }
                    }
                }
            }
        }
        return mapa;
    }

    /** Sin encabezado de ID reconocible (al copiar de TFS llega "D" en lugar de "ID"): la columna de enteros únicos. */
    static void inferirId(List<List<String>> filas, int enc, Map<String, Integer> mapa) {
        Set<Integer> usadas = new HashSet<>(mapa.values());
        List<List<String>> datos = filas.subList(enc + 1, Math.min(filas.size(), enc + 41)).stream()
                .filter(f -> f.stream().anyMatch(c -> !c.isBlank())).toList();
        if (datos.isEmpty()) return;
        int ancho = datos.stream().mapToInt(List::size).max().orElse(0);
        for (int i = 0; i < ancho; i++) {
            if (usadas.contains(i)) continue;
            final int col = i;
            List<String> valores = datos.stream().filter(f -> col < f.size() && !f.get(col).isBlank()).map(f -> f.get(col).strip()).toList();
            boolean enteros = valores.stream().allMatch(v -> ENTERO.matcher(separarEnlace(v)[0]).matches());
            if (valores.size() >= Math.max(1, (int) (datos.size() * 0.8)) && enteros && new HashSet<>(valores).size() == valores.size()) {
                mapa.put("tfs_id", i);
                return;
            }
        }
    }

    private record Deteccion(String hoja, List<List<String>> filas, int encabezado, Map<String, Integer> mapa) {
    }

    /** La hoja y la fila de encabezados con más columnas reconocidas (las de título y estado pesan más). */
    static Deteccion detectar(Map<String, List<List<String>>> hojas) {
        Deteccion mejor = null;
        int mejoresPuntos = -1;
        for (Map.Entry<String, List<List<String>>> h : hojas.entrySet()) {
            List<List<String>> filas = h.getValue();
            for (int i = 0; i < Math.min(filas.size(), 25); i++) {
                Map<String, Integer> mapa = mapearEncabezado(filas.get(i));
                int puntos = mapa.size() + (mapa.containsKey("titulo") ? 2 : 0) + (mapa.containsKey("estado") ? 1 : 0);
                if (puntos > mejoresPuntos) {
                    mejoresPuntos = puntos;
                    mejor = new Deteccion(h.getKey(), filas, i, mapa);
                }
            }
        }
        if (mejor != null && mejor.mapa.containsKey("titulo") && !mejor.mapa.containsKey("tfs_id")) {
            inferirId(mejor.filas, mejor.encabezado, mejor.mapa);
        }
        if (mejor == null || !mejor.mapa.containsKey("titulo")) {
            throw new ErrorImportacion("No encontré una columna de título (Title / Título / Nombre / Descripción). "
                    + "Verifica que el archivo o el texto pegado incluya la fila de encabezados.");
        }
        return mejor;
    }

    // ---------------------------------------------------------------- normalización

    /** '[11369](http://tfs/...)' → {"11369", "http://tfs/..."}; si no es enlace, {v, ""}. */
    static String[] separarEnlace(String v) {
        Matcher m = ENLACE_MD.matcher(v == null ? "" : v);
        return m.matches() ? new String[]{m.group(1).strip(), m.group(2)} : new String[]{v == null ? "" : v.strip(), ""};
    }

    Instant fecha(String valor) {
        String v = valor == null ? "" : valor.strip();
        if (v.isEmpty()) return null;
        if (SERIE_EXCEL.matcher(v).matches()) {
            double dias = Double.parseDouble(v);
            long segundos = Math.round(dias * 86400);
            return LocalDateTime.of(1899, 12, 30, 0, 0).plusSeconds(segundos).atZone(zona).toInstant();
        }
        Matcher m = AM_PM.matcher(v);
        String v2 = m.find() ? v.substring(0, m.start()) + (Character.toLowerCase(m.group(1).charAt(0)) == 'a' ? " AM" : " PM") : v;
        v2 = v2.replace("Z", "");
        v2 = v2.length() > 26 ? v2.substring(0, 26) : v2;
        if (v2.matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\..*")) v2 = v2.substring(0, 19);
        for (DateTimeFormatter f : FORMATOS) {
            try {
                return LocalDateTime.parse(v2, f).atZone(zona).toInstant();
            } catch (DateTimeParseException e) {
                try {
                    return LocalDate.parse(v2, f).atStartOfDay(zona).toInstant();
                } catch (DateTimeParseException ignorada) {
                    // siguiente formato
                }
            }
        }
        return null; // la 4.13 guardaba el texto tal cual; la columna es timestamptz y queda vacía
    }

    List<ElementoTfs> normalizar(List<List<String>> filas, int enc, Map<String, Integer> mapa, String urlBase, String proyecto) {
        List<ElementoTfs> items = new ArrayList<>();
        for (List<String> fila : filas.subList(enc + 1, filas.size())) {
            if (fila.stream().allMatch(String::isBlank)) continue;
            String titulo = separarEnlace(val(fila, mapa, "titulo"))[0];
            if (titulo.isEmpty()) continue;
            String[] id = separarEnlace(val(fila, mapa, "tfs_id"));
            String ident = id[0].matches("\\d+\\.0") ? id[0].substring(0, id[0].length() - 2) : id[0];
            String url = !id[1].isEmpty() ? id[1] : separarEnlace(val(fila, mapa, "titulo"))[1];
            Integer num = null;
            if (ident.matches("\\d{1,9}")) num = Integer.valueOf(ident);
            if (url.isEmpty() && urlBase != null && !urlBase.isBlank() && num != null) {
                String base = urlBase.replaceAll("/+$", "");
                url = (proyecto == null || proyecto.isBlank() ? base : base + "/" + proyecto) + "/_workitems/edit/" + num;
            }
            items.add(new ElementoTfs(num, ident, titulo, val(fila, mapa, "tipo"), val(fila, mapa, "estado"),
                    val(fila, mapa, "asignado").replaceAll("\\s*<[^>]*>\\s*$", ""), val(fila, mapa, "severidad"),
                    val(fila, mapa, "prioridad"), val(fila, mapa, "area"), val(fila, mapa, "etiquetas"),
                    val(fila, mapa, "iteracion"), fecha(val(fila, mapa, "creado")), fecha(val(fila, mapa, "modificado")), url));
        }
        return items;
    }

    private static String val(List<String> fila, Map<String, Integer> mapa, String campo) {
        Integer i = mapa.get(campo);
        return i != null && i < fila.size() ? fila.get(i).strip() : "";
    }
}
