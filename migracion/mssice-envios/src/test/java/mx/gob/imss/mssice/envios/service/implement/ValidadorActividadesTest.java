package mx.gob.imss.mssice.envios.service.implement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import mx.gob.imss.mssice.envios.dto.AvanceDto;
import mx.gob.imss.mssice.envios.exception.IntentionalException;
import org.junit.jupiter.api.Test;

/** Reglas de guardar_tareas_casos de la 4.13 para las actividades de la semana y los casos manuales. */
class ValidadorActividadesTest {

    private static final Set<String> ESTADOS = Set.of("concluido", "en_proceso", "pendiente", "bloqueado", "cancelado");

    private static AvanceDto.Tarea t(String desc, String estado, String obs, Boolean rec, String origen) {
        return new AvanceDto.Tarea(null, desc, estado, obs, rec, origen, null);
    }

    private static AvanceDto.Caso c(String area, String ident, String dis, String origen) {
        return new AvanceDto.Caso(null, area, ident == null ? null : new BigDecimal(ident), dis == null ? null : new BigDecimal(dis), origen);
    }

    @Test
    void listaNulaNoSeToca_yLaVaciaBorraLasManuales() throws Exception {
        assertThat(ValidadorActividades.tareas(null, ESTADOS)).isNull();
        assertThat(ValidadorActividades.casos(null)).isNull();
        assertThat(ValidadorActividades.tareas(List.of(), ESTADOS)).isEmpty();
        assertThat(ValidadorActividades.casos(List.of())).isEmpty();
    }

    @Test
    void ignoraLosVaciosYLosDeTfs_yNormalizaElEstado() throws Exception {
        List<AvanceDto.Tarea> entrada = new ArrayList<>();
        entrada.add(t("  UX ", " Concluido ", "Se entregó prototipo\n", true, "manual"));
        entrada.add(t(" ", null, "  ", null, null));                       // vacío: no se guarda
        entrada.add(null);
        entrada.add(t("Bug #12", "algo de TFS", "", false, "tfs"));        // de TFS: lo administra mssice-tfs
        entrada.add(t("", "pendiente", "Solo observación", null, null));    // la 4.13 la guardaba
        assertThat(ValidadorActividades.tareas(entrada, ESTADOS)).containsExactly(
                new ValidadorActividades.Tarea("UX", "concluido", "Se entregó prototipo", true),
                new ValidadorActividades.Tarea("", "pendiente", "Solo observación", false));

        List<AvanceDto.Caso> casos = new ArrayList<>();
        casos.add(c(" Agendar cita ", "12", "10.0", null));
        casos.add(c("", null, "0", "manual"));
        casos.add(c("Área TFS", "5", "5", "tfs"));
        assertThat(ValidadorActividades.casos(casos)).containsExactly(new ValidadorActividades.Caso("Agendar cita", 12, 10));
    }

    @Test
    void loQueNoCumpleDiceElRenglon() {
        assertThatThrownBy(() -> ValidadorActividades.tareas(List.of(t("UX", "concluido", "", false, null), t("Diseño", "", "", false, null)), ESTADOS))
                .isInstanceOf(IntentionalException.class).hasMessage("Actividad de la semana 2: elige el estado.");
        assertThatThrownBy(() -> ValidadorActividades.tareas(List.of(t("UX", "terminado", "", false, null)), ESTADOS))
                .hasMessage("Actividad de la semana 1: el estado «terminado» no existe.");
        assertThatThrownBy(() -> ValidadorActividades.tareas(List.of(t("x".repeat(1001), "concluido", "", false, null)), ESTADOS))
                .hasMessage("Actividad de la semana 1: la descripción admite hasta 1000 caracteres.");
        assertThatThrownBy(() -> ValidadorActividades.tareas(Collections.nCopies(101, t("UX", "concluido", "", false, null)), ESTADOS))
                .hasMessage("Las actividades de la semana admiten hasta 100 renglones.");
        assertThatThrownBy(() -> ValidadorActividades.casos(List.of(c("Agendar", "2.5", "0", null))))
                .hasMessage("Caso de prueba 1: los CP identificados es un número entero de 0 a 100000.");
        assertThatThrownBy(() -> ValidadorActividades.casos(List.of(c(" ", "3", "1", null))))
                .hasMessage("Caso de prueba 1: escribe el módulo o funcionalidad.");
        assertThatThrownBy(() -> ValidadorActividades.casos(List.of(c("Agendar", "-1", "0", null))))
                .satisfies(e -> assertThat(((IntentionalException) e).getErrorCode()).isEqualTo("AVANCE_INVALIDO"));
    }
}
