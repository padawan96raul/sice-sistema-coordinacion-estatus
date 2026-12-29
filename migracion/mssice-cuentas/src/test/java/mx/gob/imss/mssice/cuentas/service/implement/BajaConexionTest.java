package mx.gob.imss.mssice.cuentas.service.implement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import mx.gob.imss.mssice.cuentas.conexion.CifradorConexion;
import mx.gob.imss.mssice.cuentas.dto.ConexionDto;
import mx.gob.imss.mssice.cuentas.dto.ConexionSolicitudDto;
import mx.gob.imss.mssice.cuentas.dto.CuentaSolicitudDto;
import mx.gob.imss.mssice.cuentas.dto.ResponseServiceDto;
import mx.gob.imss.mssice.cuentas.entity.ConexionEntity;
import mx.gob.imss.mssice.cuentas.entity.CuentaEntity;
import mx.gob.imss.mssice.cuentas.helpers.CuentaMapper;
import mx.gob.imss.mssice.cuentas.helpers.HelpersResponseService;
import mx.gob.imss.mssice.cuentas.projection.CuentaProjection;
import mx.gob.imss.mssice.cuentas.repository.ConexionRepository;
import mx.gob.imss.mssice.cuentas.repository.CuentaRepository;
import mx.gob.imss.mssice.cuentas.contrasena.ContrasenasLocales;
import mx.gob.imss.mssice.cuentas.contrasena.ModoAutenticacion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Protocolo de seguridad (decisión del 28/12/2026): al dar de baja una cuenta se borra su contraseña del Instituto. */
class BajaConexionTest {

    private final CuentaRepository cuentas = mock(CuentaRepository.class);
    private final ConexionRepository conexiones = mock(ConexionRepository.class);
    private final CifradorConexion cifrador = new CifradorConexion("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");
    private final Instant ahora = Instant.parse("2026-12-28T17:00:00Z");

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private static void comoUsuario(String usuario) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject(usuario).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private CuentaServiceImpl servicioCuentas() {
        return new CuentaServiceImpl(cuentas, mock(CuentaMapper.class), new HelpersResponseService(), mock(ModoAutenticacion.class),
                mock(ContrasenasLocales.class), conexiones);
    }

    private ConexionServiceImpl servicioConexion() {
        return new ConexionServiceImpl(conexiones, cuentas, cifrador, new HelpersResponseService(), Clock.fixed(ahora, ZoneOffset.UTC));
    }

    private void cuentaDeAna() {
        CuentaProjection p = mock(CuentaProjection.class);
        given(p.getIdCuenta()).willReturn(5L);
        given(p.getCveCuenta()).willReturn("ana.demo");
        given(cuentas.consultarPorUsuario("ana.demo")).willReturn(Optional.of(p));
    }

    private ConexionEntity conexionDadaDeBaja() {
        ConexionEntity e = new ConexionEntity();
        e.setIdConexionInstitucional(9L);
        e.setIdCuenta(5L);
        e.setRefUsuario("EJEMPLO\\ana.demo");
        e.setStpAlta(ahora.minus(Duration.ofDays(90)));
        e.setStpCaptura(ahora.minus(Duration.ofDays(90)));
        e.setStpBaja(ahora.minus(Duration.ofDays(10)));
        e.setCveUsuarioBaja("jefa.demo");
        return e;
    }

    @Test
    void alDarDeBajaUnaCuentaSeBorraSuContrasenaEnLaMismaOperacion() {
        comoUsuario("jefa.demo");
        CuentaEntity ana = new CuentaEntity();
        ana.setIdCuenta(5L);
        ana.setCveCuenta("ana.demo");
        given(cuentas.findById(5L)).willReturn(Optional.of(ana));

        ResponseServiceDto r = servicioCuentas().darDeBaja(5L);

        assertThat(r.getCode()).isEqualTo(200);
        assertThat(ana.getStpBaja()).isNotNull();
        verify(conexiones).darDeBajaPorCuenta(eq(5L), eq("jefa.demo"), eq(ana.getStpBaja()));
    }

    @Test
    void siLaBajaNoProcedeLaContrasenaNoSeToca() {
        comoUsuario("jefa.demo");
        CuentaEntity jefa = new CuentaEntity();
        jefa.setIdCuenta(1L);
        jefa.setCveCuenta("jefa.demo");
        given(cuentas.findById(1L)).willReturn(Optional.of(jefa));

        // Sin transacción real, el rollback del 409 no aplica aquí: lo que importa es que no se llegó a borrar nada.
        try {
            servicioCuentas().darDeBaja(1L);
        } catch (Exception ignorada) {
            // currentTransactionStatus() no existe fuera de Spring.
        }

        verify(conexiones, never()).darDeBajaPorCuenta(anyLong(), anyString(), any());
    }

    @Test
    void reactivarUnaCuentaDaDeBajaCualquierContrasenaQueHubieraQuedado() {
        comoUsuario("jefa.demo");
        CuentaEntity ana = new CuentaEntity();
        ana.setIdCuenta(5L);
        ana.setCveCuenta("ana.demo");
        ana.setStpBaja(ahora.minus(Duration.ofDays(3)));
        ana.setCveUsuarioBaja("jefa.demo");
        given(cuentas.findByCveCuenta("ana.demo")).willReturn(Optional.of(ana));
        given(cuentas.idRolVigente("operativo")).willReturn(Optional.of(1));
        given(cuentas.saveAndFlush(any(CuentaEntity.class))).willAnswer(i -> i.getArgument(0));
        given(cuentas.consultarVigente(5L)).willReturn(Optional.of(mock(CuentaProjection.class)));
        CuentaSolicitudDto s = new CuentaSolicitudDto();
        s.setCveCuenta("ana.demo");
        s.setNomCuenta("Ana (demo)");
        s.setCveRol("operativo");

        ResponseServiceDto r = servicioCuentas().registrarCuenta(s);

        assertThat(r.getCode()).isEqualTo(201);
        assertThat(ana.getStpBaja()).isNull();
        verify(conexiones).darDeBajaPorCuenta(eq(5L), eq("jefa.demo"), any(Instant.class));
    }

    @Test
    void unaCuentaNuevaNoTocaConexiones() {
        comoUsuario("jefa.demo");
        given(cuentas.findByCveCuenta("luis.demo")).willReturn(Optional.empty());
        given(cuentas.idRolVigente("operativo")).willReturn(Optional.of(1));
        given(cuentas.saveAndFlush(any(CuentaEntity.class))).willAnswer(i -> {
            CuentaEntity c = i.getArgument(0);
            c.setIdCuenta(7L);
            return c;
        });
        given(cuentas.consultarVigente(7L)).willReturn(Optional.of(mock(CuentaProjection.class)));
        CuentaSolicitudDto s = new CuentaSolicitudDto();
        s.setCveCuenta("luis.demo");
        s.setNomCuenta("Luis (demo)");
        s.setCveRol("operativo");

        assertThat(servicioCuentas().registrarCuenta(s).getCode()).isEqualTo(201);
        verify(conexiones, never()).darDeBajaPorCuenta(anyLong(), anyString(), any());
    }

    @Test
    void quitarMiContrasenaLaBorraYLaPideDeNuevo() {
        comoUsuario("ana.demo");
        cuentaDeAna();
        given(conexiones.darDeBajaPorCuenta(eq(5L), eq("ana.demo"), eq(ahora))).willReturn(1);

        ResponseServiceDto r = servicioConexion().quitar();

        assertThat(r.getCode()).isEqualTo(200);
        assertThat(r.getBusinessMessage()).startsWith("Se quitó tu contraseña");
        ConexionDto dto = (ConexionDto) r.getData();
        assertThat(dto.isIndCapturada()).isFalse();
        assertThat(dto.isIndPedir()).isTrue();
        verify(conexiones).darDeBajaPorCuenta(5L, "ana.demo", ahora);
    }

    @Test
    void quitarSinContrasenaGuardadaNoEsError() {
        comoUsuario("ana.demo");
        cuentaDeAna();

        ResponseServiceDto r = servicioConexion().quitar();

        assertThat(r.getCode()).isEqualTo(200);
        assertThat(r.getBusinessMessage()).isEqualTo("No tenías una contraseña del Instituto guardada.");
    }

    @Test
    void elJefeAlRestablecerLaContrasenaDeSiceTambienQuitaLaDelInstituto() {
        comoUsuario("jefa.demo");
        CuentaEntity ana = new CuentaEntity();
        ana.setIdCuenta(5L);
        ana.setCveCuenta("ana.demo");
        given(cuentas.findById(5L)).willReturn(Optional.of(ana));
        given(cuentas.consultarVigente(5L)).willReturn(Optional.of(mock(CuentaProjection.class)));
        given(conexiones.darDeBajaPorCuenta(eq(5L), eq("jefa.demo"), any())).willReturn(1);
        ModoAutenticacion local = mock(ModoAutenticacion.class);
        given(local.isLocal()).willReturn(true);
        CuentaMapper mapper = mock(CuentaMapper.class);
        given(mapper.toCuentaDto(any())).willReturn(new mx.gob.imss.mssice.cuentas.dto.CuentaDto());
        CuentaServiceImpl servicio = new CuentaServiceImpl(cuentas, mapper, new HelpersResponseService(), local,
                mock(ContrasenasLocales.class), conexiones);

        ResponseServiceDto r = servicio.restablecerContrasena(5L);

        assertThat(r.getCode()).isEqualTo(200);
        assertThat(r.getBusinessMessage()).contains("también se quitó su contraseña del Instituto");
        verify(conexiones).darDeBajaPorCuenta(eq(5L), eq("jefa.demo"), any(Instant.class));
    }

    @Test
    void unaConexionDadaDeBajaSePideComoSiNuncaSeHubieraCapturado() {
        comoUsuario("ana.demo");
        cuentaDeAna();
        given(conexiones.findByIdCuenta(5L)).willReturn(Optional.of(conexionDadaDeBaja()));

        ConexionDto dto = (ConexionDto) servicioConexion().consultar().getData();

        assertThat(dto.isIndCapturada()).isFalse();
        assertThat(dto.isIndPedir()).isTrue();
        assertThat(dto.getDesMotivo()).contains("Captura tu contraseña");
    }

    @Test
    void capturarlaDeNuevoReactivaLaConexionYReiniciaLosTreintaDias() {
        comoUsuario("ana.demo");
        cuentaDeAna();
        given(conexiones.findByIdCuenta(5L)).willReturn(Optional.of(conexionDadaDeBaja()));
        ConexionSolicitudDto s = new ConexionSolicitudDto();
        s.setRefUsuario("EJEMPLO\\ana.demo");
        s.setPassword("Demo-1234");

        ResponseServiceDto r = servicioConexion().guardar(s);

        ArgumentCaptor<ConexionEntity> guardada = ArgumentCaptor.forClass(ConexionEntity.class);
        verify(conexiones).saveAndFlush(guardada.capture());
        ConexionEntity e = guardada.getValue();
        assertThat(e.getStpBaja()).isNull();
        assertThat(e.getCveUsuarioBaja()).isNull();
        assertThat(e.getStpCaptura()).isEqualTo(ahora);
        assertThat(cifrador.descifrar(e.getRefCifrado())).isEqualTo("Demo-1234");
        ConexionDto dto = (ConexionDto) r.getData();
        assertThat(dto.getNumDias()).isZero();
        assertThat(dto.isIndPedir()).isFalse();
    }

    @Test
    void losTreintaDiasCuentanDesdeLaCapturaNoDesdeOtraModificacion() {
        ConexionEntity e = new ConexionEntity();
        e.setRefUsuario("ana.demo");
        e.setStpAlta(ahora.minus(Duration.ofDays(40)));
        e.setStpCaptura(ahora.minus(Duration.ofDays(31)));
        e.setStpModifica(ahora.minus(Duration.ofDays(1)));

        ConexionDto dto = servicioConexion().estado(e);

        assertThat(dto.getNumDias()).isEqualTo(31);
        assertThat(dto.isIndVencida()).isTrue();
    }
}
