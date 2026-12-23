package mx.gob.imss.mssice.envios.formato;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Libros de prueba del formato de ejecución, con datos ficticios. Los mismos bytes se pasaron por formato_excel.leer de la 4.13
 * para obtener lo esperado en FormatoEjecucionTest.
 */
final class LibrosPrueba {

    private LibrosPrueba() {
    }

    /** Una celda: texto, número (Integer/Double) o null; "=…" es fórmula sin valor guardado. */
    static byte[] libro(Map<String, List<Object[]>> hojas, Map<String, List<String>> combinadas) {
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            hojas.forEach((nombre, filas) -> {
                Sheet h = libro.createSheet(nombre);
                for (int i = 0; i < filas.size(); i++) {
                    Object[] fila = filas.get(i);
                    if (fila == null) continue;
                    Row r = h.createRow(i);
                    for (int c = 0; c < fila.length; c++) {
                        Object v = fila[c];
                        if (v == null) continue;
                        if (v instanceof Number n) r.createCell(c).setCellValue(n.doubleValue());
                        else if (v instanceof String s && s.startsWith("=")) r.createCell(c).setCellFormula(s.substring(1));
                        else r.createCell(c).setCellValue(v.toString());
                    }
                }
                for (String rango : combinadas.getOrDefault(nombre, List.of())) h.addMergedRegion(CellRangeAddress.valueOf(rango));
            });
            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Object[] f(Object... celdas) {
        return celdas;
    }

    static final String HU = FormatoEjecucion.ENC_HU;

    /** «Resumen por HU» como lo deja el formato descargado: título, totales con fórmula, encabezados y datos desde la fila 4. */
    static byte[] resumenValido() {
        Map<String, List<Object[]>> h = new LinkedHashMap<>();
        h.put("Resumen por HU", List.of(
                f("Ejecución de casos de prueba · Proyecto (demo)"),
                f("Total", "=SUM(B4:B203)", "=SUM(C4:C203)"),
                f(HU, "Total CP", "Exitosos", "Fallidos", "Pendientes", "% Ejecución", "Observaciones"),
                f("Agendar cita (Sprint 2)", 40, 30, 4, null, "=IF(B4=0,0,(C4+D4)/B4)", "Issues abiertos"),
                f("Consultar historial", "1,200", "1000", 150.0, 50, null, null),
                f(null, null, null, null, null, "=IF(B6=0,0,(C6+D6)/B6)", null),
                f("Total", 5, 5, 0),
                f("Alta de usuario", 10, 0, 0, " ", null, "  Sin ejecutar  ")));
        return libro(h, Map.of());
    }

    static byte[] resumenConErrores() {
        Map<String, List<Object[]>> h = new LinkedHashMap<>();
        h.put("Resumen por HU", List.of(
                f("Título"), f("Total"),
                f(HU, "Total CP", "Exitosos", "Fallidos", "Pendientes", "% Ejecución", "Observaciones"),
                f("HU uno", 0, 1, 0),
                f("hu  UNO", 10, "2.5", "abc", -1),
                f(null, 5, 3, 3),
                f("HU dos", 10, 4, 4, 1),
                f("HU tres", null, null, null, null, null, "x".repeat(501))));
        return libro(h, Map.of());
    }

    /** «Casos de prueba» con su hoja de resumen vacía: manda el detalle. */
    static byte[] detalleValido() {
        Map<String, List<Object[]>> h = new LinkedHashMap<>();
        h.put("Resumen por HU", List.of(f("Título"), f("Total"),
                f(HU, "Total CP", "Exitosos", "Fallidos", "Pendientes", "% Ejecución", "Observaciones")));
        h.put("Casos de prueba", List.of(
                f("Casos de prueba (opcional)"), f("Resultado: …"),
                f("ID del caso", HU, "Nombre del caso de prueba", "Criterio de aceptación", "Resultado", "Observaciones"),
                f("CP-001", "Agendar cita", "Matutino", "Se guarda", "Exitoso"),
                f("CP-002", "Agendar cita", "Vespertino", "Se guarda", "FAILED", "Falla en el mensaje"),
                f("CP-003", "Agendar cita", "Sin horario", "Avisa", "Fallido"),
                f("CP-004", "Cancelar cita", "Cancela", "Se cancela", "bloqueado"),
                f("CP-005", "Cancelar cita", "Reagenda", "Se mueve", "n/a"),
                f("CP-006", "Reportes", "Exporta", "Baja el archivo", "No aplica"),
                f("CP-007", "Cancelar cita", "Notifica", "Llega el correo", "ok")));
        return libro(h, Map.of());
    }

    static byte[] detalleConErrores() {
        Map<String, List<Object[]>> h = new LinkedHashMap<>();
        h.put("Casos de prueba", List.of(
                f("ID del caso", HU, "Nombre del caso de prueba", "Criterio de aceptación", "Resultado", "Observaciones"),
                f("CP-1", "A", "N", "C", "Exitoso"),
                f("cp-1", null, null, null, "Quizá"),
                f(null, "A", "n".repeat(201), "C", null, "o".repeat(501))));
        return libro(h, Map.of());
    }

    /**
     * Formato SGMP con dos ciclos: casos combinados en varias filas (una por paso), estatus por paso, HU en observaciones, un ID
     * reservado sin diseñar, un «No aplica» y estatus escritos de varias formas.
     */
    static byte[] sgmpValido() {
        Map<String, List<Object[]>> h = new LinkedHashMap<>();
        h.put("Portada", List.of(f("SGMP_PC_DA_DisEjePbaQA"), f("Proyecto (demo)")));
        h.put("Ciclo 1", List.of(
                f("Diseño y Ejecución de Pruebas"),
                f("Proyecto", null, "Sprint/Ciclo"),
                f("Demo", null, "Sprint 3 · Ciclo 1"),
                f(),
                f("Caso de prueba", "Paso", "Resultado esperado", "Estatus", "Observaciones"),
                f("CP001- Verificar que permita visualizar la solicitud", "1", "Se ve", "Exitoso", "HU 1"),
                f(null, "2", "Se ve el detalle", "Exitoso."),
                f("CP 2 – Guardar la solicitud", "1", "Guarda", "exitoso", "Ver HU010 BIS"),
                f(null, "2", "Avisa", "Fallido", null),
                f("CP_03: Rechazar", "1", "Rechaza", "[Selecciona]", "HU-1"),
                f("CP004", null, null, null, null),
                f("CP005 Cancelar", "1", "Cancela", "No aplica", "HU1"),
                f("CP006 Sin HU", "1", "x", "Pendiente", "sin dato"),
                f("cp007-Exportar", "1", "Exporta", "NA", "HU002"),
                f(null, "2", "Descarga", "No Aplica", null)));
        h.put("Ciclo 2", List.of(
                f("Caso de prueba", "Estatus", "Observaciones"),
                f("CP001 Regresión", "Exitoso", "HU001"),
                f("CP002 Regresión", "pass", "HU003")));
        return libro(h, Map.of("Ciclo 1", List.of("A6:A7", "A8:A9", "A14:A15")));
    }

    static byte[] sgmpConErrores() {
        Map<String, List<Object[]>> h = new LinkedHashMap<>();
        h.put("Ciclo 1", List.of(
                f("Caso de prueba", "Estatus", "Observaciones"),
                f("Verificar sin ID", "Exitoso"),
                f("CP001 Uno", "Talvez"),
                f("CP-001 Otra vez", "Exitoso")));
        return libro(h, Map.of());
    }

    static byte[] sgmpSoloNoAplica() {
        Map<String, List<Object[]>> h = new LinkedHashMap<>();
        h.put("Ciclo", List.of(f("Caso de prueba", "Estatus"), f("CP1 a", "No aplica"), f("CP2 b", "n/a")));
        return libro(h, Map.of());
    }

    static byte[] variasHojasSinFormato() {
        Map<String, List<Object[]>> h = new LinkedHashMap<>();
        h.put("Hoja1", List.<Object[]>of(f("a", "b")));
        h.put("Hoja2", List.<Object[]>of(f("c")));
        return libro(h, Map.of());
    }
}
