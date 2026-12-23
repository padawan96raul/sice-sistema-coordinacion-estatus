package mx.gob.imss.mssice.envios.correo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Los valores esperados salen de ejecutar las funciones de la 4.13 (sice/texto.py y sice/avance.py), que es el oráculo. */
class TextoCorreoTest {

    @Test
    void semanaYFechaComoLa413() {
        assertThat(TextoCorreo.textoSemana(LocalDate.of(2026, 12, 18))).isEqualTo("del 14 al 18 de diciembre");
        assertThat(TextoCorreo.textoSemana(LocalDate.of(2026, 12, 30))).isEqualTo("del 28 de diciembre al 1 de enero");
        assertThat(TextoCorreo.fechaLarga(LocalDate.of(2026, 12, 18))).isEqualTo("18 de diciembre de 2026");
    }

    @Test
    void diasDelDailyComoLa413() {
        assertThat(TextoCorreo.textoDiasDaily(List.of())).isEqualTo("De lunes a viernes");
        assertThat(TextoCorreo.textoDiasDaily(List.of(0, 1, 2, 3, 4))).isEqualTo("De lunes a viernes");
        assertThat(TextoCorreo.textoDiasDaily(List.of(4, 0, 2))).isEqualTo("Lunes, miércoles y viernes");
        assertThat(TextoCorreo.textoDiasDaily(List.of(1))).isEqualTo("Los martes");
        assertThat(TextoCorreo.textoDiasDaily(List.of(5))).isEqualTo("Los sábados");
        assertThat(TextoCorreo.textoDiasDaily(List.of(1, 2))).isEqualTo("Martes y miércoles");
    }

    @Test
    void aHtmlEscapaYHaceVinetasComoLa413() {
        assertThat(TextoCorreo.aHtml("Hola {proyecto}\n- uno <b>\n- dos\nfin & ya", Map.of("proyecto", "P1")))
                .isEqualTo("Hola P1<ul style=\"margin:0 0 0 22px;padding:0;\"><li>uno &lt;b&gt;</li><li>dos</li></ul>fin &amp; ya");
        assertThat(TextoCorreo.rellenar("{proyecto} {desconocido}", Map.of("proyecto", "P1"))).isEqualTo("P1 {desconocido}");
    }

    @Test
    void porcentajeRedondeaComoPython() {
        assertThat(List.of(TextoCorreo.porcentaje(1, 8), TextoCorreo.porcentaje(5, 8), TextoCorreo.porcentaje(3, 8),
                TextoCorreo.porcentaje(1, 3), TextoCorreo.porcentaje(2, 3), TextoCorreo.porcentaje(1, 0)))
                .containsExactly(12, 62, 38, 33, 67, 0);
    }

    @Test
    void severidadYSaludoComoLa413() {
        assertThat(List.of(TextoCorreo.ordenSeveridad("2 - High"), TextoCorreo.ordenSeveridad("Crítica"), TextoCorreo.ordenSeveridad("baja"),
                TextoCorreo.ordenSeveridad(""), TextoCorreo.ordenSeveridad(null), TextoCorreo.ordenSeveridad("rara")))
                .containsExactly(2, 1, 4, 9, 9, 9);
        assertThat(TextoCorreo.saludo("auto", LocalDateTime.of(2026, 12, 18, 11, 59))).isEqualTo("Buenos días");
        assertThat(TextoCorreo.saludo("auto", LocalDateTime.of(2026, 12, 18, 19, 0))).isEqualTo("Buenas noches");
        assertThat(TextoCorreo.saludo("buenas_tardes", LocalDateTime.of(2026, 12, 18, 8, 0))).isEqualTo("Buenas tardes");
    }

    @Test
    void htmlAsciiVuelveEntidadesLoQueNoEsAscii() {
        assertThat(TextoCorreo.htmlAscii("Diseñados · ok")).isEqualTo("Dise&#241;ados &#183; ok");
    }
}
