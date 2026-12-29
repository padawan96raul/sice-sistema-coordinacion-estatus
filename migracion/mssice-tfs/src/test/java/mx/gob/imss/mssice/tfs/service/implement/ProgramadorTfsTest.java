package mx.gob.imss.mssice.tfs.service.implement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import mx.gob.imss.mssice.tfs.config.TfsPropiedades;
import mx.gob.imss.mssice.tfs.dto.ResultadoCargaDto;
import mx.gob.imss.mssice.tfs.importacion.ElementoTfs;
import mx.gob.imss.mssice.tfs.projection.ProyectoTfsProjection;
import mx.gob.imss.mssice.tfs.repository.ProyectoTfsRepository;
import mx.gob.imss.mssice.tfs.conexion.CifradorConexion;
import mx.gob.imss.mssice.tfs.projection.ConexionTfsProjection;
import mx.gob.imss.mssice.tfs.repository.ConexionTfsRepository;
import mx.gob.imss.mssice.tfs.tfs.ClienteTfs;
import mx.gob.imss.mssice.tfs.tfs.CredencialTfs;
import mx.gob.imss.mssice.tfs.tfs.ErrorTfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Reglas de la sincronización automática sin base ni red. Martes 22/12/2026, 17:31 en la Ciudad de México = 23:31 UTC. */
class ProgramadorTfsTest {

    private static final String ZONA = "America/Mexico_City";
    private static final Instant MARTES_1731 = Instant.parse("2026-12-22T23:31:00Z");
    private static final LocalDate MARTES = LocalDate.of(2026, 12, 22);

    private final ProyectoTfsRepository repo = mock(ProyectoTfsRepository.class);
    private final AplicadorItems aplicador = mock(AplicadorItems.class);
    private final SincronizadorTfs sincronizador = mock(SincronizadorTfs.class);
    private final ProyectoTfsProjection proyecto = mock(ProyectoTfsProjection.class);
    private final ConexionTfsRepository conexiones = mock(ConexionTfsRepository.class);
    private final CifradorConexion cifrador = new CifradorConexion("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");

    private static TfsPropiedades propiedades(boolean habilitado) {
        return new TfsPropiedades(habilitado, "token-de-prueba", "5.0", "tfs.ejemplo.mx", 5000);
    }

    private ProgramadorTfs programador() {
        return programador(Clock.fixed(MARTES_1731, ZoneOffset.UTC));
    }

    private ProgramadorTfs programador(Clock reloj) {
        return new ProgramadorTfs(repo, aplicador, sincronizador, propiedades(true), ZONA, reloj);
    }

    /** Reloj que da cada instante una vez, en orden, y después repite el último: el tiempo avanza entre candados. */
    private static Clock relojQueAvanza(Instant... instantes) {
        Deque<Instant> cola = new ArrayDeque<>(List.of(instantes));
        return new Clock() {
            private Instant ultimo = instantes[0];
            @Override public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(ZoneId zona) { return this; }
            @Override public Instant instant() { if (!cola.isEmpty()) ultimo = cola.poll(); return ultimo; }
        };
    }

    private static Instant menos(int minutos) {
        return MARTES_1731.minus(Duration.ofMinutes(minutos));
    }

    @BeforeEach
    void preparar() {
        given(proyecto.getIdProyecto()).willReturn(3L);
        given(proyecto.getRefConsultaUrl()).willReturn("https://tfs.ejemplo.mx/tfs/Col/Proy/_apis/wit/wiql/abc");
        given(repo.consultar(3L)).willReturn(Optional.of(proyecto));
        given(repo.minutosSincronizacion()).willReturn(Optional.empty());
        given(sincronizador.sincronizar(any(), anyString())).willReturn(ResultadoCargaDto.builder().numCargados(4).build());
    }

    @Test
    void sinTfsNoArranca() {
        assertThatThrownBy(() -> new ProgramadorTfs(repo, aplicador, sincronizador, propiedades(false), ZONA))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("TFS_HABILITADO");
    }

    @Test
    void sinParametroCadaSesentaMinutosYAntesDelEnvioConLaHoraDeMexico() {
        given(repo.pendientesDeSincronizar(menos(60), "1", "17:31", "17:46", MARTES, menos(30))).willReturn(List.of(3L));
        // El candado acepta el plazo más corto de los dos (30 min antes del envío).
        given(aplicador.tomarSincronizacion(3L, MARTES_1731, menos(30))).willReturn(true);

        assertThat(programador().revisar(MARTES_1731)).containsExactly(3L);
        verify(sincronizador).sincronizar(proyecto, "programador");
    }

    @Test
    void conCeroSoloSincronizaAntesDelEnvio() {
        given(repo.minutosSincronizacion()).willReturn(Optional.of("0"));
        given(repo.pendientesDeSincronizar(isNull(), eq("1"), eq("17:31"), eq("17:46"), eq(MARTES), eq(menos(30)))).willReturn(List.of(3L));
        given(aplicador.tomarSincronizacion(3L, MARTES_1731, menos(30))).willReturn(true);

        assertThat(programador().revisar(MARTES_1731)).containsExactly(3L);
    }

    @Test
    void unPeriodoCortoMandaEnElCandado() {
        given(repo.minutosSincronizacion()).willReturn(Optional.of(" 10 "));
        given(repo.pendientesDeSincronizar(menos(10), "1", "17:31", "17:46", MARTES, menos(30))).willReturn(List.of(3L));
        given(aplicador.tomarSincronizacion(3L, MARTES_1731, menos(10))).willReturn(true);

        assertThat(programador().revisar(MARTES_1731)).containsExactly(3L);
    }

    @Test
    void siOtroPodLoTomoNoLlamaATfs() {
        given(repo.pendientesDeSincronizar(menos(60), "1", "17:31", "17:46", MARTES, menos(30))).willReturn(List.of(3L));
        given(aplicador.tomarSincronizacion(anyLong(), any(), any())).willReturn(false);

        assertThat(programador().revisar(MARTES_1731)).isEmpty();
        verify(sincronizador, never()).sincronizar(any(), anyString());
    }

    @Test
    void unErrorDeTfsNoDetieneALosDemas() {
        ProyectoTfsProjection otro = mock(ProyectoTfsProjection.class);
        given(otro.getRefConsultaUrl()).willReturn("https://tfs.ejemplo.mx/otra");
        given(repo.consultar(4L)).willReturn(Optional.of(otro));
        given(repo.pendientesDeSincronizar(menos(60), "1", "17:31", "17:46", MARTES, menos(30))).willReturn(List.of(3L, 4L));
        given(aplicador.tomarSincronizacion(anyLong(), eq(MARTES_1731), eq(menos(30)))).willReturn(true);
        given(sincronizador.sincronizar(proyecto, "programador")).willThrow(new ErrorTfs("TFS rechazó el token", HttpStatus.BAD_GATEWAY, "TFS_NO_AUTORIZADO"));

        assertThat(programador().revisar(MARTES_1731)).containsExactly(3L, 4L);
        verify(sincronizador).sincronizar(otro, "programador");
        // El error de la consulta ya lo guardó SincronizadorTfs.
        verify(aplicador, never()).registrarError(anyLong(), anyString());
    }

    @Test
    void unaFallaAlGuardarQuedaComoErrorDelProyecto() {
        given(repo.pendientesDeSincronizar(menos(60), "1", "17:31", "17:46", MARTES, menos(30))).willReturn(List.of(3L));
        given(aplicador.tomarSincronizacion(3L, MARTES_1731, menos(30))).willReturn(true);
        given(sincronizador.sincronizar(proyecto, "programador")).willThrow(new IllegalStateException("Falta el tipo hallazgo"));

        assertThat(programador().revisar(MARTES_1731)).isEmpty();
        verify(aplicador).registrarError(eq(3L), contains("Sincronización automática"));
    }

    @Test
    void cadaCandadoLlevaLaHoraRealNoLaDelInicioDelCiclo() {
        given(repo.consultar(4L)).willReturn(Optional.of(proyecto));
        given(repo.pendientesDeSincronizar(menos(60), "1", "17:31", "17:46", MARTES, menos(30))).willReturn(List.of(3L, 4L));
        given(aplicador.tomarSincronizacion(anyLong(), any(), any())).willReturn(true);
        Instant despues = MARTES_1731.plus(Duration.ofMinutes(3));

        programador(relojQueAvanza(MARTES_1731, despues)).revisar(MARTES_1731);
        verify(aplicador).tomarSincronizacion(3L, MARTES_1731, menos(30));
        // El segundo se toma 3 minutos después: con esa hora, otro pod no lo ve vencido.
        verify(aplicador).tomarSincronizacion(4L, despues, despues.minus(Duration.ofMinutes(30)));
    }

    @Test
    void alPasarElTopeDelCicloLosDemasEsperanAlSiguiente() {
        given(repo.pendientesDeSincronizar(menos(60), "1", "17:31", "17:46", MARTES, menos(30))).willReturn(List.of(3L, 4L));
        given(aplicador.tomarSincronizacion(anyLong(), any(), any())).willReturn(true);
        Instant tarde = MARTES_1731.plus(ProgramadorTfs.PRESUPUESTO_CICLO).plusSeconds(1);

        assertThat(programador(relojQueAvanza(MARTES_1731, tarde)).revisar(MARTES_1731)).containsExactly(3L);
        verify(aplicador, never()).tomarSincronizacion(eq(4L), any(), any());
    }

    @Test
    void laVentanaNoCruzaLaMedianoche() {
        Instant martes2350 = Instant.parse("2026-12-23T05:50:00Z");
        programador(Clock.fixed(martes2350, ZoneOffset.UTC)).revisar(martes2350);
        verify(repo).pendientesDeSincronizar(martes2350.minus(Duration.ofMinutes(60)), "1", "23:50", "23:59", MARTES,
                martes2350.minus(Duration.ofMinutes(30)));
    }

    @Test
    void minutosInvalidosUsanSesentaYNegativosApagan() {
        given(repo.minutosSincronizacion()).willReturn(Optional.of("cada hora"));
        assertThat(programador().minutos()).isEqualTo(60);
        given(repo.minutosSincronizacion()).willReturn(Optional.of("-5"));
        assertThat(programador().minutos()).isZero();
    }

    @Test
    void elSincronizadorGuardaElErrorDeLaConsultaYLoPropaga() {
        ClienteTfs cliente = mock(ClienteTfs.class);
        given(cliente.consultar(anyString(), isNull())).willThrow(new ErrorTfs("TFS no respondió", HttpStatus.GATEWAY_TIMEOUT, "TFS_TIEMPO_AGOTADO"));
        SincronizadorTfs s = new SincronizadorTfs(cliente, aplicador, conexiones, cifrador);

        assertThatThrownBy(() -> s.sincronizar(proyecto, "programador")).isInstanceOf(ErrorTfs.class);
        verify(aplicador).registrarError(3L, "Consulta: TFS no respondió");
        verify(aplicador, never()).aplicar(any(), anyString(), any(), anyString());
    }

    @Test
    void elSincronizadorGuardaLosHallazgosConElUsuarioQueRecibe() {
        ClienteTfs cliente = mock(ClienteTfs.class);
        List<ElementoTfs> leidos = List.of();
        given(cliente.consultar(anyString(), isNull())).willReturn(leidos);
        given(aplicador.aplicar(proyecto, "hallazgo", leidos, "programador")).willReturn(ResultadoCargaDto.builder().numCargados(0).build());

        ResultadoCargaDto r = new SincronizadorTfs(cliente, aplicador, conexiones, cifrador).sincronizar(proyecto, "programador");
        assertThat(r.getNomOrigen()).isEqualTo("TFS (cuenta de servicio)");
    }

    private ConexionTfsProjection conexionGuardada() {
        ConexionTfsProjection c = mock(ConexionTfsProjection.class);
        given(c.getRefUsuario()).willReturn("EJEMPLO\\ana.demo");
        given(c.getRefCifrado()).willReturn(cifrador.cifrar("Demo-1234"));
        return c;
    }

    @Test
    void conLaCuentaDelInstitutoEntraComoLaDuenaYMarcaElUso() {
        given(proyecto.getCveCuenta()).willReturn("ana.demo");
        ConexionTfsProjection guardada = conexionGuardada();
        given(conexiones.deCuenta("ana.demo")).willReturn(Optional.of(guardada));
        ClienteTfs cliente = mock(ClienteTfs.class);
        given(cliente.consultar(anyString(), eq(new CredencialTfs("EJEMPLO\\ana.demo", "Demo-1234")))).willReturn(List.of());
        given(aplicador.aplicar(any(), anyString(), any(), anyString())).willReturn(ResultadoCargaDto.builder().numCargados(0).build());

        ResultadoCargaDto r = new SincronizadorTfs(cliente, aplicador, conexiones, cifrador).sincronizar(proyecto, "ana.demo");

        assertThat(r.getNomOrigen()).isEqualTo("TFS (cuenta de EJEMPLO\\ana.demo)");
        verify(conexiones).marcarUso(eq("ana.demo"), any());
        verify(conexiones, never()).marcarRechazo(anyString(), anyString(), any());
    }

    @Test
    void siTfsRechazaLaContrasenaLaMarcaParaPedirlaOtraVez() {
        given(proyecto.getCveCuenta()).willReturn("ana.demo");
        ConexionTfsProjection guardada = conexionGuardada();
        given(conexiones.deCuenta("ana.demo")).willReturn(Optional.of(guardada));
        ClienteTfs cliente = mock(ClienteTfs.class);
        given(cliente.consultar(anyString(), any())).willThrow(new ErrorTfs("rechazada", HttpStatus.CONFLICT, ClienteTfs.RECHAZADA));

        assertThatThrownBy(() -> new SincronizadorTfs(cliente, aplicador, conexiones, cifrador).sincronizar(proyecto, "programador"))
                .isInstanceOf(ErrorTfs.class);
        // Con la contraseña que se probó: si la persona ya guardó otra, el UPDATE no la toca.
        String probada = guardada.getRefCifrado();
        verify(conexiones).marcarRechazo(eq("ana.demo"), eq(probada), any());
        verify(conexiones, never()).marcarUso(anyString(), any());
        verify(aplicador).registrarError(eq(3L), contains("rechazada"));
    }

    @Test
    void unaContrasenaYaRechazadaNoSeVuelveAProbarParaNoBloquearLaCuenta() {
        given(proyecto.getCveCuenta()).willReturn("ana.demo");
        ConexionTfsProjection guardada = conexionGuardada();
        given(guardada.getIndRechazada()).willReturn(true);
        given(conexiones.deCuenta("ana.demo")).willReturn(Optional.of(guardada));
        ClienteTfs cliente = mock(ClienteTfs.class);

        assertThatThrownBy(() -> new SincronizadorTfs(cliente, aplicador, conexiones, cifrador).sincronizar(proyecto, "programador"))
                .isInstanceOf(ErrorTfs.class).extracting("errorCode").isEqualTo(ClienteTfs.RECHAZADA);
        verify(cliente, never()).consultar(anyString(), any());
        verify(conexiones, never()).marcarRechazo(anyString(), anyString(), any());
        verify(aplicador).registrarError(eq(3L), contains("Mi conexión"));
    }

    @Test
    void unaContrasenaQueNoSeDescifraSePideOtraVez() {
        given(proyecto.getCveCuenta()).willReturn("ana.demo");
        ConexionTfsProjection rota = mock(ConexionTfsProjection.class);
        given(rota.getRefUsuario()).willReturn("ana.demo");
        given(rota.getRefCifrado()).willReturn("v1:AAAA");
        given(conexiones.deCuenta("ana.demo")).willReturn(Optional.of(rota));
        ClienteTfs cliente = mock(ClienteTfs.class);

        assertThatThrownBy(() -> new SincronizadorTfs(cliente, aplicador, conexiones, cifrador).sincronizar(proyecto, "programador"))
                .isInstanceOf(ErrorTfs.class).extracting("errorCode").isEqualTo(ClienteTfs.RECHAZADA);
        verify(conexiones).marcarRechazo(eq("ana.demo"), eq("v1:AAAA"), any());
    }
}
