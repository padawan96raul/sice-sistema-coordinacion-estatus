package mx.gob.imss.mssice.envios.formato;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Lee un libro como {hoja: filas de texto} (leer_archivo de importacion.py de la 4.13). Es copia del lector de mssice-tfs:
 * cada micro es un repo aparte. Si se corrige uno, revisar el otro.
 */
public final class LibroArchivo {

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

    private LibroArchivo() {
    }

    public static Map<String, List<List<String>>> leer(String nombre, byte[] datos) {
        String ext = nombre == null || nombre.lastIndexOf('.') < 0 ? "" : nombre.substring(nombre.lastIndexOf('.')).toLowerCase(Locale.ROOT);
        boolean zip = datos.length >= 2 && datos[0] == 'P' && datos[1] == 'K';
        if (ext.equals(".xlsx") || ext.equals(".xlsm") || zip) return leerXlsx(datos);
        if (ext.equals(".xls")) {
            throw new ErrorFormato("Los archivos .xls (Excel 97-2003) no se pueden leer. Ábrelo en Excel "
                    + "y guárdalo como .xlsx o .csv.");
        }
        Map<String, List<List<String>>> hojas = new LinkedHashMap<>();
        hojas.put("datos", leerTexto(decodificar(datos)));
        return hojas;
    }

    /** Minúsculas, sin acentos, «_» como espacio y espacios juntos (_norm de importacion.py). */
    public static String norm(String texto) {
        String t = Normalizer.normalize(texto == null ? "" : texto, Normalizer.Form.NFKD).replaceAll("[^\\p{ASCII}]", "");
        return t.strip().toLowerCase(Locale.ROOT).replace('_', ' ').replaceAll("\\s+", " ");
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

    /** Valores crudos como los leía la 4.13: números sin formato; una fórmula sin valor guardado es vacía. */
    static Map<String, List<List<String>>> leerXlsx(byte[] datos) {
        Map<String, List<List<String>>> hojas = new LinkedHashMap<>();
        try (Workbook libro = new XSSFWorkbook(new ByteArrayInputStream(datos))) {
            for (Sheet hoja : libro) {
                List<List<String>> filas = new ArrayList<>();
                for (Row fila : hoja) {
                    // Una plantilla trae filas con formato y sin datos hasta muy abajo: esas se saltan sin guardarlas. Con datos
                    // después del tope se rechaza antes de llenar la memoria con un libro de un millón de filas.
                    if (fila.getRowNum() >= MAX_FILAS_HOJA) {
                        if (tieneDatos(fila)) throw new ErrorFormato("La hoja «" + hoja.getSheetName() + "» tiene datos después de la fila "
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
            if (e instanceof ErrorFormato ef) throw ef;
            throw new ErrorFormato("El archivo no es un Excel .xlsx válido. Si es .xls antiguo, "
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
        if (celda.getCellType() == CellType.FORMULA && celda instanceof XSSFCell x && x.getRawValue() == null) return "";
        CellType tipo = celda.getCellType() == CellType.FORMULA ? celda.getCachedFormulaResultType() : celda.getCellType();
        return switch (tipo) {
            case NUMERIC -> BigDecimal.valueOf(celda.getNumericCellValue()).stripTrailingZeros().toPlainString();
            case BOOLEAN -> celda.getBooleanCellValue() ? "1" : "0";
            case STRING -> celda.getStringCellValue();
            default -> "";
        };
    }

    // ---------------------------------------------------------------- CSV, TSV o tabla pegada (leer_texto)

    static List<List<String>> leerTexto(String texto) {
        String t = texto.replace("\r\n", "\n").replace('\r', '\n');
        t = t.replaceAll("^\n+|\n+$", "");
        if (t.isBlank()) return List.of();
        String muestra = t.substring(0, Math.min(t.length(), 5000));
        return parsear(t, delimitador(muestra));
    }

    /** Tabulador si lo hay; si no, el separador que más se repite fuera de comillas en la primera línea. */
    static char delimitador(String muestra) {
        if (muestra.indexOf('\t') >= 0) return '\t';
        String primera = muestra.split("\n", 2)[0];
        char mejor = ',';
        int max = -1;
        for (char c : new char[]{',', ';', '|'}) {
            int n = 0;
            boolean comillas = false;
            for (char x : primera.toCharArray()) {
                if (x == '"') comillas = !comillas;
                else if (x == c && !comillas) n++;
            }
            if (n > max) {
                max = n;
                mejor = c;
            }
        }
        return mejor;
    }

    /** RFC 4180: comillas dobles, comillas escapadas ("") y saltos de línea dentro de un campo. */
    static List<List<String>> parsear(String t, char d) {
        List<List<String>> filas = new ArrayList<>();
        List<String> fila = new ArrayList<>();
        StringBuilder campo = new StringBuilder();
        boolean comillas = false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (comillas) {
                if (c == '"') {
                    if (i + 1 < t.length() && t.charAt(i + 1) == '"') {
                        campo.append('"');
                        i++;
                    } else {
                        comillas = false;
                    }
                } else {
                    campo.append(c);
                }
            } else if (c == '"' && campo.isEmpty()) {
                comillas = true;
            } else if (c == d) {
                fila.add(campo.toString());
                campo.setLength(0);
            } else if (c == '\n') {
                fila.add(campo.toString());
                campo.setLength(0);
                filas.add(fila);
                fila = new ArrayList<>();
            } else {
                campo.append(c);
            }
        }
        fila.add(campo.toString());
        filas.add(fila);
        return filas;
    }
}
