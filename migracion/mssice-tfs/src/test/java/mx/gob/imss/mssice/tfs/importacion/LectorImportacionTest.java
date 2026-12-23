package mx.gob.imss.mssice.tfs.importacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

/** Casos tomados del comportamiento de importacion.py de la 4.13. Datos ficticios. */
class LectorImportacionTest {

    private static final ZoneId MX = ZoneId.of("America/Mexico_City");
    private final LectorImportacion lector = new LectorImportacion(MX);

    @Test
    void csvConEncabezadosEnEspanolYAcentos() {
        String csv = "Título;Estado;Asignado a;Ruta de área;ID\n"
                + "\"No guarda; al salir\";Activo;Luis (demo) <EJEMPLO\\luis.demo>;Proy\\Login;101\n"
                + "Botón sin texto;Cerrado;;Proy\\Alta;102\n";
        ResultadoImportacion r = lector.importarArchivo("hallazgos.csv", csv.getBytes(StandardCharsets.UTF_8),
                "https://tfs.ejemplo.mx/tfs/Col", "Proy");

        assertThat(r.elementos()).hasSize(2);
        ElementoTfs h = r.elementos().get(0);
        assertThat(h.numItem()).isEqualTo(101);
        assertThat(h.titulo()).isEqualTo("No guarda; al salir");
        assertThat(h.asignado()).isEqualTo("Luis (demo)");
        assertThat(h.areaCorta()).isEqualTo("Login");
        assertThat(h.url()).isEqualTo("https://tfs.ejemplo.mx/tfs/Col/Proy/_workitems/edit/101");
        assertThat(r.columnas()).containsEntry("titulo", "Título").containsEntry("tfs_id", "ID");
        assertThat(r.filaEncabezado()).isEqualTo(1);
    }

    @Test
    void textoPegadoDeTfsConDEnLugarDeIdInfiereLaColumna() {
        String pegado = "D\tTitle\tState\n11369\t[Error al guardar (demo)](http://tfs.ejemplo.mx/x?id=11369)\tNew\n11370\tOtro (demo)\tActive";
        List<ElementoTfs> items = lector.importarTexto(pegado, "", "").elementos();

        assertThat(items).extracting(ElementoTfs::numItem).containsExactly(11369, 11370);
        assertThat(items.get(0).titulo()).isEqualTo("Error al guardar (demo)");
        assertThat(items.get(0).url()).isEqualTo("http://tfs.ejemplo.mx/x?id=11369");
    }

    @Test
    void enlaceMarkdownEnElId() {
        String pegado = "ID\tTitle\n[42](http://tfs.ejemplo.mx/Col/_workitems/edit/42)\tUno (demo)";
        ElementoTfs e = lector.importarTexto(pegado, "", "").elementos().get(0);
        assertThat(e.numItem()).isEqualTo(42);
        assertThat(e.url()).isEqualTo("http://tfs.ejemplo.mx/Col/_workitems/edit/42");
    }

    @Test
    void xlsxConIdNumericoYFechaComoSerieDeExcel() throws Exception {
        byte[] xlsx;
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet("Casos");
            hoja.createRow(0).createCell(0).setCellValue("Matriz de casos (demo)"); // título antes del encabezado
            Row enc = hoja.createRow(2);
            enc.createCell(0).setCellValue("ID CP");
            enc.createCell(1).setCellValue("Nombre del caso");
            enc.createCell(2).setCellValue("Estado");
            enc.createCell(3).setCellValue("Fecha de creación");
            Row d = hoja.createRow(3);
            d.createCell(0).setCellValue(7);
            d.createCell(1).setCellValue("Alta de proyecto (demo)");
            d.createCell(2).setCellValue("Diseñado");
            d.createCell(3).setCellValue(46000.5); // 9/12/2025 12:00
            libro.write(salida);
            xlsx = salida.toByteArray();
        }
        ResultadoImportacion r = lector.importarArchivo("matriz.xlsx", xlsx, "", "");

        assertThat(r.hoja()).isEqualTo("Casos");
        assertThat(r.filaEncabezado()).isEqualTo(3);
        ElementoTfs c = r.elementos().get(0);
        assertThat(c.numItem()).isEqualTo(7);
        assertThat(c.estado()).isEqualTo("Diseñado");
        assertThat(c.creado()).isEqualTo(LocalDateTime.of(2025, 12, 9, 12, 0).atZone(MX).toInstant());
    }

    @Test
    void csvGuardadoPorExcelEnWindows1252() {
        byte[] datos = "Título,Estado\nSesión (demo),Nuevo\n".getBytes(Charset.forName("windows-1252"));
        assertThat(lector.importarArchivo("h.csv", datos, "", "").elementos().get(0).titulo()).isEqualTo("Sesión (demo)");
    }

    @Test
    void renglonSinIdNumericoQuedaSinNumero() {
        List<ElementoTfs> items = lector.importarTexto("ID,Title\nCP-01,Uno (demo)\n5,Dos (demo)", "", "").elementos();
        assertThat(items).extracting(ElementoTfs::numItem).containsExactly(null, 5);
        assertThat(items.get(0).ref()).isEqualTo("CP-01");
    }

    @Test
    void fechasEnLosFormatosDeTfsEnEspanol() {
        assertThat(lector.fecha("18/12/2026 06:30 p. m."))
                .isEqualTo(LocalDateTime.of(2026, 12, 18, 18, 30).atZone(MX).toInstant());
        assertThat(lector.fecha("2026-12-18T10:00:00.123Z")).isEqualTo(LocalDateTime.of(2026, 12, 18, 10, 0).atZone(MX).toInstant());
        assertThat(lector.fecha("ayer")).isNull();
    }

    @Test
    void mensajesDeLaVersionAnterior() {
        assertThatThrownBy(() -> lector.importarArchivo("viejo.xls", new byte[]{1, 2, 3}, "", ""))
                .isInstanceOf(ErrorImportacion.class).hasMessageContaining(".xls (Excel 97-2003)");
        assertThatThrownBy(() -> lector.importarTexto("Estado,Asignado\nNuevo,Ana", "", ""))
                .isInstanceOf(ErrorImportacion.class).hasMessageContaining("No encontré una columna de título");
        assertThatThrownBy(() -> lector.importarArchivo("roto.xlsx", "PK no es zip".getBytes(), "", ""))
                .isInstanceOf(ErrorImportacion.class).hasMessageContaining("no es un Excel .xlsx válido");
    }
}
