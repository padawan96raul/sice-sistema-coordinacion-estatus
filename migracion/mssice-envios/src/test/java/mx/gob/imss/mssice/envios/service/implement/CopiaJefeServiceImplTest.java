package mx.gob.imss.mssice.envios.service.implement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import mx.gob.imss.mssice.envios.config.EnvioPropiedades;
import mx.gob.imss.mssice.envios.correo.Direccion;
import mx.gob.imss.mssice.envios.dto.CopiaJefeDto;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;
import mx.gob.imss.mssice.envios.helpers.HelpersResponseService;
import mx.gob.imss.mssice.envios.projection.DestinatarioProjection;
import mx.gob.imss.mssice.envios.repository.CorreoRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class CopiaJefeServiceImplTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T18:00:00Z");
    private final CorreoRepository repo = mock(CorreoRepository.class);
    private final EnvioPropiedades propiedades = new EnvioPropiedades(false, "smtp.ejemplo.mx", 25, "", "", false, 5000,
            "sice.demo@ejemplo.mx", "ejemplo.mx");
    private final CopiaJefeServiceImpl servicio = new CopiaJefeServiceImpl(repo, new HelpersResponseService(), propiedades,
            Clock.fixed(AHORA, ZoneOffset.UTC));

    private static DestinatarioProjection jefe(String nombre, String correo) {
        DestinatarioProjection f = mock(DestinatarioProjection.class);
        given(f.getNomDestinatario()).willReturn(nombre);
        given(f.getRefCorreo()).willReturn(correo);
        return f;
    }

    @BeforeEach
    void sesion() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject("jefa.demo").claim("roles", List.of("ROLE_JEFE")).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_JEFE"))));
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void sinParametrosVaEncendidaALosJefesConCorreo() {
        List<DestinatarioProjection> jefes = List.of(jefe("Jefa (demo)", "jefa.demo@ejemplo.mx"));
        given(repo.correosJefes()).willReturn(jefes);
        CopiaJefeDto d = (CopiaJefeDto) servicio.consultar().getData();
        assertThat(d.indActiva()).isTrue();
        assertThat(d.refPara()).isNull();
        assertThat(d.destinatarios()).containsExactly("Jefa (demo) <jefa.demo@ejemplo.mx>");
        assertThat(d.avisos()).isEmpty();
    }

    @Test
    void apagadaYConListaAvisaLoQueNoSePuedeEnviar() {
        given(repo.parametro(CopiaJefe.ACTIVA)).willReturn(Optional.of("0"));
        given(repo.parametro(CopiaJefe.PARA)).willReturn(Optional.of("jefa.demo@ejemplo.mx, otro.demo@externo.mx"));
        CopiaJefeDto d = (CopiaJefeDto) servicio.consultar().getData();
        assertThat(d.indActiva()).isFalse();
        assertThat(d.destinatarios()).containsExactly("jefa.demo@ejemplo.mx", "otro.demo@externo.mx");
        assertThat(d.avisos()).anyMatch(a -> a.contains("otro.demo@externo.mx")).anyMatch(a -> a.contains("apagada"));
        verify(repo, never()).correosJefes();
    }

    @Test
    void sinJefesConCorreoLoAvisa() {
        CopiaJefeDto d = (CopiaJefeDto) servicio.consultar().getData();
        assertThat(d.destinatarios()).isEmpty();
        assertThat(d.avisos()).anyMatch(a -> a.contains("Ningún jefe tiene correo"));
    }

    @Test
    void guardaNormalizadoYConAuditoria() {
        ResponseServiceDto r = servicio.guardar(new CopiaJefeDto(true, " Jefa.Demo@Ejemplo.mx; jefa.demo@ejemplo.mx  sub.demo@ejemplo.mx", null, null));
        assertThat(r.getCode()).isEqualTo(200);
        verify(repo).guardarParametro(CopiaJefe.ACTIVA, "1", "jefa.demo", AHORA);
        verify(repo).guardarParametro(CopiaJefe.PARA, "jefa.demo@ejemplo.mx, sub.demo@ejemplo.mx", "jefa.demo", AHORA);
    }

    @Test
    void listaVaciaGuardaNuloYApagadaGuardaCero() {
        servicio.guardar(new CopiaJefeDto(false, "  ", null, null));
        verify(repo).guardarParametro(CopiaJefe.ACTIVA, "0", "jefa.demo", AHORA);
        verify(repo).guardarParametro(eq(CopiaJefe.PARA), isNull(), eq("jefa.demo"), eq(AHORA));
    }

    @Test
    void rechazaSinIndicadorYCorreosMalos() {
        assertThat(servicio.guardar(new CopiaJefeDto(null, null, null, null)).getErrorCode()).isEqualTo("COPIA_INVALIDA");
        ResponseServiceDto r = servicio.guardar(new CopiaJefeDto(true, "jefa.demo@ejemplo.mx, no-es-correo", null, null));
        assertThat(r.getCode()).isEqualTo(400);
        assertThat(r.getErrorCode()).isEqualTo("CORREO_INVALIDO");
        assertThat(r.getBusinessMessage()).contains("no-es-correo");
        verify(repo, never()).guardarParametro(anyString(), any(), anyString(), any());
    }

    @Test
    void elCorreoLlevaAlJefeAlFinalDeCcSinRepetir() {
        DestinatarioProjection para = mock(DestinatarioProjection.class);
        given(para.getCveTipo()).willReturn("para");
        given(para.getRefCorreo()).willReturn("lider.demo@ejemplo.mx");
        DestinatarioProjection cc = mock(DestinatarioProjection.class);
        given(cc.getCveTipo()).willReturn("cc");
        given(cc.getRefCorreo()).willReturn("copia.demo@ejemplo.mx");
        List<Direccion> p = new java.util.ArrayList<>();
        List<Direccion> c = new java.util.ArrayList<>();
        PreparadorCorreo.repartir(List.of(para, cc), new Direccion(null, "ana.demo@ejemplo.mx"), p, c,
                List.of(new Direccion("Jefa (demo)", "jefa.demo@ejemplo.mx"), new Direccion(null, "LIDER.demo@ejemplo.mx"),
                        new Direccion(null, "ana.demo@ejemplo.mx")));
        assertThat(p).extracting(Direccion::correo).containsExactly("lider.demo@ejemplo.mx");
        assertThat(c).extracting(Direccion::texto).containsExactly("copia.demo@ejemplo.mx", "Jefa (demo) <jefa.demo@ejemplo.mx>");
    }
}
