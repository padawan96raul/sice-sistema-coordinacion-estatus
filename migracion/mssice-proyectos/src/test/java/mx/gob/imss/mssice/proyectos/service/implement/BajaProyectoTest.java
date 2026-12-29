package mx.gob.imss.mssice.proyectos.service.implement;

import mx.gob.imss.mssice.proyectos.dto.ResponseServiceDto;
import mx.gob.imss.mssice.proyectos.entity.ProyectoEntity;
import mx.gob.imss.mssice.proyectos.helpers.HelpersResponseService;
import mx.gob.imss.mssice.proyectos.helpers.ProyectoMapper;
import mx.gob.imss.mssice.proyectos.repository.DestinatarioRepository;
import mx.gob.imss.mssice.proyectos.repository.DiaEnvioRepository;
import mx.gob.imss.mssice.proyectos.repository.IntegranteRepository;
import mx.gob.imss.mssice.proyectos.repository.ProyectoRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Al dar de baja un proyecto, nada vigente queda colgando de él (29/12/2026). */
class BajaProyectoTest {

    private final ProyectoRepository proyectos = mock(ProyectoRepository.class);
    private final DestinatarioRepository destinatarios = mock(DestinatarioRepository.class);
    private final DiaEnvioRepository dias = mock(DiaEnvioRepository.class);
    private final IntegranteRepository integrantes = mock(IntegranteRepository.class);
    private ProyectoServiceImpl servicio;

    @BeforeEach
    void preparar() {
        servicio = new ProyectoServiceImpl(proyectos, destinatarios, dias, integrantes, new ProyectoMapper(), new HelpersResponseService());
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject("ana.demo").claim("roles", List.of("ROLE_OPERATIVO")).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_OPERATIVO"))));
        ProyectoEntity p = new ProyectoEntity();
        p.setIdProyecto(7L);
        p.setIdCuenta(3L);
        given(proyectos.findByIdProyectoAndStpBajaIsNull(7L)).willReturn(Optional.of(p));
        given(proyectos.cveCuenta(3L)).willReturn(Optional.of("ana.demo"));
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void laBajaDelProyectoDaDeBajaSusDestinatariosIntegrantesYDiasConLaMismaHora() {
        ResponseServiceDto r = servicio.darDeBaja(7L);

        assertThat(r.getCode()).isEqualTo(200);
        ArgumentCaptor<ProyectoEntity> p = ArgumentCaptor.forClass(ProyectoEntity.class);
        verify(proyectos).saveAndFlush(p.capture());
        Instant baja = p.getValue().getStpBaja();
        assertThat(baja).isNotNull();
        assertThat(p.getValue().getCveUsuarioBaja()).isEqualTo("ana.demo");
        verify(destinatarios).darDeBajaPorProyecto(7L, "ana.demo", baja);
        verify(integrantes).darDeBajaPorProyecto(7L, "ana.demo", baja);
        verify(dias).darDeBajaPorProyecto(7L, "ana.demo", baja);
    }

    @Test
    void elProyectoDeOtroNoSeTocaNiSusDestinatarios() {
        given(proyectos.cveCuenta(3L)).willReturn(Optional.of("luis.demo"));

        assertThat(servicio.darDeBaja(7L).getCode()).isEqualTo(404);
        verify(proyectos, never()).saveAndFlush(any());
        verify(destinatarios, never()).darDeBajaPorProyecto(anyLong(), anyString(), any());
    }
}
