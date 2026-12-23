package mx.gob.imss.mssice.envios.service.implement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import mx.gob.imss.mssice.envios.config.EnvioPropiedades;
import mx.gob.imss.mssice.envios.correo.ArmadorCorreo;
import mx.gob.imss.mssice.envios.correo.DatosCorreo;
import mx.gob.imss.mssice.envios.correo.Direccion;
import mx.gob.imss.mssice.envios.dto.ArchivoDescarga;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;
import mx.gob.imss.mssice.envios.dto.SolicitudEnvioDto;
import mx.gob.imss.mssice.envios.helpers.EnvioMapper;
import mx.gob.imss.mssice.envios.helpers.HelpersResponseService;
import mx.gob.imss.mssice.envios.projection.DestinatarioProjection;
import mx.gob.imss.mssice.envios.projection.ProyectoCorreoProjection;
import mx.gob.imss.mssice.envios.repository.CorreoRepository;
import mx.gob.imss.mssice.envios.repository.EnvioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Reglas del envío sin base ni red: el relay y el registro van simulados. */
class EnvioServiceImplTest {

    private final CorreoRepository correoRepository = mock(CorreoRepository.class);
    private final PreparadorCorreo preparador = mock(PreparadorCorreo.class);
    private final RegistroEnvios registro = mock(RegistroEnvios.class);
    private final JavaMailSender relay = mock(JavaMailSender.class);
    private final mx.gob.imss.mssice.envios.repository.ConexionCorreoRepository conexiones =
            mock(mx.gob.imss.mssice.envios.repository.ConexionCorreoRepository.class);
    private final mx.gob.imss.mssice.envios.conexion.CifradorConexion cifrador =
            new mx.gob.imss.mssice.envios.conexion.CifradorConexion("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");
    private final ProyectoCorreoProjection proyecto = mock(ProyectoCorreoProjection.class);

    private EnvioServiceImpl servicio(boolean smtp) {
        EnvioPropiedades p = new EnvioPropiedades(smtp, "smtp.ejemplo.mx", 25, "", "", false, 5000, "sice.demo@ejemplo.mx", "ejemplo.mx");
        return new EnvioServiceImpl(correoRepository, mock(EnvioRepository.class), preparador, registro, new CanalSmtp(relay, p, conexiones, cifrador), p,
                new HelpersResponseService(), new EnvioMapper(), "America/Mexico_City");
    }

    private CorreoPreparado preparado(List<Direccion> para) {
        DatosCorreo d = new DatosCorreo("P (demo)", null, null, "auto", "", null, null, null, null, true, "Ana (demo)", "Ana",
                List.of(), List.of(), List.of(), Set.of(), List.of(), LocalDateTime.of(2026, 12, 18, 9, 0));
        return new CorreoPreparado(proyecto, d, ArmadorCorreo.armar(d), para, List.of(), new Direccion("Ana (demo)", "ana.demo@ejemplo.mx"),
                "huella", false, List.of());
    }

    @BeforeEach
    void sesion() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject("ana.demo").claim("roles", List.of("ROLE_OPERATIVO")).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_OPERATIVO"))));
        given(proyecto.getIdProyecto()).willReturn(3L);
        given(proyecto.getNomProyecto()).willReturn("P (demo)");
        given(proyecto.getCveCuenta()).willReturn("ana.demo");
        given(correoRepository.proyecto(3L)).willReturn(Optional.of(proyecto));
        given(relay.createMimeMessage()).willReturn(mock(MimeMessage.class));
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void conElCanalApagadoResponde503YNoTocaElRelay() {
        ResponseServiceDto r = servicio(false).enviar(3L, new SolicitudEnvioDto(false));
        assertThat(r.getCode()).isEqualTo(503);
        assertThat(r.getErrorCode()).isEqualTo("ENVIO_NO_HABILITADO");
        verify(relay, never()).send(any(MimeMessage.class));
        verify(preparador, never()).preparar(any(), any());
    }

    @Test
    void unDestinatarioFueraDeLosDominiosDetieneTodo() {
        given(preparador.preparar(eq(proyecto), any(Instant.class))).willReturn(preparado(
                List.of(new Direccion(null, "lider.demo@ejemplo.mx"), new Direccion(null, "alguien@otro.com"))));
        ResponseServiceDto r = servicio(true).enviar(3L, new SolicitudEnvioDto(false));
        assertThat(r.getCode()).isEqualTo(400);
        assertThat(r.getErrorCode()).isEqualTo("DESTINATARIO_NO_PERMITIDO");
        assertThat(r.getBusinessMessage()).contains("alguien@otro.com").doesNotContain("lider.demo");
        verify(relay, never()).send(any(MimeMessage.class));
    }

    @Test
    void siElRelayFallaQuedaEnElHistorialComoErrorYResponde502() {
        given(preparador.preparar(eq(proyecto), any(Instant.class))).willReturn(preparado(List.of(new Direccion(null, "lider.demo@ejemplo.mx"))));
        willThrow(new MailSendException("rechazado")).given(relay).send(any(MimeMessage.class));
        ResponseServiceDto r = servicio(true).enviar(3L, new SolicitudEnvioDto(false));
        assertThat(r.getCode()).isEqualTo(502);
        assertThat(r.getErrorCode()).isEqualTo("ERROR_SMTP");
        verify(registro).registrar(any(), eq("manual"), eq("error"), anyList(), anyList(), anyString(), any(), eq("ana.demo"), eq(false));
    }

    @Test
    void laPruebaAMiVaSoloALaPersonaYNoCuentaComoEstatus() {
        given(preparador.preparar(eq(proyecto), any(Instant.class))).willReturn(preparado(List.of(new Direccion(null, "lider.demo@ejemplo.mx"))));
        ResponseServiceDto r = servicio(true).enviar(3L, new SolicitudEnvioDto(true));
        assertThat(r.getCode()).isEqualTo(200);
        assertThat(r.getBusinessMessage()).contains("ana.demo@ejemplo.mx");
        verify(relay).send(any(MimeMessage.class));
        verify(registro).registrar(any(), eq("prueba_propia"), eq("enviado"), eq(List.of(new Direccion("Ana (demo)", "ana.demo@ejemplo.mx"))),
                eq(List.of()), anyString(), any(), eq("ana.demo"), eq(false));
    }

    @Test
    void elEmlQuedaComoBorradorYCuentaComoEstatusDeLaSemana() {
        given(preparador.preparar(eq(proyecto), any(Instant.class))).willReturn(preparado(List.of(new Direccion(null, "lider.demo@ejemplo.mx"))));
        ArchivoDescarga a = servicio(false).generarEml(3L);
        assertThat(a.error()).isNull();
        assertThat(a.nombre()).startsWith("Estatus P demo ").endsWith(".eml");
        assertThat(new String(a.datos())).contains("X-Unsent: 1").contains("lider.demo@ejemplo.mx");
        verify(registro).registrar(any(), eq("manual"), eq("borrador"), anyList(), anyList(), anyString(), any(), eq("ana.demo"), eq(true));
    }

    @Test
    void elEmlSinDestinatariosResponde409YNoRegistra() {
        given(preparador.preparar(eq(proyecto), any(Instant.class))).willReturn(preparado(List.of()));
        ArchivoDescarga a = servicio(false).generarEml(3L);
        assertThat(a.error().getCode()).isEqualTo(409);
        assertThat(a.error().getErrorCode()).isEqualTo("SIN_DESTINATARIOS");
        verify(registro, never()).registrar(any(), anyString(), anyString(), anyList(), anyList(), anyString(), any(), anyString(), anyBoolean());
    }

    @Test
    void elProyectoDeOtroOperativoResponde404() {
        given(proyecto.getCveCuenta()).willReturn("luis.demo");
        assertThat(servicio(true).vistaPrevia(3L).getCode()).isEqualTo(404);
        assertThat(servicio(true).generarEml(3L).error().getErrorCode()).isEqualTo("RESOURCE_NOT_FOUND");
    }

    @Test
    void repartirQuitaRepetidosYNoCopiaALaPersona() {
        List<DestinatarioProjection> filas = List.of(fila("para", "Lider.Demo@ejemplo.mx"), fila("cc", "lider.demo@ejemplo.mx"),
                fila("cc", "copia.demo@ejemplo.mx"), fila("integrante", "ana.demo@ejemplo.mx"), fila("integrante", "beto.demo@ejemplo.mx"),
                fila("integrante", "copia.demo@ejemplo.mx"));
        List<Direccion> para = new java.util.ArrayList<>();
        List<Direccion> cc = new java.util.ArrayList<>();
        PreparadorCorreo.repartir(filas, new Direccion(null, "ana.demo@ejemplo.mx"), para, cc);
        assertThat(para).extracting(Direccion::correo).containsExactly("lider.demo@ejemplo.mx");
        assertThat(cc).extracting(Direccion::correo).containsExactly("copia.demo@ejemplo.mx", "beto.demo@ejemplo.mx");
    }

    private static DestinatarioProjection fila(String tipo, String correo) {
        DestinatarioProjection f = mock(DestinatarioProjection.class);
        given(f.getCveTipo()).willReturn(tipo);
        given(f.getRefCorreo()).willReturn(correo);
        return f;
    }
}
