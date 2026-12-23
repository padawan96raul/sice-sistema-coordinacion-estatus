package mx.gob.imss.mssice.envios.formato;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import mx.gob.imss.mssice.envios.correo.Avance.Fila;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

/**
 * Lectura del formato de ejecución contra formato_excel.leer de la 4.13: los libros de LibrosPrueba se pasaron por la 4.13 y lo
 * esperado aquí es su salida. Única diferencia: al repetir una celda numérica la 4.13 mostraba el texto crudo del XML («0.0»).
 */
class FormatoEjecucionTest {

    private static FormatoEjecucion.Carga leer(byte[] libro) {
        return FormatoEjecucion.leer("formato.xlsx", libro);
    }

    private static List<String> errores(byte[] libro) {
        try {
            leer(libro);
        } catch (ErrorFormato e) {
            return e.getErrores();
        }
        throw new AssertionError("Se esperaba ErrorFormato");
    }

    @Test
    void resumenPorHuComoLa413() {
        FormatoEjecucion.Carga c = leer(LibrosPrueba.resumenValido());
        assertThat(c.filas()).containsExactly(
                new Fila("Agendar cita (Sprint 2)", 40, 30, 4, null, "Issues abiertos"),
                new Fila("Consultar historial", 1200, 1000, 150, 50, ""),
                new Fila("Alta de usuario", 10, 0, 0, null, "Sin ejecutar"));
        assertThat(c.identificados()).isNull();
        assertThat(c.origen()).isEqualTo("3 fila(s) de la hoja «Resumen por HU»");
    }

    @Test
    void resumenRechazaTodoYDiceFilaYColumna() {
        String h = "«Resumen por HU» fila ";
        assertThat(errores(LibrosPrueba.resumenConErrores())).containsExactly(
                h + "4, Total CP: «0» debe ser un número entero mayor que 0.",
                h + "4, Exitosos + Fallidos: suman 1 y no pueden ser más que Total CP (0).",
                h + "5, HU / CU / Módulo: «hu  UNO» está repetido (también en la fila 4).",
                h + "5, Exitosos: «2.5» debe ser un número entero de 0 o más.",
                h + "5, Fallidos: «abc» debe ser un número entero de 0 o más.",
                h + "5, Pendientes: «-1» debe ser un número entero de 0 o más (o déjalo vacío).",
                h + "6, HU / CU / Módulo: es obligatorio.",
                h + "6, Exitosos + Fallidos: suman 6 y no pueden ser más que Total CP (5).",
                h + "7, Pendientes: Exitosos + Fallidos + Pendientes = 9, debe ser igual a Total CP (10).",
                h + "8, Total CP: es obligatorio.",
                h + "8, Exitosos: es obligatorio.",
                h + "8, Fallidos: es obligatorio.",
                h + "8, Observaciones: tiene más de 500 caracteres.");
    }

    @Test
    void casosDePruebaMandaSobreElResumen() {
        FormatoEjecucion.Carga c = leer(LibrosPrueba.detalleValido());
        assertThat(c.filas()).containsExactly(
                new Fila("Agendar cita", 3, 1, 2, 0, "Fallidos: CP-002, CP-003"),
                new Fila("Cancelar cita", 2, 1, 0, 1, ""));
        assertThat(c.origen()).isEqualTo("7 casos de prueba de la hoja «Casos de prueba»");
        String h = "«Casos de prueba» fila ";
        assertThat(errores(LibrosPrueba.detalleConErrores())).containsExactly(
                h + "3, ID del caso: «cp-1» está repetido (también en la fila 2).",
                h + "3, HU / CU / Módulo: es obligatorio.",
                h + "3, Nombre del caso: es obligatorio.",
                h + "3, Criterio de aceptación: es obligatorio.",
                h + "3, Resultado: «Quizá» no es válido; usa Exitoso, Fallido, Pendiente, No aplica.",
                h + "4, ID del caso: es obligatorio.",
                h + "4, Nombre del caso: tiene más de 200 caracteres.",
                h + "4, Resultado: «vacío» no es válido; usa Exitoso, Fallido, Pendiente, No aplica.",
                h + "4, Observaciones: tiene más de 500 caracteres.");
    }

    @Test
    void formatoSgmpAgrupaPorHuYCuentaLosIdentificados() {
        FormatoEjecucion.Carga c = leer(LibrosPrueba.sgmpValido());
        assertThat(c.filas()).containsExactly(
                new Fila("HU001", 3, 2, 0, 1, "Pendientes: CP03; No aplica: 1"),
                new Fila("HU003", 1, 1, 0, 0, ""),
                new Fila("HU010 BIS", 1, 0, 1, 0, "Fallidos: CP2"),
                new Fila("Sin HU", 1, 0, 0, 1, "Pendientes: CP006"));
        assertThat(c.identificados()).isEqualTo(7);
        assertThat(c.origen()).isEqualTo("8 casos de prueba del formato SGMP de Diseño y Ejecución (Ciclo 2, Sprint 3 · Ciclo 1); "
                + "1 ID sin descripción ni estatus cuentan como identificados por diseñar");
        assertThat(errores(LibrosPrueba.sgmpConErrores())).containsExactly(
                "«Ciclo 1» fila 2, Caso de prueba: «Verificar sin ID» debe empezar con el ID del caso (CP001-…).",
                "«Ciclo 1» fila 3, Estatus: «Talvez» no es válido; usa Exitoso, Fallido, Pendiente, No aplica.",
                "«Ciclo 1» fila 4, Caso de prueba: «CP001» está repetido en la hoja (también en la fila 3).");
        assertThat(errores(LibrosPrueba.sgmpSoloNoAplica())).containsExactly("Todos los casos están como «No aplica»; no hay nada que cargar.");
        assertThat(errores(LibrosPrueba.variasHojasSinFormato())).containsExactly(
                "No encontré la hoja «Resumen por HU». Descarga el formato del sistema y captura ahí la información.");
    }

    @Test
    void leeElFormatoQueDescargabaLa413YElQueGeneraElMicro() throws Exception {
        byte[] de413 = Objects.requireNonNull(getClass().getResourceAsStream("/formato/formato-4.13.xlsx")).readAllBytes();
        List<Fila> filas = List.of(new Fila("Agendar cita", 40, 30, 4, null, "Issues abiertos"), new Fila("Consultar", 12, 2, 0, 10, ""));
        assertThat(leer(de413).filas()).isEqualTo(filas);
        byte[] nuevo = GeneradorFormato.generar("Proyecto (demo)", "Sprint 3", filas, LocalDateTime.of(2026, 12, 21, 10, 0));
        assertThat(leer(nuevo).filas()).isEqualTo(filas);
        assertThat(errores(GeneradorFormato.generar("P", "", List.of(), LocalDateTime.of(2026, 12, 21, 10, 0)))).containsExactly(
                "El archivo no tiene filas capturadas en «Resumen por HU» ni en «Casos de prueba».");
    }

    @Test
    void elFormatoGeneradoTraeLasHojasLasValidacionesYLosDatos() throws Exception {
        byte[] b = GeneradorFormato.generar("Proyecto (demo)", "Sprint 3", List.of(new Fila("Agendar cita", 40, 30, 4, null, "")),
                LocalDateTime.of(2026, 12, 21, 10, 5));
        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(b))) {
            assertThat(List.of(libro.getSheetName(0), libro.getSheetName(1), libro.getSheetName(2)))
                    .containsExactly("Criterios de aceptación", "Resumen por HU", "Casos de prueba");
            assertThat(libro.getActiveSheetIndex()).isEqualTo(1);
            assertThat(libro.getSheetAt(0).getRow(1).getCell(0).getStringCellValue())
                    .isEqualTo("Proyecto: Proyecto (demo) · Sprint 3 · descargado 21/12/2026 10:05");
            XSSFSheet resumen = libro.getSheetAt(1);
            assertThat(resumen.getDataValidations()).hasSize(7);
            assertThat(resumen.getRow(3).getCell(1).getNumericCellValue()).isEqualTo(40);
            assertThat(resumen.getRow(3).getCell(4).getStringCellValue()).isEmpty();
            assertThat(resumen.getRow(3).getCell(5).getCellFormula()).isEqualTo("IF(OR(B4=\"\",B4=0),\"\",(C4+D4)/B4)");
            assertThat(resumen.getRow(1).getCell(5).getCellFormula()).isEqualTo("IF(B2=0,0,(C2+D2)/B2)");
            assertThat(resumen.getLastRowNum()).isEqualTo(202);
            assertThat(libro.getSheetAt(2).getDataValidations()).hasSize(4)
                    .anySatisfy(v -> assertThat(v.getValidationConstraint().getExplicitListValues())
                            .containsExactly("Exitoso", "Fallido", "Pendiente", "No aplica"));
        }
    }

    @Test
    void aceptaCsvYRechazaXlsArchivosRotosYDemasiadasFilas() {
        String csv = "HU / CU / Módulo / Funcionalidad;Total CP;Exitosos;Fallidos;Pendientes;% Ejecución;Observaciones\n"
                + "Agendar;10;5;1;;;\"con; punto y coma\"\n";
        FormatoEjecucion.Carga c = FormatoEjecucion.leer("ejecucion.csv", csv.getBytes(StandardCharsets.UTF_8));
        assertThat(c.filas()).containsExactly(new Fila("Agendar", 10, 5, 1, null, "con; punto y coma"));

        assertThatThrownBy(() -> FormatoEjecucion.leer("viejo.xls", new byte[]{1, 2})).isInstanceOf(ErrorFormato.class)
                .hasMessageContaining(".xls (Excel 97-2003)");
        assertThatThrownBy(() -> FormatoEjecucion.leer("roto.xlsx", "PKno es zip".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(ErrorFormato.class).hasMessageContaining("no es un Excel .xlsx válido");

        StringBuilder grande = new StringBuilder("HU / CU / Módulo / Funcionalidad,Total CP,Exitosos,Fallidos\n");
        for (int i = 0; i < 301; i++) grande.append("HU ").append(i).append(",1,1,0\n");
        assertThatThrownBy(() -> FormatoEjecucion.leer("grande.csv", grande.toString().getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(ErrorFormato.class).hasMessage("El archivo da 301 filas para la tabla de ejecución; el máximo es 300.");
    }

    @Test
    void conteosFueraDeRangoYObservacionesLargasDelSgmp() {
        String csv = "HU / CU / Módulo / Funcionalidad,Total CP,Exitosos,Fallidos\nHU,100001,0,0\n";
        assertThat(errores(csv.getBytes(StandardCharsets.UTF_8), "x.csv"))
                .containsExactly("«Resumen por HU» fila 2, Total CP: «100001» no puede ser mayor que 100000.");

        // 300 casos fallidos de una HU: la lista de IDs pasa de 1000 caracteres y se corta para que el avance se pueda guardar.
        List<Object[]> filas = new ArrayList<>();
        filas.add(LibrosPrueba.f("Caso de prueba", "Estatus", "Observaciones"));
        for (int i = 1; i <= 300; i++) filas.add(LibrosPrueba.f("CP" + i + " caso", "Fallido", "HU7"));
        Fila f = leer(LibrosPrueba.libro(java.util.Map.of("Ciclo", filas), java.util.Map.of())).filas().get(0);
        assertThat(f.nombre()).isEqualTo("HU007");
        assertThat(f.fallidos()).isEqualTo(300);
        assertThat(f.obs()).hasSize(1000).startsWith("Fallidos: CP1, CP2").endsWith("…");
    }

    private static List<String> errores(byte[] datos, String nombre) {
        try {
            FormatoEjecucion.leer(nombre, datos);
        } catch (ErrorFormato e) {
            return e.getErrores();
        }
        throw new AssertionError("Se esperaba ErrorFormato");
    }
}
