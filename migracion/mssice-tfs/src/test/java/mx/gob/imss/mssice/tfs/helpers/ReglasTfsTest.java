package mx.gob.imss.mssice.tfs.helpers;

import static org.assertj.core.api.Assertions.assertThat;

import mx.gob.imss.mssice.tfs.importacion.ElementoTfs;
import org.junit.jupiter.api.Test;

class ReglasTfsTest {

    private static ElementoTfs caso(String titulo, String area, String etiquetas) {
        return new ElementoTfs(1, "1", titulo, "", "Ready", "", "", "", area, etiquetas, "", null, null, "");
    }

    @Test
    void estadoDeTareaComoEstadoEsDeLaVersionAnterior() {
        assertThat(ReglasTfs.estadoTarea("Closed")).isEqualTo("concluido");
        assertThat(ReglasTfs.estadoTarea(" Resuelto ")).isEqualTo("concluido");
        assertThat(ReglasTfs.estadoTarea("To Do")).isEqualTo("pendiente");
        assertThat(ReglasTfs.estadoTarea("Removed")).isEqualTo("cancelado");
        assertThat(ReglasTfs.estadoTarea("Active")).isEqualTo("en_proceso");
        assertThat(ReglasTfs.estadoTarea("En revisión")).isEqualTo("en_proceso"); // desconocido
    }

    @Test
    void grupoDeCasoPorAreaEtiquetaOTitulo() {
        assertThat(ReglasTfs.grupoCaso(caso("Alta", "Proy\\Módulo\\Login", ""), "area")).isEqualTo("Login");
        assertThat(ReglasTfs.grupoCaso(caso("Alta", "", ""), "area")).isEqualTo("General");
        assertThat(ReglasTfs.grupoCaso(caso("Alta", "", "Regresión; Sprint 3"), "tag")).isEqualTo("Regresión");
        assertThat(ReglasTfs.grupoCaso(caso("Alta", "", ""), "tag")).isEqualTo("Sin etiqueta");
        assertThat(ReglasTfs.grupoCaso(caso("Login - Usuario bloqueado", "", ""), "titulo")).isEqualTo("Login");
        assertThat(ReglasTfs.grupoCaso(caso("Reportes: exportar", "", ""), "titulo")).isEqualTo("Reportes");
        assertThat(ReglasTfs.grupoCaso(caso("Sin separador", "", ""), "titulo")).isEqualTo("General");
    }

    @Test
    void conjuntoYRecorte() {
        assertThat(ReglasTfs.conjunto("Ready, Closed,  Diseñado ,")).containsExactlyInAnyOrder("ready", "closed", "diseñado");
        assertThat(ReglasTfs.recortar("  abc  ", 2)).isEqualTo("ab");
        assertThat(ReglasTfs.recortar("   ", 5)).isNull();
    }
}
