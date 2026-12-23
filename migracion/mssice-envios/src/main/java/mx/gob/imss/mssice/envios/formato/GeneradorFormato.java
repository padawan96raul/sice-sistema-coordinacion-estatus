package mx.gob.imss.mssice.envios.formato;

import static mx.gob.imss.mssice.envios.formato.FormatoEjecucion.ENC_HU;
import static mx.gob.imss.mssice.envios.formato.FormatoEjecucion.ENC_ID;
import static mx.gob.imss.mssice.envios.formato.FormatoEjecucion.FILA_INICIO;
import static mx.gob.imss.mssice.envios.formato.FormatoEjecucion.HOJA_CRITERIOS;
import static mx.gob.imss.mssice.envios.formato.FormatoEjecucion.HOJA_DETALLE;
import static mx.gob.imss.mssice.envios.formato.FormatoEjecucion.HOJA_RESUMEN;
import static mx.gob.imss.mssice.envios.formato.FormatoEjecucion.HOJA_SGMP;
import static mx.gob.imss.mssice.envios.formato.FormatoEjecucion.MAX_TEXTO;
import static mx.gob.imss.mssice.envios.formato.FormatoEjecucion.RESULTADOS;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import mx.gob.imss.mssice.envios.correo.Avance;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationConstraint;
import org.apache.poi.ss.usermodel.DataValidationConstraint.OperatorType;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Arma el «Formato de ejecución de CP» (generar de formato_excel.py de la 4.13): los criterios de aceptación, la hoja «Resumen por HU»
 * con la tabla de ejecución guardada y la hoja «Casos de prueba» vacía, con las mismas validaciones de Excel. Los textos son los de la 4.13.
 */
public final class GeneradorFormato {

    static final int FILAS_FORMATO = 200;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    // hoja, columna, obligatorio, tipo, regla, ejemplo
    static final List<String[]> CRITERIOS = List.of(
            new String[]{HOJA_RESUMEN, ENC_HU, "Sí", "Texto", "De 1 a 150 caracteres. No se puede repetir en otra fila.", "Agendar cita (Sprint 2)"},
            new String[]{HOJA_RESUMEN, "Total CP", "Sí", "Número entero", "Mayor que 0. Es el total de casos de prueba de la HU.", "40"},
            new String[]{HOJA_RESUMEN, "Exitosos", "Sí", "Número entero", "0 o más. Exitosos + Fallidos no puede ser mayor que Total CP.", "30"},
            new String[]{HOJA_RESUMEN, "Fallidos", "Sí", "Número entero", "0 o más. Exitosos + Fallidos no puede ser mayor que Total CP.", "4"},
            new String[]{HOJA_RESUMEN, "Pendientes", "No", "Número entero", "Si se deja vacío se calcula como Total − Exitosos − Fallidos. Si se captura, "
                    + "Exitosos + Fallidos + Pendientes debe ser igual a Total CP.", "6"},
            new String[]{HOJA_RESUMEN, "% Ejecución", "—", "Fórmula", "Se calcula sola: (Exitosos + Fallidos) ÷ Total CP. No se captura.", "85%"},
            new String[]{HOJA_RESUMEN, "Observaciones", "No", "Texto", "Hasta " + MAX_TEXTO + " caracteres.", "Issues abiertos"},
            new String[]{HOJA_DETALLE, ENC_ID, "Sí", "Texto", "Único en toda la hoja.", "CP-001"},
            new String[]{HOJA_DETALLE, ENC_HU, "Sí", "Texto", "A qué HU pertenece el caso. Los casos con el mismo nombre se suman en una fila del resumen.", "Agendar cita"},
            new String[]{HOJA_DETALLE, "Nombre del caso de prueba", "Sí", "Texto", "De 1 a 200 caracteres.", "Agendar cita en horario matutino"},
            new String[]{HOJA_DETALLE, "Criterio de aceptación", "Sí", "Texto", "Qué debe pasar para que el caso se considere aprobado.",
                    "La cita se guarda y se envía la confirmación al correo"},
            new String[]{HOJA_DETALLE, "Resultado", "Sí", "Lista", "Uno de: " + String.join(", ", RESULTADOS) + ". «No aplica» no cuenta en el total.", "Exitoso"},
            new String[]{HOJA_DETALLE, "Observaciones", "No", "Texto", "Hasta " + MAX_TEXTO + " caracteres.", "Falla en el mensaje"},
            new String[]{HOJA_SGMP, "Caso de prueba", "Sí", "Texto",
                    "Empieza con el ID del caso (CP001-…, CP 12 –…). La celda puede estar combinada en varias filas "
                            + "(una por paso); el caso termina donde empieza el siguiente. Un ID sin descripción ni estatus "
                            + "(ej. «CP033-») cuenta como CP identificado por diseñar: no entra en la ejecución pero baja el % de Diseño.",
                    "CP001-Verificar que permita visualizar la solicitud"},
            new String[]{HOJA_SGMP, "Estatus", "Sí", "Lista",
                    "Uno de: Exitoso, Fallido, Pendiente, No aplica (sin importar mayúsculas, acentos o punto final). "
                            + "Vacío o «[Selecciona]» cuenta como Pendiente. Si el caso tiene estatus por paso: algún Fallido → Fallido; "
                            + "si no, algún Pendiente → Pendiente; si todos son No aplica → No aplica; si no, Exitoso. "
                            + "«No aplica» no cuenta en el Total CP.", "Exitoso"},
            new String[]{HOJA_SGMP, "Observaciones", "No", "Texto",
                    "Si contiene la HU (HU001, HU 10, HU010 BIS) el caso se agrupa en esa HU; si no, va a «Sin HU».", "HU001"},
            new String[]{HOJA_SGMP, "Encabezados", "Sí", "Texto",
                    "En las primeras 15 filas de la hoja debe estar la fila con «Caso de prueba» y «Estatus». "
                            + "Se leen todas las hojas que la tengan (por ejemplo, una por ciclo); las demás se ignoran.", "—"});

    static final List<String> REGLAS_GENERALES = List.of(
            "También puedes cargar directamente el formato institucional «SGMP_PC_DA_DisEjePbaQA» "
                    + "(Diseño y Ejecución de Pruebas): ver las reglas de la sección «Formato SGMP».",
            "Llena la hoja «Resumen por HU» o la hoja «Casos de prueba» (si llenas las dos, manda «Casos de prueba»).",
            "No cambies los nombres de las hojas ni de los encabezados (fila 3).",
            "Empieza a capturar en la fila 4; las filas vacías se ignoran.",
            "Si alguna fila no cumple los criterios, el archivo completo se rechaza y el sistema te dice qué fila "
                    + "y qué columna corregir; no se guarda nada a medias.",
            "Al cargarlo, la tabla «Ejecución de casos de prueba» del estatus se reemplaza con lo del archivo.",
            "Guarda el archivo como .xlsx (Libro de Excel).");

    private GeneradorFormato() {
    }

    /** Libro .xlsx con los criterios y la tabla de ejecución guardada del proyecto. */
    public static byte[] generar(String proyecto, String titulo, List<Avance.Fila> filas, LocalDateTime ahora) {
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Estilos e = new Estilos(libro);
            String sufijo = titulo == null || titulo.isBlank() ? "" : " · " + titulo;
            criterios(libro, e, "Proyecto: " + proyecto + sufijo + " · descargado " + FECHA.format(ahora));
            resumen(libro, e, "Ejecución de casos de prueba · " + proyecto + sufijo, filas);
            detalle(libro, e);
            libro.setActiveSheet(1);
            libro.setSelectedTab(1);
            libro.setForceFormulaRecalculation(true);
            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static void criterios(XSSFWorkbook libro, Estilos e, String subtitulo) {
        Sheet h = libro.createSheet(HOJA_CRITERIOS);
        anchos(h, 18, 30, 12, 14, 62, 30);
        texto(h, 0, 0, "Formato de ejecución de casos de prueba · criterios de aceptación", e.titulo);
        texto(h, 1, 0, subtitulo, e.subtitulo);
        texto(h, 3, 0, "Cómo se llena", e.titulo);
        int n = 4;
        for (String regla : REGLAS_GENERALES) {
            texto(h, n, 0, (n - 3) + ". " + regla, e.texto);
            h.addMergedRegion(new CellRangeAddress(n, n, 0, 5));
            n++;
        }
        n++;
        texto(h, n++, 0, "Criterios por columna", e.titulo);
        String[] enc = {"Hoja", "Columna", "Obligatorio", "Tipo", "Criterio de aceptación", "Ejemplo"};
        for (int i = 0; i < enc.length; i++) texto(h, n, i, enc[i], e.encabezado);
        n++;
        for (String[] fila : CRITERIOS) {
            for (int i = 0; i < fila.length; i++) texto(h, n, i, fila[i], e.texto);
            n++;
        }
        for (int r : new int[]{0, 1, 3}) h.addMergedRegion(new CellRangeAddress(r, r, 0, 5));
    }

    private static void resumen(XSSFWorkbook libro, Estilos e, String tituloHoja, List<Avance.Fila> filas) {
        Sheet h = libro.createSheet(HOJA_RESUMEN);
        anchos(h, 42, 11, 11, 11, 12, 12, 46);
        int ini = FILA_INICIO; // número de fila de Excel (base 1)
        int fin = FILA_INICIO + FILAS_FORMATO - 1;
        texto(h, 0, 0, tituloHoja, e.titulo);
        h.addMergedRegion(new CellRangeAddress(0, 0, 0, 6));
        texto(h, 1, 0, "Total", e.total);
        formula(h, 1, 1, "SUM(B" + ini + ":B" + fin + ")", e.total);
        formula(h, 1, 2, "SUM(C" + ini + ":C" + fin + ")", e.total);
        formula(h, 1, 3, "SUM(D" + ini + ":D" + fin + ")", e.total);
        formula(h, 1, 4, "B2-C2-D2", e.total);
        formula(h, 1, 5, "IF(B2=0,0,(C2+D2)/B2)", e.totalPct);
        String[] enc = {ENC_HU, "Total CP", "Exitosos", "Fallidos", "Pendientes", "% Ejecución", "Observaciones"};
        Row r3 = h.createRow(2);
        r3.setHeightInPoints(30);
        for (int i = 0; i < enc.length; i++) texto(h, 2, i, enc[i], e.encabezado);
        for (int k = 0; k < FILAS_FORMATO; k++) {
            int num = ini + k;
            int idx = num - 1;
            Avance.Fila f = k < filas.size() ? filas.get(k) : null;
            texto(h, idx, 0, f == null || f.nombre().isEmpty() ? null : f.nombre(), e.entrada);
            numero(h, idx, 1, f == null ? null : f.total(), e.numero);
            numero(h, idx, 2, f == null ? null : f.exitosos(), e.numero);
            numero(h, idx, 3, f == null ? null : f.fallidos(), e.numero);
            numero(h, idx, 4, f == null ? null : f.pendientes(), e.numero);
            formula(h, idx, 5, "IF(OR(B" + num + "=\"\",B" + num + "=0),\"\",(C" + num + "+D" + num + ")/B" + num + ")", e.pct);
            texto(h, idx, 6, f == null || f.obs().isEmpty() ? null : f.obs(), e.entrada);
        }
        h.createFreezePane(0, ini - 1);
        DataValidationHelper dv = h.getDataValidationHelper();
        validar(h, dv, 0, dv.createTextLengthConstraint(OperatorType.BETWEEN, "1", "150"), "HU / CU / Módulo",
                "Escribe de 1 a 150 caracteres.", "Nombre de la HU, CU, módulo o funcionalidad.");
        validar(h, dv, 1, dv.createIntegerConstraint(OperatorType.BETWEEN, "1", "100000"), "Total CP",
                "Debe ser un número entero mayor que 0.", "Total de casos de prueba de la HU.");
        validar(h, dv, 2, dv.createCustomConstraint("AND(ISNUMBER(C" + ini + "),C" + ini + ">=0,INT(C" + ini + ")=C" + ini + ",C" + ini
                        + "+N(D" + ini + ")<=B" + ini + ")"), "Exitosos",
                "Entero de 0 o más; Exitosos + Fallidos no puede ser mayor que Total CP.", "Casos ejecutados con resultado exitoso.");
        validar(h, dv, 3, dv.createCustomConstraint("AND(ISNUMBER(D" + ini + "),D" + ini + ">=0,INT(D" + ini + ")=D" + ini + ",N(C" + ini
                        + ")+D" + ini + "<=B" + ini + ")"), "Fallidos",
                "Entero de 0 o más; Exitosos + Fallidos no puede ser mayor que Total CP.", "Casos ejecutados con resultado fallido.");
        validar(h, dv, 4, dv.createCustomConstraint("AND(ISNUMBER(E" + ini + "),INT(E" + ini + ")=E" + ini + ",N(C" + ini + ")+N(D" + ini
                        + ")+E" + ini + "=B" + ini + ")"), "Pendientes",
                "Exitosos + Fallidos + Pendientes debe ser igual a Total CP. Déjalo vacío para que se calcule solo.",
                "Opcional: vacío = Total − Exitosos − Fallidos.");
        validar(h, dv, 6, dv.createTextLengthConstraint(OperatorType.LESS_OR_EQUAL, String.valueOf(MAX_TEXTO), null), "Observaciones",
                "Máximo " + MAX_TEXTO + " caracteres.", "Opcional.");
        validar(h, dv, 5, dv.createCustomConstraint("FALSE"), "% Ejecución", "Esta columna se calcula sola; no la captures.", "Se calcula sola.");
    }

    private static void detalle(XSSFWorkbook libro, Estilos e) {
        Sheet h = libro.createSheet(HOJA_DETALLE);
        anchos(h, 14, 34, 40, 48, 14, 40);
        texto(h, 0, 0, "Casos de prueba (opcional): una fila por caso; el resumen por HU se calcula solo", e.titulo);
        texto(h, 1, 0, "Resultado: " + String.join(" · ", RESULTADOS) + ". «No aplica» no cuenta en el total.", e.subtitulo);
        h.addMergedRegion(new CellRangeAddress(0, 0, 0, 5));
        h.addMergedRegion(new CellRangeAddress(1, 1, 0, 5));
        String[] enc = {ENC_ID, ENC_HU, "Nombre del caso de prueba", "Criterio de aceptación", "Resultado", "Observaciones"};
        h.createRow(2).setHeightInPoints(30);
        for (int i = 0; i < enc.length; i++) texto(h, 2, i, enc[i], e.encabezado);
        for (int k = 0; k < FILAS_FORMATO; k++)
            for (int i = 0; i < enc.length; i++) texto(h, FILA_INICIO - 1 + k, i, null, e.entrada);
        h.createFreezePane(0, FILA_INICIO - 1);
        DataValidationHelper dv = h.getDataValidationHelper();
        validar(h, dv, 0, dv.createTextLengthConstraint(OperatorType.BETWEEN, "1", "40"), ENC_ID,
                "De 1 a 40 caracteres; no se puede repetir.", "Ej. CP-001");
        validar(h, dv, 2, dv.createTextLengthConstraint(OperatorType.BETWEEN, "1", "200"), "Nombre del caso",
                "De 1 a 200 caracteres.", "Qué se prueba.");
        validar(h, dv, 4, dv.createExplicitListConstraint(RESULTADOS.toArray(String[]::new)), "Resultado",
                "Elige un valor de la lista.", "Exitoso, Fallido, Pendiente o No aplica.");
        validar(h, dv, 5, dv.createTextLengthConstraint(OperatorType.LESS_OR_EQUAL, String.valueOf(MAX_TEXTO), null), "Observaciones",
                "Máximo " + MAX_TEXTO + " caracteres.", "Opcional.");
    }

    // ---------------------------------------------------------------- celdas

    private static Cell celda(Sheet h, int fila, int col, CellStyle estilo) {
        Row r = h.getRow(fila) != null ? h.getRow(fila) : h.createRow(fila);
        Cell c = r.createCell(col);
        if (estilo != null) c.setCellStyle(estilo);
        return c;
    }

    private static void texto(Sheet h, int fila, int col, String valor, CellStyle estilo) {
        Cell c = celda(h, fila, col, estilo);
        if (valor != null) c.setCellValue(valor);
    }

    private static void numero(Sheet h, int fila, int col, Integer valor, CellStyle estilo) {
        Cell c = celda(h, fila, col, estilo);
        if (valor != null) c.setCellValue(valor);
    }

    private static void formula(Sheet h, int fila, int col, String f, CellStyle estilo) {
        celda(h, fila, col, estilo).setCellFormula(f);
    }

    private static void anchos(Sheet h, int... anchos) {
        for (int i = 0; i < anchos.length; i++) h.setColumnWidth(i, anchos[i] * 256);
    }

    private static void validar(Sheet h, DataValidationHelper dv, int col, DataValidationConstraint regla, String titulo, String error, String aviso) {
        DataValidation v = dv.createValidation(regla, new CellRangeAddressList(FILA_INICIO - 1, FILA_INICIO + FILAS_FORMATO - 2, col, col));
        v.setEmptyCellAllowed(true);
        v.setShowErrorBox(true);
        v.setShowPromptBox(true);
        v.createErrorBox(titulo, error);
        v.createPromptBox(titulo, aviso);
        h.addValidationData(v);
    }

    /** Los estilos del libro de la 4.13: encabezado azul marino, celdas de captura con borde y desbloqueadas, totales en verde. */
    private static final class Estilos {
        final XSSFCellStyle titulo;
        final XSSFCellStyle subtitulo;
        final XSSFCellStyle encabezado;
        final XSSFCellStyle entrada;
        final XSSFCellStyle numero;
        final XSSFCellStyle pct;
        final XSSFCellStyle total;
        final XSSFCellStyle totalPct;
        final XSSFCellStyle texto;

        Estilos(XSSFWorkbook libro) {
            short porcentaje = libro.createDataFormat().getFormat("0%");
            XSSFFont fTitulo = fuente(libro, 14, true, false, "FF006657");
            XSSFFont fEnc = fuente(libro, 11, true, false, "FFFFFFFF");
            XSSFFont fNegrita = fuente(libro, 11, true, false, null);
            XSSFFont fSub = fuente(libro, 10, false, true, "FF5F6866");

            titulo = libro.createCellStyle();
            titulo.setFont(fTitulo);
            subtitulo = libro.createCellStyle();
            subtitulo.setFont(fSub);
            subtitulo.setWrapText(true);
            subtitulo.setVerticalAlignment(VerticalAlignment.TOP);
            encabezado = conBorde(libro);
            encabezado.setFont(fEnc);
            relleno(encabezado, "FF002060");
            encabezado.setAlignment(HorizontalAlignment.CENTER);
            encabezado.setVerticalAlignment(VerticalAlignment.CENTER);
            encabezado.setWrapText(true);
            entrada = conBorde(libro);
            entrada.setVerticalAlignment(VerticalAlignment.TOP);
            entrada.setWrapText(true);
            entrada.setLocked(false);
            numero = conBorde(libro);
            numero.setDataFormat((short) 1);
            numero.setAlignment(HorizontalAlignment.CENTER);
            numero.setVerticalAlignment(VerticalAlignment.TOP);
            numero.setLocked(false);
            pct = conBorde(libro);
            relleno(pct, "FFF2F2F2");
            pct.setDataFormat(porcentaje);
            pct.setAlignment(HorizontalAlignment.CENTER);
            total = conBorde(libro);
            total.setFont(fNegrita);
            relleno(total, "FFE6F2EE");
            total.setAlignment(HorizontalAlignment.CENTER);
            totalPct = conBorde(libro);
            totalPct.cloneStyleFrom(total);
            totalPct.setDataFormat(porcentaje);
            texto = conBorde(libro);
            texto.setVerticalAlignment(VerticalAlignment.TOP);
            texto.setWrapText(true);
        }

        private static XSSFFont fuente(XSSFWorkbook libro, int puntos, boolean negrita, boolean cursiva, String argb) {
            XSSFFont f = libro.createFont();
            f.setFontName("Calibri");
            f.setFontHeightInPoints((short) puntos);
            f.setBold(negrita);
            f.setItalic(cursiva);
            if (argb != null) f.setColor(color(argb));
            return f;
        }

        private static XSSFCellStyle conBorde(XSSFWorkbook libro) {
            XSSFCellStyle s = libro.createCellStyle();
            XSSFColor gris = color("FFBFBFBF");
            s.setBorderLeft(BorderStyle.THIN);
            s.setBorderRight(BorderStyle.THIN);
            s.setBorderTop(BorderStyle.THIN);
            s.setBorderBottom(BorderStyle.THIN);
            s.setLeftBorderColor(gris);
            s.setRightBorderColor(gris);
            s.setTopBorderColor(gris);
            s.setBottomBorderColor(gris);
            return s;
        }

        private static void relleno(XSSFCellStyle s, String argb) {
            s.setFillForegroundColor(color(argb));
            s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }

        private static XSSFColor color(String argb) {
            byte[] b = new byte[4];
            for (int i = 0; i < 4; i++) b[i] = (byte) Integer.parseInt(argb.substring(i * 2, i * 2 + 2), 16);
            return new XSSFColor(b, null);
        }
    }
}
