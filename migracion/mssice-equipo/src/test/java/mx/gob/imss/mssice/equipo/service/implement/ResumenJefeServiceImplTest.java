package mx.gob.imss.mssice.equipo.service.implement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import jakarta.mail.Message;
import jakarta.mail.internet.MimeMessage;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import mx.gob.imss.mssice.equipo.config.EnvioPropiedades;
import mx.gob.imss.mssice.equipo.correo.CorreoResumen;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.AlertaDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.AlertasDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.KpiEquipoDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.ProyectoEquipoDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.ResumenEquipoDto;
import mx.gob.imss.mssice.equipo.dto.ResponseServiceDto;
import mx.gob.imss.mssice.equipo.dto.SolicitudResumenJefeDto;
import mx.gob.imss.mssice.equipo.dto.VistaResumenJefeDto;
import mx.gob.imss.mssice.equipo.helpers.HelpersResponseService;
import mx.gob.imss.mssice.equipo.repository.EquipoRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Resumen al jefe con repositorio, tablero y relay simulados. Reloj: viernes 25/12/2026 en la Ciudad de México. */
class ResumenJefeServiceImplTest {

    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");
    private static final Instant VIERNES_1905 = ZonedDateTime.of(2026, 12, 25, 19, 5, 0, 0, ZONA).toInstant();
    private static final Instant VIERNES_1859 = ZonedDateTime.of(2026, 12, 25, 18, 59, 0, 0, ZONA).toInstant();

    private EquipoRepository repo;
    private EquipoServiceImpl equipo;
    private JavaMailSender relay;

    @BeforeEach
    void preparar() {
        repo = mock(EquipoRepository.class);
        equipo = mock(EquipoServiceImpl.class);
        relay = mock(JavaMailSender.class);
        given(repo.parametro(anyString())).willReturn(Optional.empty());
        given(repo.correoJefe()).willReturn(Optional.of("jefa.demo@ejemplo.mx"));
        given(repo.registrarResumen(anyString(), anyString(), anyString(), anyString(), anyString(), any(), anyString())).willReturn(1);
        given(repo.tomarResumenDelDia(anyString(), anyString(), any())).willReturn(1);
        ResumenEquipoDto resumen = resumen(1);
        given(equipo.calcularResumen(null)).willReturn(resumen);
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private ResumenJefeServiceImpl servicio(boolean smtp, Instant ahora) {
        EnvioPropiedades p = new EnvioPropiedades(smtp, "smtp.ejemplo.mx", 25, "", "", false, 5000, "sice@ejemplo.mx", "ejemplo.mx");
        return new ResumenJefeServiceImpl(repo, equipo, new HelpersResponseService(), relay, p, Clock.fixed(ahora, ZONA), true);
    }

    private static ResumenEquipoDto resumen(int activos) {
        ProyectoEquipoDto activo = new ProyectoEquipoDto(3L, "Cartillas <digitales> (demo)", "ana.demo", "Ana (demo)", true, "Sprint 4",
                "hu", 3, 4, 75, 5, 2, Instant.parse("2026-12-18T23:30:00Z"), false, OffsetDateTime.parse("2026-12-29T17:30:00-06:00"), true,
                "por_enviar_sin_cambios");
        ProyectoEquipoDto pausado = new ProyectoEquipoDto(2L, "Afiliación (demo)", "luis.demo", "Luis (demo)", false, "Sin sprint",
                "tareas", 0, 0, 0, 0, 0, null, false, null, false, null);
        List<ProyectoEquipoDto> proyectos = activos == 0 ? List.of(pausado) : List.of(activo, pausado);
        AlertaDto alerta = new AlertaDto(3L, "Cartillas <digitales> (demo)", "ana.demo", "Ana (demo)", null, null,
                OffsetDateTime.parse("2026-12-29T17:30:00-06:00"), null);
        return new ResumenEquipoDto(new KpiEquipoDto(2, activos, activos == 0 ? 0 : 75, 2, 3, 60, 1, 0, 1), List.of(), proyectos, List.of(),
                new AlertasDto(List.of(), activos == 0 ? List.of() : List.of(alerta), List.of(), List.of()), 48);
    }

    private static void sesionJefe() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject("jefa.demo").claim("roles", List.of("ROLE_JEFE")).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_JEFE"))));
    }

    private void activo() {
        given(repo.parametro("resumen_activo")).willReturn(Optional.of("1"));
    }

    // ------------------------------------------------------------------ programado

    @Test
    void elViernesDespuesDeLas1900SaleElResumenProgramadoAlPrimerJefe() throws Exception {
        activo();
        assertThat(servicio(true, VIERNES_1905).revisarProgramado(VIERNES_1905)).isTrue();

        verify(repo).tomarResumenDelDia("2026-12-25 19:05", "programador", VIERNES_1905);
        ArgumentCaptor<MimeMessage> msg = ArgumentCaptor.forClass(MimeMessage.class);
        verify(relay).send(msg.capture());
        assertThat(msg.getValue().getRecipients(Message.RecipientType.TO)[0].toString()).isEqualTo("jefa.demo@ejemplo.mx");
        assertThat(msg.getValue().getSubject()).isEqualTo("Resumen de avance del equipo - Semana del 21 al 25 de diciembre");
        verify(repo).registrarResumen(eq("programado"), eq("enviado"), eq("jefa.demo@ejemplo.mx"), anyString(), anyString(),
                eq(VIERNES_1905), eq("programador"));
    }

    @Test
    void antesDeLaHoraOConElResumenDeHoyYaTomadoNoHaceNada() {
        activo();
        assertThat(servicio(true, VIERNES_1859).revisarProgramado(VIERNES_1859)).isFalse();
        given(repo.parametro("resumen_ultimo")).willReturn(Optional.of("2026-12-25 19:00"));
        assertThat(servicio(true, VIERNES_1905).revisarProgramado(VIERNES_1905)).isFalse();
        given(repo.parametro("resumen_ultimo")).willReturn(Optional.empty());
        given(repo.parametro("resumen_activo")).willReturn(Optional.of("0"));
        assertThat(servicio(true, VIERNES_1905).revisarProgramado(VIERNES_1905)).isFalse();
        verify(repo, never()).tomarResumenDelDia(anyString(), anyString(), any());
        verify(relay, never()).send(any(MimeMessage.class));
    }

    @Test
    void otroDiaDeLaSemanaNoTocaYLosDiasSeConfiguran() {
        activo();
        given(repo.parametro("resumen_dias")).willReturn(Optional.of("0,2"));
        assertThat(servicio(true, VIERNES_1905).revisarProgramado(VIERNES_1905)).isFalse();
        verify(repo, never()).tomarResumenDelDia(anyString(), anyString(), any());
    }

    @Test
    void siOtroPodYaLoTomoNoSeEnviaDosVeces() {
        activo();
        given(repo.tomarResumenDelDia(anyString(), anyString(), any())).willReturn(0);
        assertThat(servicio(true, VIERNES_1905).revisarProgramado(VIERNES_1905)).isFalse();
        verify(relay, never()).send(any(MimeMessage.class));
        verify(repo, never()).registrarResumen(anyString(), anyString(), anyString(), anyString(), anyString(), any(), anyString());
    }

    @Test
    void sinProyectosActivosNoSeEnviaNiSeTomaElDia() {
        activo();
        ResumenEquipoDto vacio = resumen(0);
        given(equipo.calcularResumen(null)).willReturn(vacio);
        assertThat(servicio(true, VIERNES_1905).revisarProgramado(VIERNES_1905)).isFalse();
        verify(repo, never()).tomarResumenDelDia(anyString(), anyString(), any());
    }

    @Test
    void unaFallaDelRelayQuedaEnElHistorialYNoSeReintentaEseDia() {
        activo();
        willThrow(new MailSendException("relay caído")).given(relay).send(any(MimeMessage.class));
        assertThat(servicio(true, VIERNES_1905).revisarProgramado(VIERNES_1905)).isTrue();
        verify(repo).registrarResumen(eq("programado"), eq("error"), anyString(), anyString(),
                eq("El servidor de correo no aceptó el envío programado."), any(), eq("programador"));
    }

    @Test
    void unDestinatarioFueraDeLosDominiosQuedaComoErrorSinEnviar() {
        activo();
        given(repo.parametro("resumen_para")).willReturn(Optional.of("jefa@gmail.com"));
        assertThat(servicio(true, VIERNES_1905).revisarProgramado(VIERNES_1905)).isTrue();
        verify(relay, never()).send(any(MimeMessage.class));
        verify(repo).registrarResumen(eq("programado"), eq("error"), eq("jefa@gmail.com"), anyString(),
                eq("No se envió: en este ambiente solo se permite enviar a ejemplo.mx. Fuera de la lista: jefa@gmail.com."), any(), eq("programador"));
    }

    @Test
    void elProgramadorNoArrancaSinRelay() {
        assertThatThrownBy(() -> new ProgramadorResumen(servicio(false, VIERNES_1905), Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ENVIO_SMTP_HABILITADO=true");
    }

    // ------------------------------------------------------------------ manual y vista previa

    @Test
    void enviarAhoraConElRelayApagadoResponde503SinEnviar() {
        sesionJefe();
        ResponseServiceDto r = servicio(false, VIERNES_1905).enviar();
        assertThat(r.getCode()).isEqualTo(503);
        verify(relay, never()).send(any(MimeMessage.class));
    }

    @Test
    void enviarAhoraALaListaDeResumenParaYMarcarElDia() throws Exception {
        sesionJefe();
        given(repo.parametro("resumen_para")).willReturn(Optional.of("jefa.demo@ejemplo.mx; sub.demo@ejemplo.mx"));
        ResponseServiceDto r = servicio(true, VIERNES_1905).enviar();
        assertThat(r.getCode()).isEqualTo(200);
        assertThat(r.getBusinessMessage()).isEqualTo("Resumen enviado a jefa.demo@ejemplo.mx, sub.demo@ejemplo.mx.");
        verify(repo).registrarResumen(eq("manual"), eq("enviado"), anyString(), anyString(), anyString(), eq(VIERNES_1905), eq("jefa.demo"));
        verify(repo).marcarResumen("2026-12-25 19:05", "jefa.demo", VIERNES_1905);
    }

    @Test
    void enviarAhoraSinDestinatarioResponde409() {
        sesionJefe();
        given(repo.correoJefe()).willReturn(Optional.empty());
        ResponseServiceDto r = servicio(true, VIERNES_1905).enviar();
        assertThat(r.getCode()).isEqualTo(409);
        assertThat(r.getErrorCode()).isEqualTo("SIN_DESTINATARIOS");
    }

    @Test
    void laVistaPreviaAvisaLoQueImpediriaEnviarlo() {
        given(repo.correoJefe()).willReturn(Optional.empty());
        ResponseServiceDto r = servicio(false, VIERNES_1905).vistaPrevia();
        VistaResumenJefeDto v = (VistaResumenJefeDto) r.getData();
        assertThat(v.refPara()).isEmpty();
        assertThat(v.nomDias()).containsExactly("Viernes");
        assertThat(v.refHora()).isEqualTo("19:00");
        assertThat(v.avisos()).hasSize(2);
        assertThat(v.desHtml()).contains("Cartillas &lt;digitales&gt; (demo)").doesNotContain("Afiliaci");
    }

    @Test
    void losDiasInvalidosCaenAlViernes() {
        assertThat(ResumenJefeServiceImpl.dias("0, 4,x,9,4")).containsExactly(0, 4);
        assertThat(ResumenJefeServiceImpl.dias("")).containsExactly(4);
        assertThat(ResumenJefeServiceImpl.dias(null)).containsExactly(4);
    }

    @Test
    void elCorreoVaEnAsciiConElAvanceYSuFuente() {
        CorreoResumen.Armado c = CorreoResumen.armar(resumen(1), ZonedDateTime.of(2026, 12, 25, 19, 5, 0, 0, ZONA).toLocalDateTime(), ZONA);
        assertThat(c.html()).matches("\\A\\p{ASCII}*\\z");
        assertThat(c.html()).contains("75%").contains("3 de 4 HU cerradas").contains("18/12/2026 17:30")
                .contains("Martes 29/12/2026 17:30").contains("Se enviar&#225;n sin cambios");
        assertThat(c.texto()).contains("- Ana (demo) · Cartillas <digitales> (demo) (Sprint 4): 75% (3 de 4 HU cerradas)");
    }

    @Test
    void elCorreoAvisaLosEstatusQueNoSalieronSinElDetalleTecnico() {
        ResumenEquipoDto base = resumen(1);
        ResumenEquipoDto r = new ResumenEquipoDto(base.kpi(), base.operativos(), base.proyectos(), base.sprints(),
                new AlertasDto(base.alertas().sinCambios(), base.alertas().porEnviar(), List.of(), List.of(
                        new mx.gob.imss.mssice.equipo.dto.EquipoDtos.AlertaNoSalioDto(5L, "Portal (demo)", "ana.demo", "Ana (demo)", "error",
                                Instant.parse("2026-12-24T16:00:00Z"), "10:00", "Connection refused: smtp.ejemplo.mx"),
                        new mx.gob.imss.mssice.equipo.dto.EquipoDtos.AlertaNoSalioDto(6L, "App (demo)", "luis.demo", "Luis (demo)", "sin_registro",
                                null, "18:30", null))),
                base.numAvisoHoras());
        CorreoResumen.Armado c = CorreoResumen.armar(r, ZonedDateTime.of(2026, 12, 25, 19, 5, 0, 0, ZONA).toLocalDateTime(), ZONA);
        String linea = "Portal (demo) (Ana (demo)): falló el 24/12 10:00; App (demo) (Luis (demo)): el programado de hoy 18:30 no quedó registrado";
        assertThat(c.texto()).contains("Estatus que no salieron (revisar y enviar a mano): " + linea + ".");
        assertThat(c.html()).matches("\\A\\p{ASCII}*\\z").contains("Estatus que no salieron").doesNotContain("Connection refused");
        assertThat(c.texto()).doesNotContain("Connection refused");
    }

    @Test
    void elCorreoAvisaQuienNoTieneContrasenaDelInstitutoVigente() {
        ResumenEquipoDto base = resumen(1);
        ResumenEquipoDto r = new ResumenEquipoDto(base.kpi(), base.operativos(), base.proyectos(), base.sprints(),
                new AlertasDto(base.alertas().sinCambios(), base.alertas().porEnviar(), List.of(
                        new mx.gob.imss.mssice.equipo.dto.EquipoDtos.AlertaConexionDto("ana.demo", "Ana (demo)", "rechazada",
                                Instant.parse("2026-12-20T15:00:00Z"), 1),
                        new mx.gob.imss.mssice.equipo.dto.EquipoDtos.AlertaConexionDto("luis.demo", "Luis (demo)", "sin_capturar", null, 2)), List.of()),
                base.numAvisoHoras());
        CorreoResumen.Armado c = CorreoResumen.armar(r, ZonedDateTime.of(2026, 12, 25, 19, 5, 0, 0, ZONA).toLocalDateTime(), ZONA);
        assertThat(c.html()).matches("\\A\\p{ASCII}*\\z").contains("Ana (demo): rechazada; Luis (demo): sin capturar");
        assertThat(c.texto()).contains("Sin contraseña del Instituto vigente (su TFS y su envío automático no salen): Ana (demo): rechazada; Luis (demo): sin capturar.");
    }

    // ------------------------------------------------------------------ configuración

    @Test
    void guardarLaConfiguracionEscribeLosCuatroParametrosNormalizados() {
        sesionJefe();
        ResponseServiceDto r = servicio(true, VIERNES_1905).guardarConfiguracion(
                new SolicitudResumenJefeDto(false, List.of(4, 0, 4), "18:30", " Jefa.Demo@Ejemplo.mx; sub.demo@ejemplo.mx  jefa.demo@ejemplo.mx"));
        assertThat(r.getCode()).isEqualTo(200);
        verify(repo).guardarParametro("resumen_activo", "0", "jefa.demo", VIERNES_1905);
        verify(repo).guardarParametro("resumen_dias", "0,4", "jefa.demo", VIERNES_1905);
        verify(repo).guardarParametro("resumen_hora", "18:30", "jefa.demo", VIERNES_1905);
        verify(repo).guardarParametro("resumen_para", "jefa.demo@ejemplo.mx, sub.demo@ejemplo.mx", "jefa.demo", VIERNES_1905);
    }

    @Test
    void sinDestinatariosSeGuardaNuloYUnCorreoMalFormadoResponde400SinGuardar() {
        sesionJefe();
        servicio(true, VIERNES_1905).guardarConfiguracion(new SolicitudResumenJefeDto(true, List.of(4), "19:00", "  "));
        verify(repo).guardarParametro("resumen_para", null, "jefa.demo", VIERNES_1905);

        repo = mock(EquipoRepository.class);
        ResponseServiceDto r = servicio(true, VIERNES_1905).guardarConfiguracion(new SolicitudResumenJefeDto(true, List.of(4), "19:00", "jefa.demo, x@ejemplo.mx"));
        assertThat(r.getCode()).isEqualTo(400);
        assertThat(r.getBusinessMessage()).isEqualTo("No son correos válidos: jefa.demo.");
        verify(repo, never()).guardarParametro(anyString(), any(), anyString(), any());
    }
}
