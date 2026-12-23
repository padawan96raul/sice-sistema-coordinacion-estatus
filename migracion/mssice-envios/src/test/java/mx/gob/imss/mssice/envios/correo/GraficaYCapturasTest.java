package mx.gob.imss.mssice.envios.correo;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import mx.gob.imss.mssice.envios.projection.CapturaProjection;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Dona y asignación de hallazgos, capturas del NFS y correo con imágenes (graficas_correo y tfs_imagen de la 4.13). */
class GraficaYCapturasTest {

    private static final Set<String> CERRADOS = Set.of("closed", "cerrado");
    @TempDir Path nfs;

    private static DatosCorreo.Hallazgo h(int id, String estado, String asignado) {
        return new DatosCorreo.Hallazgo(id, "Hallazgo " + id, estado, asignado, "3 - Medium", null);
    }

    private static DatosCorreo datos(List<DatosCorreo.Hallazgo> hallazgos, List<DatosCorreo.Captura> capturas) {
        return new DatosCorreo("Cartillas (demo)", "Equipo", null, "auto", "Estatus {semana}.", null, null, "", "", true, "Ana (demo)",
                "Ana (demo)", List.of(), List.of(), hallazgos, CERRADOS, List.of(), LocalDateTime.of(2026, 12, 18, 9, 30), null, capturas);
    }

    /** PNG mínimo con el ancho dado en su IHDR. */
    private static byte[] png(int ancho) {
        byte[] b = new byte[33];
        byte[] firma = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R'};
        System.arraycopy(firma, 0, b, 0, firma.length);
        b[16] = (byte) (ancho >>> 24); b[17] = (byte) (ancho >>> 16); b[18] = (byte) (ancho >>> 8); b[19] = (byte) ancho;
        return b;
    }

    @Test
    void cuentaPorEstadoYResponsableConLosAbiertosPrimero() {
        GraficaHallazgos g = GraficaHallazgos.de(List.of(h(1, "Closed", "Ana"), h(2, "Active", "Luis"), h(3, "Active", "Ana"),
                h(4, "New", null), h(5, "Closed", "Ana")), CERRADOS);
        assertThat(g.total()).isEqualTo(5);
        assertThat(g.filas().get(g.filas().size() - 1).estado()).isEqualTo("Closed");
        assertThat(g.columnas().get(0).nombre()).isEqualTo("Ana");
        assertThat(g.columnas().get(g.columnas().size() - 1).completo()).isEqualTo("Sin asignar");
        assertThat(g.totales().stream().mapToInt(Integer::intValue).sum()).isEqualTo(5);
        assertThat(g.segmentos()).extracting(GraficaHallazgos.SegmentoEstado::valor).containsExactlyInAnyOrder(2, 2, 1);
        assertThat(g.segmentos()).filteredOn(s -> s.etiqueta().equals("Closed")).first()
                .extracting(GraficaHallazgos.SegmentoEstado::color).isEqualTo(GraficaHallazgos.VERDE);
        assertThat(GraficaHallazgos.de(List.of(), CERRADOS)).isNull();
    }

    @Test
    void masDeSieteResponsablesSeJuntanEnOtros() {
        List<DatosCorreo.Hallazgo> l = new ArrayList<>();
        for (int i = 0; i < 9; i++) l.add(h(i, "Active", "Persona " + i));
        GraficaHallazgos g = GraficaHallazgos.de(l, CERRADOS);
        assertThat(g.columnas()).hasSize(7);
        assertThat(g.columnas().get(6).nombre()).isEqualTo("Otros");
        assertThat(g.totales().get(6)).isEqualTo(3);
    }

    @Test
    void laDonaEsUnPngDelTamanoPedido() {
        byte[] p = DonaPng.dibujar(List.of(new DonaPng.Segmento(3, "#008a17"), new DonaPng.Segmento(1, "#f47230")), "4", 300, 50);
        assertThat(p).startsWith(0x89, 'P', 'N', 'G');
        assertThat(LectorCapturas.ancho(p)).isEqualTo(300);
    }

    @Test
    void elAnexoLlevaLaDonaLaAsignacionYLasCapturas() throws Exception {
        List<DatosCorreo.Captura> capturas = List.of(
                new DatosCorreo.Captura(DatosCorreo.Captura.IMAGEN_TFS, null, null, "21/12/2026", "image/png", png(900), 640),
                new DatosCorreo.Captura(DatosCorreo.Captura.DASHBOARD, "Avance (demo)", "https://tfs.ejemplo.mx/d", "21/12/2026", "image/png",
                        png(500), 500));
        CorreoArmado c = ArmadorCorreo.armar(datos(List.of(h(1, "Active", "Ana"), h(2, "Closed", "Luis")), capturas));

        assertThat(c.html()).contains("cid:" + GraficaHallazgos.CID_DONA).contains("cid:estatus_tfs").contains("cid:dashboard_tfs_1")
                .contains("Avance (demo)").contains("https://tfs.ejemplo.mx/d");
        assertThat(c.imagenes()).extracting(CorreoArmado.Imagen::cid).containsExactly(GraficaHallazgos.CID_DONA, "estatus_tfs", "dashboard_tfs_1");
        assertThat(c.imagenes().get(0).adjunto()).isFalse();
        assertThat(c.imagenes().get(1).adjunto()).isTrue();
        assertThat(c.texto()).contains("Asignación");
        assertThat(c.htmlEnLinea()).doesNotContain("cid:").contains("data:image/png;base64,");

        MimeMessage m = MensajeCorreo.armar(null, c, new Direccion("Ana (demo)", "ana@ejemplo.mx"), null,
                List.of(new Direccion("Equipo", "equipo@ejemplo.mx")), List.of(), new Date(0), true);
        MimeMessage leido = new MimeMessage(null, new ByteArrayInputStream(MensajeCorreo.eml(m)));
        assertThat(leido.getContentType()).startsWith("multipart/related");
        Multipart mp = (Multipart) leido.getContent();
        assertThat(mp.getCount()).isEqualTo(4);
        Part dona = mp.getBodyPart(1);
        assertThat(dona.getHeader("Content-ID")[0]).isEqualTo("<" + GraficaHallazgos.CID_DONA + ">");
        assertThat(mp.getBodyPart(2).getFileName()).isEqualTo("Anexo_estatus_TFS.png");
    }

    @Test
    void sinHallazgosNiCapturasNoHayAnexoNiImagenes() {
        CorreoArmado c = ArmadorCorreo.armar(datos(List.of(), List.of()));
        assertThat(c.imagenes()).isEmpty();
        assertThat(c.html()).doesNotContain("Anexo");
    }

    @Test
    void leeLasCapturasDelNfsEnElOrdenDeLaListaYAvisaLasQueFaltan() throws Exception {
        Files.createDirectories(nfs.resolve("SICE/DS/dashboard/3"));
        Files.createDirectories(nfs.resolve("SICE/DS/imagen_tfs/3"));
        Files.write(nfs.resolve("SICE/DS/imagen_tfs/3/a.png"), png(1200));
        Files.write(nfs.resolve("SICE/DS/dashboard/3/b.png"), png(400));
        Instant alta = Instant.parse("2026-12-21T18:00:00Z");
        List<CapturaProjection> vigentes = List.of(cap(5L, "dashboard", "SICE/DS/dashboard/3/b.png", alta),
                cap(6L, "imagen_tfs", "SICE/DS/imagen_tfs/3/a.png", alta), cap(7L, "dashboard", "SICE/DS/dashboard/3/no-esta.png", alta),
                cap(8L, "dashboard", "../fuera.png", alta));
        String lista = "[{\"titulo\":\"Falta\",\"url\":\"\",\"id_archivo\":7},{\"titulo\":\"B\",\"url\":\"https://tfs.ejemplo.mx\",\"id_archivo\":5},"
                + "{\"titulo\":\"Fuera\",\"url\":\"\",\"id_archivo\":8}]";

        LectorCapturas.Resultado r = LectorCapturas.leer(nfs, vigentes, lista, ZoneId.of("America/Mexico_City"));
        assertThat(r.capturas()).extracting(DatosCorreo.Captura::tipo).containsExactly("imagen_tfs", "dashboard");
        assertThat(r.capturas().get(0).ancho()).isEqualTo(640);
        assertThat(r.capturas().get(0).fecha()).isEqualTo("21/12/2026");
        assertThat(r.capturas().get(1).titulo()).isEqualTo("B");
        assertThat(r.capturas().get(1).ancho()).isEqualTo(400);
        assertThat(r.avisos()).hasSize(2).anySatisfy(a -> assertThat(a).contains("«Falta»")).anySatisfy(a -> assertThat(a).contains("«Fuera»"));
        assertThat(LectorCapturas.leer(nfs, List.of(), "no es json", ZoneId.of("UTC")).capturas()).isEmpty();
    }

    private static CapturaProjection cap(Long id, String tipo, String ruta, Instant alta) {
        return new CapturaProjection() {
            public Long getIdArchivo() { return id; }
            public String getCveTipo() { return tipo; }
            public String getRefRutaRelativa() { return ruta; }
            public String getRefMime() { return "image/png"; }
            public Instant getStpAlta() { return alta; }
        };
    }
}
