package mx.gob.imss.mssice.tfs.importacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

/** Topes del lector de .xlsx: un libro enorme se rechaza antes de llenar la memoria. Datos ficticios. */
class LectorImportacionTopesTest {

    private interface Llenar {
        void en(XSSFWorkbook libro, Sheet hoja);
    }

    private static byte[] libro(Llenar llenar) throws IOException {
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet("Datos");
            hoja.createRow(0).createCell(0).setCellValue("HU (demo)");
            llenar.en(libro, hoja);
            libro.write(salida);
            return salida.toByteArray();
        }
    }

    @Test
    void datosDespuesDelTopeDeFilas_seRechazan() throws IOException {
        byte[] datos = libro((l, h) -> h.createRow(LectorImportacion.MAX_FILAS_HOJA + 5).createCell(0).setCellValue("dato (demo)"));
        assertThatThrownBy(() -> LectorImportacion.leerXlsx(datos)).isInstanceOf(ErrorImportacion.class)
                .hasMessageContaining("después de la fila " + LectorImportacion.MAX_FILAS_HOJA);
    }

    @Test
    void filasConFormatoYSinDatosDespuesDelTope_seSaltanSinGuardarlas() throws IOException {
        byte[] datos = libro((l, h) -> h.createRow(LectorImportacion.MAX_FILAS_HOJA + 5).createCell(0).setCellStyle(l.createCellStyle()));
        Map<String, List<List<String>>> hojas = LectorImportacion.leerXlsx(datos);
        assertThat(hojas.get("Datos")).hasSize(1);
        assertThat(hojas.get("Datos").get(0)).containsExactly("HU (demo)");
    }

    @Test
    void columnasDespuesDelTope_noSeLeen() throws IOException {
        byte[] datos = libro((l, h) -> h.getRow(0).createCell(LectorImportacion.MAX_COLUMNAS + 50).setCellValue("lejos (demo)"));
        assertThat(LectorImportacion.leerXlsx(datos).get("Datos").get(0)).hasSize(LectorImportacion.MAX_COLUMNAS);
    }

    @Test
    void unaParteQuePasaDelTopeDescomprimida_daElErrorDelFormato() throws IOException {
        assertThat(ZipSecureFile.getMaxEntrySize()).isLessThanOrEqualTo(LectorImportacion.MAX_PARTE_DESCOMPRIMIDA);
        byte[] datos = libro((l, h) -> {
            for (int i = 1; i < 300; i++) h.createRow(i).createCell(0).setCellValue("Renglón de relleno (demo) " + i);
        });
        long antes = ZipSecureFile.getMaxEntrySize();
        ZipSecureFile.setMaxEntrySize(2_000); // la hoja de arriba descomprimida pasa de 2 KB
        try {
            assertThatThrownBy(() -> LectorImportacion.leerXlsx(datos)).isInstanceOf(ErrorImportacion.class);
        } finally {
            ZipSecureFile.setMaxEntrySize(antes);
        }
    }
}
