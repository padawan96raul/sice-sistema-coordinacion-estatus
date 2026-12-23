package mx.gob.imss.mssice.equipo.calculo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class CalculoTest {

    /** El mismo vector que HuellaVectorTest de mssice-envios (allá la tarea de TFS se filtra antes de llegar aquí). */
    @Test
    void huellaIgualQueMssiceEnvios() {
        String h = HuellaEstatus.calcular("{\"pct\": 40}", "  Nota (demo)  ", List.of(
                new HuellaEstatus.Tarea("Preparar datos (demo)", "Concluido", "#601"),
                new HuellaEstatus.Tarea("Ejecutar regresión (demo)", "En proceso", null)));
        assertThat(h).isEqualTo("4be315bdf5ede84e41a0");
        assertThat(HuellaEstatus.calcular(null, null, List.of())).isEqualTo("96a296d224f285c67bee");
        assertThat(HuellaEstatus.calcular("{\"pct\": 40}", "  Nota (demo)  ", List.of(
                new HuellaEstatus.Tarea("Preparar datos (demo)", "Concluido", "#601"),
                new HuellaEstatus.Tarea("Ejecutar regresión (demo)", "En proceso", null)), List.of(
                new HuellaEstatus.Caso("Login (demo)", 5, 3),
                new HuellaEstatus.Caso("Reportes (demo)", null, 2)))).isEqualTo("533dff762e1bd2762b76");
    }

    // 2026-12-21 es lunes.
    private static final LocalDateTime LUNES_10 = LocalDateTime.of(2026, 12, 21, 10, 0);

    @Test
    void proximoEnvioEsElSiguienteDiaYHora() {
        assertThat(ProximoEnvio.calcular("4", "18:00", null, LUNES_10)).isEqualTo(LocalDateTime.of(2026, 12, 25, 18, 0));
        assertThat(ProximoEnvio.calcular("0,4", "18:00", null, LUNES_10)).isEqualTo(LocalDateTime.of(2026, 12, 21, 18, 0));
    }

    @Test
    void siHoyTocaYYaPasoLaHoraEstaAtrasado() {
        assertThat(ProximoEnvio.calcular("0", "09:00", null, LUNES_10)).isEqualTo(LUNES_10);
    }

    @Test
    void siHoyYaSeEnvioPasaALaSiguienteSemana() {
        assertThat(ProximoEnvio.calcular("0", "09:00", LocalDate.of(2026, 12, 21), LUNES_10))
                .isEqualTo(LocalDateTime.of(2026, 12, 28, 9, 0));
    }

    @Test
    void sinDiasOHoraNoHayProximo() {
        assertThat(ProximoEnvio.calcular(null, "18:00", null, LUNES_10)).isNull();
        assertThat(ProximoEnvio.calcular("0", "25:00", null, LUNES_10)).isNull();
        assertThat(ProximoEnvio.calcular("x,9", "18:00", null, LUNES_10)).isNull();
    }

    @Test
    void porcentajeRedondeaComoPython() {
        assertThat(Porcentaje.de(5, 8)).isEqualTo(62);
        assertThat(Porcentaje.de(3, 8)).isEqualTo(38);
        assertThat(Porcentaje.de(1, 0)).isZero();
        assertThat(Porcentaje.redondear(62.5)).isEqualTo(62);
    }
}
