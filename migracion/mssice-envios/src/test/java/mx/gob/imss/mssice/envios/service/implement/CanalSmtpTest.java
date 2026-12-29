package mx.gob.imss.mssice.envios.service.implement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import jakarta.mail.Address;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import mx.gob.imss.mssice.envios.conexion.CifradorConexion;
import mx.gob.imss.mssice.envios.config.EnvioPropiedades;
import mx.gob.imss.mssice.envios.correo.ArmadorCorreo;
import mx.gob.imss.mssice.envios.correo.DatosCorreo;
import mx.gob.imss.mssice.envios.correo.Direccion;
import mx.gob.imss.mssice.envios.projection.ConexionCorreoProjection;
import mx.gob.imss.mssice.envios.projection.ProyectoCorreoProjection;
import mx.gob.imss.mssice.envios.repository.ConexionCorreoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** Por dónde sale el correo: buzón de la persona con su cuenta del Instituto, o relay con la cuenta de servicio. */
class CanalSmtpTest {

    private final JavaMailSender relay = mock(JavaMailSender.class);
    private final ConexionCorreoRepository conexiones = mock(ConexionCorreoRepository.class);
    private final CifradorConexion cifrador = new CifradorConexion("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");
    private final EnvioPropiedades props = new EnvioPropiedades(true, "smtp.ejemplo.mx", 587, "", "", true, 5000,
            "sice.demo@ejemplo.mx", "ejemplo.mx");
    private final ProyectoCorreoProjection proyecto = mock(ProyectoCorreoProjection.class);
    private final JavaMailSenderImpl propio = mock(JavaMailSenderImpl.class);
    private CanalSmtp canal;
    private CorreoPreparado c;
    private final List<Direccion> para = List.of(new Direccion(null, "lider.demo@ejemplo.mx"));

    @BeforeEach
    void preparar() {
        given(proyecto.getCveCuenta()).willReturn("ana.demo");
        DatosCorreo d = new DatosCorreo("P (demo)", null, null, "auto", "", null, null, null, null, true, "Ana (demo)", "Ana",
                List.of(), List.of(), List.of(), Set.of(), List.of(), LocalDateTime.of(2026, 12, 18, 9, 0));
        c = new CorreoPreparado(proyecto, d, ArmadorCorreo.armar(d), para, List.of(), new Direccion("Ana (demo)", "ana.demo@ejemplo.mx"),
                "huella", false, List.of());
        canal = spy(new CanalSmtp(relay, props, conexiones, cifrador));
        doReturn(propio).when(canal).comoPersona(anyString(), anyString());
    }

    private ConexionCorreoProjection conCuenta() {
        ConexionCorreoProjection guardada = mock(ConexionCorreoProjection.class);
        given(guardada.getRefUsuario()).willReturn("ana.demo@ejemplo.mx");
        given(guardada.getRefCifrado()).willReturn(cifrador.cifrar("Demo-1234"));
        given(conexiones.deCuenta("ana.demo")).willReturn(Optional.of(guardada));
        return guardada;
    }

    @Test
    void sinCuentaCapturadaSalePorElRelayAlNombreDeSice() throws Exception {
        String medio = canal.enviar(c, para, List.of(), Instant.now());
        ArgumentCaptor<MimeMessage> m = ArgumentCaptor.forClass(MimeMessage.class);
        verify(relay).send(m.capture());
        assertThat(((InternetAddress) m.getValue().getFrom()[0]).getAddress()).isEqualTo("sice.demo@ejemplo.mx");
        assertThat(medio).isEqualTo("Relay SMTP institucional.");
        verify(canal, never()).comoPersona(anyString(), anyString());
    }

    @Test
    void conSuCuentaSaleDeSuBuzonAutenticadoComoElla() throws Exception {
        conCuenta();
        String medio = canal.enviar(c, para, List.of(), Instant.now());
        verify(canal).comoPersona("ana.demo@ejemplo.mx", "Demo-1234");
        ArgumentCaptor<MimeMessage> m = ArgumentCaptor.forClass(MimeMessage.class);
        verify(propio).send(m.capture());
        Address de = m.getValue().getFrom()[0];
        assertThat(((InternetAddress) de).getAddress()).isEqualTo("ana.demo@ejemplo.mx");
        verify(relay, never()).send(any(MimeMessage.class));
        verify(conexiones).marcarUso(eq("ana.demo"), any());
        assertThat(medio).contains("buzón de ana.demo@ejemplo.mx");
    }

    @Test
    void siElServidorRechazaLaContrasenaLaMarcaYAvisa() {
        ConexionCorreoProjection guardada = conCuenta();
        willThrow(new MailAuthenticationException("535")).given(propio).send(any(MimeMessage.class));
        assertThatThrownBy(() -> canal.enviar(c, para, List.of(), Instant.now()))
                .isInstanceOf(CanalSmtp.ContrasenaRechazada.class).hasMessageContaining("Mi conexión");
        String probada = guardada.getRefCifrado();
        verify(conexiones).marcarRechazo(eq("ana.demo"), eq(probada), any());
        verify(conexiones, never()).marcarUso(anyString(), any());
    }

    @Test
    void unaContrasenaYaRechazadaNoSeVuelveAProbarNiSalePorElRelay() throws Exception {
        ConexionCorreoProjection guardada = conCuenta();
        given(guardada.getIndRechazada()).willReturn(true);
        assertThatThrownBy(() -> canal.enviar(c, para, List.of(), Instant.now()))
                .isInstanceOf(CanalSmtp.ContrasenaRechazada.class).hasMessageContaining("no la vuelve a probar");
        verify(canal, never()).comoPersona(anyString(), anyString());
        verify(propio, never()).send(any(MimeMessage.class));
        verify(relay, never()).send(any(MimeMessage.class));
        verify(conexiones, never()).marcarRechazo(anyString(), anyString(), any());
    }

    @Test
    void laCuentaUsaElMismoServidorYExigeTls() {
        JavaMailSenderImpl s = new CanalSmtp(relay, props, conexiones, cifrador).comoPersona("ana.demo", "x");
        assertThat(s.getHost()).isEqualTo("smtp.ejemplo.mx");
        assertThat(s.getPort()).isEqualTo(587);
        assertThat(s.getJavaMailProperties()).containsEntry("mail.smtp.auth", "true").containsEntry("mail.smtp.starttls.required", "true");
    }
}
