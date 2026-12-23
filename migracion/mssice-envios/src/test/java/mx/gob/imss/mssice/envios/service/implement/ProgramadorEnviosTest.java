package mx.gob.imss.mssice.envios.service.implement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import jakarta.mail.internet.MimeMessage;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import mx.gob.imss.mssice.envios.config.EnvioPropiedades;
import mx.gob.imss.mssice.envios.correo.ArmadorCorreo;
import mx.gob.imss.mssice.envios.correo.DatosCorreo;
import mx.gob.imss.mssice.envios.correo.Direccion;
import mx.gob.imss.mssice.envios.projection.ProyectoCorreoProjection;
import mx.gob.imss.mssice.envios.repository.CorreoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

/** Reglas del envío programado sin base ni red. Martes 22/12/2026, 17:31 en la Ciudad de México = 23:31 UTC. */
class ProgramadorEnviosTest {

    private static final Instant MARTES_1731 = Instant.parse("2026-12-22T23:31:00Z");
    private static final LocalDate MARTES = LocalDate.of(2026, 12, 22);

    private final CorreoRepository correoRepository = mock(CorreoRepository.class);
    private final PreparadorCorreo preparador = mock(PreparadorCorreo.class);
    private final RegistroEnvios registro = mock(RegistroEnvios.class);
    private final JavaMailSender relay = mock(JavaMailSender.class);
    private final mx.gob.imss.mssice.envios.repository.ConexionCorreoRepository conexiones =
            mock(mx.gob.imss.mssice.envios.repository.ConexionCorreoRepository.class);
    private final mx.gob.imss.mssice.envios.conexion.CifradorConexion cifrador =
            new mx.gob.imss.mssice.envios.conexion.CifradorConexion("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");
    private final ProyectoCorreoProjection proyecto = mock(ProyectoCorreoProjection.class);

    private static EnvioPropiedades propiedades(boolean smtp) {
        return new EnvioPropiedades(smtp, "smtp.ejemplo.mx", 25, "", "", false, 5000, "sice.demo@ejemplo.mx", "ejemplo.mx");
    }

    private ProgramadorEnvios programador() {
        return new ProgramadorEnvios(correoRepository, preparador, registro, new CanalSmtp(relay, propiedades(true), conexiones, cifrador), propiedades(true), "America/Mexico_City");
    }

    private CorreoPreparado preparado(List<Direccion> para, Direccion persona) {
        DatosCorreo d = new DatosCorreo("P (demo)", null, null, "auto", "", null, null, null, null, true, "Ana (demo)", "Ana",
                List.of(), List.of(), List.of(), Set.of(), List.of(), LocalDateTime.of(2026, 12, 22, 17, 31));
        return new CorreoPreparado(proyecto, d, ArmadorCorreo.armar(d), para, List.of(), persona, "huella", false, List.of());
    }

    @BeforeEach
    void preparar() {
        given(proyecto.getIdProyecto()).willReturn(3L);
        given(proyecto.getNomProyecto()).willReturn("P (demo)");
        given(correoRepository.proyecto(3L)).willReturn(Optional.of(proyecto));
        given(relay.createMimeMessage()).willReturn(mock(MimeMessage.class));
        given(correoRepository.pendientesDeEnvio("1", "17:31", MARTES)).willReturn(List.of(3L));
    }

    @Test
    void sinRelayNoArranca() {
        assertThatThrownBy(() -> new ProgramadorEnvios(correoRepository, preparador, registro, new CanalSmtp(relay, propiedades(false), conexiones, cifrador), propiedades(false), "America/Mexico_City"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ENVIO_SMTP_HABILITADO");
    }

    @Test
    void buscaConElDiaYLaHoraDeMexicoYEnviaComoProgramado() {
        given(registro.tomarEnvioDelDia(3L, MARTES)).willReturn(true);
        Direccion ana = new Direccion("Ana (demo)", "ana.demo@ejemplo.mx");
        given(preparador.preparar(eq(proyecto), any(Instant.class))).willReturn(preparado(List.of(new Direccion(null, "lider.demo@ejemplo.mx")), ana));

        assertThat(programador().revisar(MARTES_1731)).containsExactly(3L);

        verify(relay).send(any(MimeMessage.class));
        verify(registro).registrar(any(), eq("programado"), eq("enviado"), anyList(), anyList(), anyString(), eq(MARTES_1731),
                eq("programador"), eq(true));
    }

    @Test
    void siOtroPodYaLoTomoNoEnvia() {
        given(registro.tomarEnvioDelDia(3L, MARTES)).willReturn(false);

        assertThat(programador().revisar(MARTES_1731)).isEmpty();

        verify(preparador, never()).preparar(any(), any());
        verify(relay, never()).send(any(MimeMessage.class));
    }

    @Test
    void unDestinatarioFueraDeLosDominiosQuedaComoErrorSinEnviar() {
        given(registro.tomarEnvioDelDia(3L, MARTES)).willReturn(true);
        given(preparador.preparar(eq(proyecto), any(Instant.class))).willReturn(preparado(
                List.of(new Direccion(null, "alguien@otro.com")), new Direccion("Ana (demo)", "ana.demo@ejemplo.mx")));

        programador().revisar(MARTES_1731);

        verify(relay, never()).send(any(MimeMessage.class));
        ArgumentCaptor<String> detalle = ArgumentCaptor.forClass(String.class);
        verify(registro).registrar(any(), eq("programado"), eq("error"), anyList(), anyList(), detalle.capture(), any(), eq("programador"), eq(false));
        assertThat(detalle.getValue()).contains("alguien@otro.com");
    }

    @Test
    void unaCuentaSinCorreoQuedaComoError() {
        given(registro.tomarEnvioDelDia(3L, MARTES)).willReturn(true);
        given(preparador.preparar(eq(proyecto), any(Instant.class))).willReturn(preparado(List.of(new Direccion(null, "lider.demo@ejemplo.mx")), null));

        programador().revisar(MARTES_1731);

        verify(relay, never()).send(any(MimeMessage.class));
        verify(registro).registrar(any(), eq("programado"), eq("error"), anyList(), anyList(), eq("La cuenta dueña del proyecto no tiene correo registrado; no se envió."),
                any(), eq("programador"), eq(false));
    }

    @Test
    void siElRelayFallaQuedaElErrorYSigueConElSiguiente() {
        ProyectoCorreoProjection otro = mock(ProyectoCorreoProjection.class);
        given(otro.getIdProyecto()).willReturn(4L);
        given(correoRepository.proyecto(4L)).willReturn(Optional.of(otro));
        given(correoRepository.pendientesDeEnvio("1", "17:31", MARTES)).willReturn(List.of(3L, 4L));
        given(registro.tomarEnvioDelDia(any(), eq(MARTES))).willReturn(true);
        Direccion ana = new Direccion("Ana (demo)", "ana.demo@ejemplo.mx");
        CorreoPreparado c = preparado(List.of(new Direccion(null, "lider.demo@ejemplo.mx")), ana);
        given(preparador.preparar(any(), any(Instant.class))).willReturn(c);
        willThrow(new MailSendException("rechazado")).given(relay).send(any(MimeMessage.class));

        assertThat(programador().revisar(MARTES_1731)).containsExactly(3L, 4L);

        verify(registro, org.mockito.Mockito.times(2)).registrar(any(), eq("programado"), eq("error"), anyList(), anyList(),
                eq("El servidor de correo no aceptó el envío programado."), any(), eq("programador"), eq(false));
    }
}
