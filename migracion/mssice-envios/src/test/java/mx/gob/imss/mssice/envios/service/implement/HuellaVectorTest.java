package mx.gob.imss.mssice.envios.service.implement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.util.List;
import mx.gob.imss.mssice.envios.projection.CasoCorreoProjection;
import mx.gob.imss.mssice.envios.projection.ProyectoCorreoProjection;
import mx.gob.imss.mssice.envios.projection.TareaCorreoProjection;
import org.junit.jupiter.api.Test;

/**
 * La huella que se guarda al enviar la vuelve a calcular mssice-equipo (HuellaEstatus) para avisar de un estatus sin
 * actualizar. Las dos copias se prueban con este mismo vector: si una cambia sin la otra, esta prueba o la de equipo falla.
 */
class HuellaVectorTest {

    private static TareaCorreoProjection tarea(String des, String estado, String obs, String origen) {
        TareaCorreoProjection t = mock(TareaCorreoProjection.class);
        given(t.getDesTarea()).willReturn(des);
        given(t.getDesEstado()).willReturn(estado);
        given(t.getDesObservacion()).willReturn(obs);
        given(t.getCveOrigen()).willReturn(origen);
        return t;
    }

    private static CasoCorreoProjection caso(String area, Integer ident, Integer dis, String origen) {
        CasoCorreoProjection c = mock(CasoCorreoProjection.class);
        given(c.getNomArea()).willReturn(area);
        given(c.getNumIdentificados()).willReturn(ident);
        given(c.getNumDisenados()).willReturn(dis);
        given(c.getCveOrigen()).willReturn(origen);
        return c;
    }

    @Test
    void vectorCompartidoConMssiceEquipo() {
        ProyectoCorreoProjection p = mock(ProyectoCorreoProjection.class);
        given(p.getRefAvance()).willReturn("{\"pct\": 40}");
        given(p.getDesNota()).willReturn("  Nota (demo)  ");
        List<TareaCorreoProjection> tareas = List.of(
                tarea("Preparar datos (demo)", "Concluido", "#601", "manual"),
                tarea("Traída de TFS (demo)", "En proceso", null, "tfs"),
                tarea("Ejecutar regresión (demo)", "En proceso", null, "manual"));
        // Sin casos manuales la huella es la de antes de que los casos contaran: lo ya guardado no cambia.
        assertThat(PreparadorCorreo.huella(p, tareas, List.of(caso("De TFS (demo)", 9, 9, "tfs")))).isEqualTo("4be315bdf5ede84e41a0");
        List<CasoCorreoProjection> casos = List.of(caso("Login (demo)", 5, 3, "manual"), caso("De TFS (demo)", 9, 9, "tfs"),
                caso("Reportes (demo)", null, 2, "manual"));
        assertThat(PreparadorCorreo.huella(p, tareas, casos)).isEqualTo("533dff762e1bd2762b76");
    }
}
