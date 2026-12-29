package mx.gob.imss.mssice.equipo.service.implement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import mx.gob.imss.mssice.equipo.calculo.HuellaEstatus;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.OperativoEquipoDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.ProyectoEquipoDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.ResumenEquipoDto;
import mx.gob.imss.mssice.equipo.dto.ResponseServiceDto;
import mx.gob.imss.mssice.equipo.helpers.HelpersResponseService;
import mx.gob.imss.mssice.equipo.projection.OperativoProjection;
import mx.gob.imss.mssice.equipo.projection.ProyectoEquipoProjection;
import mx.gob.imss.mssice.equipo.projection.TareaHuellaProjection;
import mx.gob.imss.mssice.equipo.repository.EquipoRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Reglas del tablero con el repositorio simulado y el reloj fijo: lunes 21/12/2026, 10:00 en la Ciudad de México. */
class EquipoServiceImplTest {

    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");
    private static final Clock RELOJ = Clock.fixed(ZonedDateTime.of(2026, 12, 21, 10, 0, 0, 0, ZONA).toInstant(), ZONA);
    private static final Instant ENVIO_LUIS = Instant.parse("2026-12-18T23:00:00Z");

    private EquipoRepository repo;
    private EquipoServiceImpl servicio;

    @BeforeEach
    void preparar() {
        repo = mock(EquipoRepository.class);
        servicio = new EquipoServiceImpl(repo, new HelpersResponseService(), RELOJ);
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private static void sesion(String usuario, String rol) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject(usuario).claim("roles", List.of(rol)).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority(rol))));
    }

    private static ProyectoEquipoProjection proyecto(long id, String cuenta, String nombre, boolean pausado, String dias, String huella,
                                                     int hechas, int total, int hallazgos, int abiertos, Instant ultimo, boolean ultimoSinCambios) {
        ProyectoEquipoProjection p = mock(ProyectoEquipoProjection.class);
        given(p.getIdProyecto()).willReturn(id);
        given(p.getNomProyecto()).willReturn("Proyecto " + id + " (demo)");
        given(p.getCveCuenta()).willReturn(cuenta);
        given(p.getNomCuenta()).willReturn(nombre);
        given(p.getIndPausado()).willReturn(pausado);
        given(p.getDiasSemanal()).willReturn(dias);
        given(p.getRefHoraEnvio()).willReturn("18:00");
        given(p.getFecUltimoEnvio()).willReturn(LocalDate.of(2026, 12, 14));
        given(p.getCveHuellaEnvio()).willReturn(huella);
        given(p.getRefAvance()).willReturn("{\"pct\": 40}");
        given(p.getDesNota()).willReturn("Nota (demo)");
        given(p.getNomSprint()).willReturn("Sprint 1");
        given(p.getCveFuenteAvance()).willReturn("cp");
        given(p.getNumAvanceHechas()).willReturn(hechas);
        given(p.getNumAvanceTotal()).willReturn(total);
        given(p.getNumHallazgos()).willReturn(hallazgos);
        given(p.getNumHallazgosAbiertos()).willReturn(abiertos);
        given(p.getStpUltimoEnvio()).willReturn(ultimo);
        given(p.getIndUltimoSinCambios()).willReturn(ultimoSinCambios);
        given(p.getNumErroresRecientes()).willReturn(0);
        given(p.getNumEnviosSemana()).willReturn(ultimo == null ? 0 : 1);
        return p;
    }

    private static OperativoProjection operativo(String cve, String nombre) {
        OperativoProjection o = mock(OperativoProjection.class);
        given(o.getCveCuenta()).willReturn(cve);
        given(o.getNomCuenta()).willReturn(nombre);
        given(o.getRefCorreo()).willReturn(cve + "@ejemplo.mx");
        return o;
    }

    private static TareaHuellaProjection tarea(long idProyecto, String des, String estado, String obs) {
        TareaHuellaProjection t = mock(TareaHuellaProjection.class);
        given(t.getIdProyecto()).willReturn(idProyecto);
        given(t.getDesTarea()).willReturn(des);
        given(t.getDesEstado()).willReturn(estado);
        given(t.getDesObservacion()).willReturn(obs);
        return t;
    }

    /** Ana: proyecto 3 sin cambios desde el último envío y le toca hoy a las 18:00; proyecto 4 en pausa. Luis: proyecto 2 enviado sin cambios. */
    private void equipoDemo(String usuario) {
        String huellaAna = HuellaEstatus.calcular("{\"pct\": 40}", "Nota (demo)", List.of(new HuellaEstatus.Tarea("Preparar datos (demo)", "Concluido", "#601")));
        // Los mocks se arman antes del given: un mock a medio armar dentro de willReturn rompe el stubbing.
        List<ProyectoEquipoProjection> proyectos = List.of(
                proyecto(3, "ana.demo", "Ana (demo)", false, "0", huellaAna, 5, 8, 10, 4, null, false),
                proyecto(4, "ana.demo", "Ana (demo)", true, "0", huellaAna, 0, 0, 0, 0, null, false),
                proyecto(2, "luis.demo", "Luis (demo)", false, null, "otra", 3, 8, 6, 2, ENVIO_LUIS, true));
        List<TareaHuellaProjection> tareas = List.of(tarea(3, "Preparar datos (demo)", "Concluido", "#601"));
        List<OperativoProjection> operativos = List.of(operativo("luis.demo", "Luis (demo)"), operativo("ana.demo", "Ana (demo)"),
                operativo("otro.demo", "Otro (demo)"));
        given(repo.proyectos(usuario == null ? isNull() : org.mockito.ArgumentMatchers.eq(usuario), anyString())).willReturn(proyectos);
        given(repo.tareasManuales(usuario)).willReturn(tareas);
        given(repo.operativos(usuario)).willReturn(operativos);
    }

    @Test
    void elJefeVeAlEquipoConAlertasYKpi() {
        sesion("jefa.demo", "ROLE_JEFE");
        equipoDemo(null);

        ResponseServiceDto r = servicio.resumen();

        assertThat(r.getCode()).isEqualTo(200);
        ResumenEquipoDto d = (ResumenEquipoDto) r.getData();
        assertThat(d.numAvisoHoras()).isEqualTo(48);
        assertThat(d.alertas().porEnviar()).extracting(a -> a.idProyecto()).containsExactly(3L);
        assertThat(d.alertas().porEnviar().get(0).stpProximoEnvio().toLocalDateTime()).hasHour(18);
        assertThat(d.alertas().sinCambios()).extracting(a -> a.idProyecto()).containsExactly(2L);

        ProyectoEquipoDto p3 = d.proyectos().get(0);
        assertThat(p3.porAvance()).isEqualTo(62);
        assertThat(p3.indSinActualizar()).isTrue();
        assertThat(p3.cveAlerta()).isEqualTo("por_enviar_sin_cambios");
        ProyectoEquipoDto p4 = d.proyectos().get(1);
        assertThat(p4.indActivo()).isFalse();
        assertThat(p4.cveAlerta()).as("en pausa no avisa").isNull();
        assertThat(p4.stpProximoEnvio()).isNull();
        assertThat(d.proyectos().get(2).porAvance()).as("37.5 redondea al par, como Python").isEqualTo(38);

        assertThat(d.operativos()).extracting(OperativoEquipoDto::cveCuenta).containsExactly("ana.demo", "luis.demo", "otro.demo");
        OperativoEquipoDto ana = d.operativos().get(0);
        assertThat(ana.numProyectos()).isEqualTo(2);
        assertThat(ana.numActivos()).isEqualTo(1);
        assertThat(ana.porAvance()).isEqualTo(62);
        assertThat(d.operativos().get(2).porAvance()).as("sin proyectos activos no hay avance").isNull();

        assertThat(d.kpi().numOperativos()).isEqualTo(3);
        assertThat(d.kpi().numProyectosActivos()).isEqualTo(2);
        assertThat(d.kpi().porAvance()).isEqualTo(50);
        assertThat(d.kpi().numHallazgosAbiertos()).isEqualTo(6);
        assertThat(d.kpi().numHallazgosCerrados()).isEqualTo(10);
        assertThat(d.kpi().porHallazgosCerrados()).isEqualTo(62);
        assertThat(d.kpi().numAlertas()).isEqualTo(2);
        assertThat(d.sprints()).singleElement().satisfies(s -> assertThat(s.numProyectos()).isEqualTo(2));
    }

    @Test
    void elJefeVeQuienNoTieneContrasenaDelInstitutoVigente() {
        sesion("jefa.demo", "ROLE_JEFE");
        equipoDemo(null);
        mx.gob.imss.mssice.equipo.projection.ConexionPendienteProjection ana =
                mock(mx.gob.imss.mssice.equipo.projection.ConexionPendienteProjection.class);
        org.mockito.BDDMockito.given(ana.getCveCuenta()).willReturn("ana.demo");
        org.mockito.BDDMockito.given(ana.getNomCuenta()).willReturn("Ana (demo)");
        org.mockito.BDDMockito.given(ana.getCveEstado()).willReturn("rechazada");
        org.mockito.BDDMockito.given(ana.getStpDesde()).willReturn(Instant.parse("2026-12-20T15:00:00Z"));
        org.mockito.BDDMockito.given(ana.getNumProyectosActivos()).willReturn(1);
        org.mockito.BDDMockito.given(repo.conexionesPendientes(org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.any()))
                .willReturn(List.of(ana));

        ResumenEquipoDto d = (ResumenEquipoDto) servicio.resumen().getData();

        assertThat(d.alertas().conexion()).singleElement().satisfies(c -> {
            assertThat(c.cveCuenta()).isEqualTo("ana.demo");
            assertThat(c.cveEstado()).isEqualTo("rechazada");
            assertThat(c.numProyectosActivos()).isEqualTo(1);
        });
        assertThat(d.kpi().numAlertas()).as("2 de estatus + 1 de conexión").isEqualTo(3);
        org.mockito.ArgumentCaptor<Instant> vence = org.mockito.ArgumentCaptor.forClass(Instant.class);
        org.mockito.Mockito.verify(repo).conexionesPendientes(org.mockito.ArgumentMatchers.isNull(), vence.capture());
        assertThat(vence.getValue()).as("30 días antes de ahora").isEqualTo(RELOJ.instant().minus(java.time.Duration.ofDays(30)));
    }

    @Test
    void elJefeVeLosEstatusQueNoSalieronConHoyDiaYHoraLimite() {
        sesion("jefa.demo", "ROLE_JEFE");
        equipoDemo(null);
        mx.gob.imss.mssice.equipo.projection.EnvioNoSalioProjection n = mock(mx.gob.imss.mssice.equipo.projection.EnvioNoSalioProjection.class);
        org.mockito.BDDMockito.given(n.getIdProyecto()).willReturn(5L);
        org.mockito.BDDMockito.given(n.getNomProyecto()).willReturn("Portal (demo)");
        org.mockito.BDDMockito.given(n.getNomCuenta()).willReturn("Ana (demo)");
        org.mockito.BDDMockito.given(n.getCveMotivo()).willReturn("error");
        org.mockito.BDDMockito.given(n.getStpIntento()).willReturn(Instant.parse("2026-12-18T16:00:00Z"));
        org.mockito.BDDMockito.given(repo.enviosNoSalieron(isNull(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                anyString(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).willReturn(List.of(n));

        ResumenEquipoDto d = (ResumenEquipoDto) servicio.resumen().getData();

        assertThat(d.alertas().noSalieron()).singleElement().satisfies(a -> {
            assertThat(a.idProyecto()).isEqualTo(5L);
            assertThat(a.cveMotivo()).isEqualTo("error");
        });
        assertThat(d.kpi().numAlertas()).as("2 de estatus + 1 que no salió").isEqualTo(3);
        // RELOJ: lunes 21/12/2026 10:00 en la Ciudad de México.
        verify(repo).enviosNoSalieron(isNull(), org.mockito.ArgumentMatchers.eq(RELOJ.instant().minus(java.time.Duration.ofDays(7))),
                org.mockito.ArgumentMatchers.eq(java.time.LocalDate.of(2026, 12, 21)), org.mockito.ArgumentMatchers.eq("0"),
                org.mockito.ArgumentMatchers.eq("09:45"), org.mockito.ArgumentMatchers.eq(ZonedDateTime.of(2026, 12, 21, 0, 0, 0, 0, ZONA).toInstant()));
    }

    @Test
    void cercaDeLaMedianocheNoSeDaPorPerdidoNingunProgramado() {
        sesion("jefa.demo", "ROLE_JEFE");
        Clock casiMedianoche = Clock.fixed(ZonedDateTime.of(2026, 12, 21, 0, 10, 0, 0, ZONA).toInstant(), ZONA);
        servicio = new EquipoServiceImpl(repo, new HelpersResponseService(), casiMedianoche);
        equipoDemo(null);

        servicio.resumen();

        verify(repo).enviosNoSalieron(isNull(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(java.time.LocalDate.of(2026, 12, 21)),
                org.mockito.ArgumentMatchers.eq("0"), isNull(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void elOperativoSoloConsultaLoSuyo() {
        sesion("ana.demo", "ROLE_OPERATIVO");
        equipoDemo("ana.demo");

        assertThat(servicio.resumen().getCode()).isEqualTo(200);

        verify(repo).proyectos(org.mockito.ArgumentMatchers.eq("ana.demo"), anyString());
        verify(repo).operativos("ana.demo");
        verify(repo).conexionesPendientes(org.mockito.ArgumentMatchers.eq("ana.demo"), org.mockito.ArgumentMatchers.any());
        verify(repo, never()).proyectos(isNull(), anyString());
    }

    @Test
    void elAvisoUsaElParametroDeHoras() {
        sesion("jefa.demo", "ROLE_JEFE");
        equipoDemo(null);
        given(repo.parametro("aviso_horas")).willReturn(Optional.of("4"));

        ResumenEquipoDto d = (ResumenEquipoDto) servicio.resumen().getData();

        assertThat(d.numAvisoHoras()).isEqualTo(4);
        assertThat(d.alertas().porEnviar()).as("faltan 8 horas, más que el aviso").isEmpty();
    }

    @Test
    void losEstadosCerradosLleganNormalizadosAlSql() {
        given(repo.parametro("tfs_estados_cerrados")).willReturn(Optional.of(" Closed , HECHO,,closed "));
        assertThat(servicio.estadosCerrados()).isEqualTo("closed,hecho");
        given(repo.parametro("tfs_estados_cerrados")).willReturn(Optional.empty());
        assertThat(servicio.estadosCerrados()).startsWith("closed,done,resolved,removed,cerrado").endsWith(",rechazado");
    }

    @Test
    void laTendenciaDeUnProyectoAjenoResponde404() {
        sesion("luis.demo", "ROLE_OPERATIVO");
        given(repo.proyectoVisible(3L, "luis.demo")).willReturn(false);

        ResponseServiceDto r = servicio.semanas(3L);

        assertThat(r.getCode()).isEqualTo(404);
        assertThat(r.getBusinessMessage()).isEqualTo("No existe el proyecto 3.");
        verify(repo, never()).semanas(3L);
    }

    @Test
    void unaFallaDeBaseSale500SinDetalle() {
        sesion("jefa.demo", "ROLE_JEFE");
        given(repo.proyectos(isNull(), anyString())).willThrow(new IllegalStateException("SQL roto"));

        ResponseServiceDto r = servicio.resumen();

        assertThat(r.getCode()).isEqualTo(500);
        assertThat(r.getBusinessMessage()).doesNotContain("SQL");
    }
}
