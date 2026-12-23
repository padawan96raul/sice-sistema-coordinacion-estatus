package mx.gob.imss.mssice.envios.service.implement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import mx.gob.imss.mssice.envios.dto.FrasesDto;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;
import mx.gob.imss.mssice.envios.helpers.HelpersResponseService;
import mx.gob.imss.mssice.envios.projection.FraseProjection;
import mx.gob.imss.mssice.envios.repository.CorreoRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class FraseServiceImplTest {

    private static final Instant AHORA = Instant.parse("2026-12-21T18:00:00Z");
    private final CorreoRepository repo = mock(CorreoRepository.class);
    private final FraseServiceImpl servicio = new FraseServiceImpl(repo, new HelpersResponseService(), Clock.fixed(AHORA, ZoneOffset.UTC));

    private static void sesion(String usuario, String rol) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject(usuario).claim("roles", List.of(rol)).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority(rol))));
    }

    private static FraseProjection frase(String tipo, String texto) {
        FraseProjection f = mock(FraseProjection.class);
        given(f.getCveTipo()).willReturn(tipo);
        given(f.getDesFrase()).willReturn(texto);
        return f;
    }

    @BeforeEach
    void datos() {
        sesion("jefa.demo", "ROLE_JEFE");
        given(repo.insertarFrase(anyString(), anyInt(), anyString(), anyString(), any())).willReturn(1);
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void sinFrasesGuardadas_sonLasDeLa413() {
        sesion("ana.demo", "ROLE_OPERATIVO");
        ResponseServiceDto r = servicio.consultar();
        FrasesDto d = (FrasesDto) r.getData();
        assertThat(d.indPredeterminadas()).isTrue();
        assertThat(d.indEditable()).isFalse();
        assertThat(d.tarea()).contains("Asistencia a Dailys toda la semana").hasSize(8);
        assertThat(d.observacion()).contains("{dias_daily}\\nHorario de {horario}");
        assertThat(d.nota()).hasSize(2);
    }

    @Test
    void conFrasesGuardadas_mandaLoGuardadoAunqueUnTipoQuedeVacio() {
        given(repo.hayFrasesGuardadas()).willReturn(true);
        List<FraseProjection> guardadas = List.of(frase("tarea", "UX (demo)"), frase("nota", "Nota (demo)"));
        given(repo.frases()).willReturn(guardadas);
        FrasesDto d = (FrasesDto) servicio.consultar().getData();
        assertThat(d.indPredeterminadas()).isFalse();
        assertThat(d.indEditable()).isTrue();
        assertThat(d.tarea()).containsExactly("UX (demo)");
        assertThat(d.observacion()).isEmpty();
        assertThat(d.nota()).containsExactly("Nota (demo)");
    }

    @Test
    void laPrimeraVez_guardaLosTresTiposYLosQueNoVinieronConservanLasDeLa413() {
        ResponseServiceDto r = servicio.guardar(new FrasesDto(Arrays.asList(" UX ", "", "UX", "Pruebas"), null, List.of(), null, null));

        assertThat(r.getCode()).isEqualTo(200);
        var orden = inOrder(repo);
        orden.verify(repo).bloquearFrases(); // antes de leer lo actual
        orden.verify(repo).hayFrasesGuardadas();
        verify(repo).insertarFrase("tarea", 0, "UX", "jefa.demo", AHORA);
        verify(repo).insertarFrase("tarea", 1, "Pruebas", "jefa.demo", AHORA); // sin vacías ni repetidas
        verify(repo).insertarFrase("observacion", 0, "{dias_daily}\\nHorario de {horario}", "jefa.demo", AHORA);
        verify(repo).insertarFrase("observacion", 6, "Sin bloqueos", "jefa.demo", AHORA);
        verify(repo).darDeBajaFrases("nota", AHORA, "jefa.demo");
        verify(repo, never()).insertarFrase(eq("nota"), anyInt(), anyString(), anyString(), any()); // vacía a propósito
    }

    @Test
    void despues_soloReemplazaLosTiposQueCambiaron() {
        given(repo.hayFrasesGuardadas()).willReturn(true);
        List<FraseProjection> guardadas = List.of(frase("tarea", "UX"), frase("observacion", "Sin bloqueos"));
        given(repo.frases()).willReturn(guardadas);
        servicio.guardar(new FrasesDto(List.of("UX"), List.of("Sin bloqueos", "En espera"), null, null, null));

        verify(repo, never()).darDeBajaFrases(eq("tarea"), any(), anyString());
        verify(repo, never()).darDeBajaFrases(eq("nota"), any(), anyString());
        verify(repo).darDeBajaFrases("observacion", AHORA, "jefa.demo");
        verify(repo).insertarFrase("observacion", 1, "En espera", "jefa.demo", AHORA);
    }

    @Test
    void unaFraseMuyLargaOMuchasResponden400SinTocarNada() {
        ResponseServiceDto r = servicio.guardar(new FrasesDto(null, List.of("ok", "x".repeat(1001)), null, null, null));
        assertThat(r.getCode()).isEqualTo(400);
        assertThat(r.getBusinessMessage()).isEqualTo("Observaciones, frase 2: admite hasta 1000 caracteres.");

        List<String> muchas = new ArrayList<>();
        for (int i = 0; i < 101; i++) muchas.add("Frase " + i);
        assertThat(servicio.guardar(new FrasesDto(muchas, null, null, null, null)).getBusinessMessage())
                .isEqualTo("Tareas: admite hasta 100 frases.");
        assertThat(servicio.guardar(null).getCode()).isEqualTo(400);
        verify(repo, never()).bloquearFrases();
        verify(repo, never()).darDeBajaFrases(anyString(), any(), anyString());
    }

    @Test
    void unTipoQueFaltaEnElCatalogoEsUn500() {
        given(repo.hayFrasesGuardadas()).willReturn(true);
        given(repo.frases()).willReturn(Collections.emptyList());
        given(repo.insertarFrase(eq("nota"), anyInt(), anyString(), anyString(), any())).willReturn(0);
        assertThat(servicio.guardar(new FrasesDto(null, null, List.of("Nota (demo)"), null, null)).getCode()).isEqualTo(500);
    }
}
