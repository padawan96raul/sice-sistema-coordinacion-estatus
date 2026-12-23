package mx.gob.imss.mssice.envios.service.implement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import mx.gob.imss.mssice.envios.correo.ArmadorCorreo;
import mx.gob.imss.mssice.envios.correo.DatosCorreo;
import mx.gob.imss.mssice.envios.correo.Direccion;
import mx.gob.imss.mssice.envios.projection.ProyectoCorreoProjection;
import mx.gob.imss.mssice.envios.projection.TareaCorreoProjection;
import mx.gob.imss.mssice.envios.repository.CorreoRepository;
import mx.gob.imss.mssice.envios.repository.EnvioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** «Limpiar concluidas» de la 4.13 al registrar un envío, sin base. */
class RegistroEnviosTest {

    private static final Instant MOMENTO = Instant.parse("2026-12-22T23:31:00Z");

    private final EnvioRepository envioRepository = mock(EnvioRepository.class);
    private final CorreoRepository correoRepository = mock(CorreoRepository.class);
    private final ProyectoCorreoProjection proyecto = mock(ProyectoCorreoProjection.class);
    private final RegistroEnvios registro = new RegistroEnvios(envioRepository, correoRepository);
    private final List<Direccion> para = List.of(new Direccion("PM (demo)", "pm.demo@ejemplo.mx"));

    private CorreoPreparado preparado() {
        DatosCorreo d = new DatosCorreo("P (demo)", null, null, "auto", "", null, null, null, null, true, "Ana (demo)", "Ana",
                List.of(new DatosCorreo.Tarea("UX", "Concluido", "")), List.of(), List.of(), Set.of(), List.of(),
                LocalDateTime.of(2026, 12, 22, 17, 31));
        return new CorreoPreparado(proyecto, d, ArmadorCorreo.armar(d), para, List.of(), null, "huella-antes", false, List.of());
    }

    @BeforeEach
    void preparar() {
        ReflectionTestUtils.setField(registro, "zonaHoraria", "America/Mexico_City");
        given(proyecto.getIdProyecto()).willReturn(3L);
        given(proyecto.getNomProyecto()).willReturn("P (demo)");
        given(proyecto.getRefAvance()).willReturn(null);
        given(proyecto.getDesNota()).willReturn("");
        given(correoRepository.idDisparo(anyString())).willReturn(Optional.of(1));
        given(correoRepository.idEstado(anyString())).willReturn(Optional.of(1));
    }

    private static TareaCorreoProjection tarea(String desc, String estado, String origen) {
        TareaCorreoProjection t = mock(TareaCorreoProjection.class);
        given(t.getDesTarea()).willReturn(desc);
        given(t.getDesEstado()).willReturn(estado);
        given(t.getDesObservacion()).willReturn("");
        given(t.getCveOrigen()).willReturn(origen);
        return t;
    }

    @Test
    void alEnviarConLimpiar_quitaLasConcluidasYGuardaLaHuellaSinEllas() {
        given(proyecto.getIndLimpiarConcluidas()).willReturn(true);
        given(correoRepository.limpiarConcluidas(3L, MOMENTO, "ana.demo")).willReturn(1);
        List<TareaCorreoProjection> despues = List.of(tarea("Diseño de casos prueba", "En proceso", "manual"));
        given(correoRepository.tareas(3L)).willReturn(despues);

        registro.registrar(preparado(), "manual", "enviado", para, List.of(), "Relay", MOMENTO, "ana.demo", true);

        verify(correoRepository).limpiarConcluidas(3L, MOMENTO, "ana.demo");
        String esperada = PreparadorCorreo.huella(proyecto, despues, List.of());
        assertThat(esperada).isNotEqualTo("huella-antes");
        verify(correoRepository).registrarUltimoEnvio(3L, LocalDate.of(2026, 12, 22), esperada);
    }

    @Test
    void sinConcluidasQueQuitar_guardaLaHuellaDelEnvio() {
        given(proyecto.getIndLimpiarConcluidas()).willReturn(true);
        given(correoRepository.limpiarConcluidas(anyLong(), any(), anyString())).willReturn(0);
        registro.registrar(preparado(), "programado", "enviado", para, List.of(), "Relay", MOMENTO, "programador", true);
        verify(correoRepository, never()).tareas(anyLong());
        verify(correoRepository).registrarUltimoEnvio(eq(3L), any(), eq("huella-antes"));
    }

    @Test
    void elEmlUnaPruebaOElProyectoSinLimpiar_noQuitanNada() {
        given(proyecto.getIndLimpiarConcluidas()).willReturn(true);
        registro.registrar(preparado(), "manual", "borrador", para, List.of(), ".eml", MOMENTO, "ana.demo", true);
        registro.registrar(preparado(), "prueba_propia", "enviado", para, List.of(), "Relay", MOMENTO, "ana.demo", false);
        given(proyecto.getIndLimpiarConcluidas()).willReturn(false);
        registro.registrar(preparado(), "manual", "enviado", para, List.of(), "Relay", MOMENTO, "ana.demo", true);
        verify(correoRepository, never()).limpiarConcluidas(anyLong(), any(), anyString());
    }
}
