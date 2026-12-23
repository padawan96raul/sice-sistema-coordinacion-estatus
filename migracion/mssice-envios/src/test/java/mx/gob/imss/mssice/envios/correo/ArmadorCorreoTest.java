package mx.gob.imss.mssice.envios.correo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ArmadorCorreoTest {

    private static DatosCorreo datos(String asunto, boolean incluirHallazgos, List<DatosCorreo.Hallazgo> hallazgos) {
        return new DatosCorreo("Cartillas (demo)", "Equipo de Afiliación", asunto, "auto",
                "Les comparto el estatus de la semana {semana}.", null, null, "Sin bloqueos.", "Quedo atenta.",
                incluirHallazgos, "Ana (demo)", "Ana (demo)\nAnalista QA",
                List.of(new DatosCorreo.Tarea("Preparar datos <demo>", "Concluido", "- lista\n- dos"),
                        new DatosCorreo.Tarea("Regresión", "En proceso", null)),
                List.of(new DatosCorreo.Caso("Afiliación", 8, 5), new DatosCorreo.Caso("Cobranza", 3, 1)),
                hallazgos, Set.of("closed", "cerrado"), List.of(), LocalDateTime.of(2026, 12, 18, 9, 30));
    }

    @Test
    void armaAsuntoSaludoTablasYMetricas() {
        CorreoArmado c = ArmadorCorreo.armar(datos(null, true, List.of(
                new DatosCorreo.Hallazgo(502, "Texto cortado", "Closed", "Ana", "3 - Medium", null),
                new DatosCorreo.Hallazgo(503, "Paginador", "Active", null, "3 - Medium", "https://tfs.ejemplo.mx/_workitems/edit/503"),
                new DatosCorreo.Hallazgo(501, "No guarda", "Active", "Luis", "2 - High", "javascript:alert(1)"))));

        assertThat(c.asunto()).isEqualTo("Estatus del proyecto Cartillas (demo) - Semana del 14 al 18 de diciembre");
        assertThat(c.metricas()).isEqualTo(new CorreoArmado.Metricas(11, 6, 55, 3, 2, 1));
        assertThat(c.html()).contains("Buenos d&#237;as Equipo de Afiliaci&#243;n,")
                .contains("Preparar datos &lt;demo&gt;")
                .contains("<li>lista</li><li>dos</li>")
                .contains(">62%</td>")       // 5 de 8 = 62.5, al par como Python
                .contains(">55%</td>")       // total 6 de 11
                .contains("3 hallazgos registrados &#183; 2 abiertos &#183; 1 cerrados (33%)")
                .contains("Sin asignar")
                .contains("<a href=\"https://tfs.ejemplo.mx/_workitems/edit/503\"")
                .doesNotContain("javascript:")
                .contains("<b>Nota:</b> Sin bloqueos.")
                .contains("Ana (demo)<br>Analista QA");
        // El abierto más severo va primero.
        assertThat(c.html().indexOf("No guarda")).isLessThan(c.html().indexOf("Paginador"));
        assertThat(c.html().chars().allMatch(ch -> ch < 128)).isTrue();
        assertThat(c.texto()).contains("AVANCE DE TAREAS\n- Preparar datos <demo> | Concluido")
                .contains("TOTAL | 11 | 6 | 55%").contains("#501 No guarda | Active | Luis");
    }

    @Test
    void sinHallazgosOConElAnexoApagadoNoLlevaAnexo() {
        assertThat(ArmadorCorreo.armar(datos("Estatus {proyecto}", true, List.of())).html()).doesNotContain("Anexo");
        CorreoArmado c = ArmadorCorreo.armar(datos("Estatus {proyecto}", false,
                List.of(new DatosCorreo.Hallazgo(1, "x", "Active", null, null, null))));
        assertThat(c.asunto()).isEqualTo("Estatus Cartillas (demo)");
        assertThat(c.html()).doesNotContain("Anexo");
        assertThat(c.metricas().hallazgosAbiertos()).isEqualTo(1);
    }

    @Test
    void masDeDiezAbiertosSeResumen() {
        List<DatosCorreo.Hallazgo> muchos = new ArrayList<>();
        for (int i = 1; i <= 13; i++) muchos.add(new DatosCorreo.Hallazgo(i, "H" + i, "New", null, null, null));
        assertThat(ArmadorCorreo.armar(datos(null, true, muchos)).html()).contains("y 3 hallazgos abiertos m&#225;s en TFS.");
    }
}
