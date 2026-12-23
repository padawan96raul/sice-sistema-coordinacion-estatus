package mx.gob.imss.mssice.tfs.service.implement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.util.Optional;
import mx.gob.imss.mssice.tfs.config.TfsPropiedades;
import mx.gob.imss.mssice.tfs.dto.ResponseServiceDto;
import mx.gob.imss.mssice.tfs.dto.SincronizacionTfsDto;
import mx.gob.imss.mssice.tfs.dto.SolicitudSincronizacionTfsDto;
import mx.gob.imss.mssice.tfs.helpers.HelpersResponseService;
import mx.gob.imss.mssice.tfs.repository.ProyectoTfsRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/** Reglas del periodo de sincronización sin base: validación, auditoría y lectura del parámetro. */
class SincronizacionTfsServiceImplTest {

    private final ProyectoTfsRepository repo = mock(ProyectoTfsRepository.class);
    private final SincronizacionTfsServiceImpl servicio = new SincronizacionTfsServiceImpl(repo, new HelpersResponseService(),
            new TfsPropiedades(true, "token-de-prueba", "5.0", "tfs.ejemplo.mx", 5000), false);

    @BeforeEach
    void sesion() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject("jefa.demo").build();
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(jwt, null, "ROLE_JEFE"));
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void sinFilaValeSesentaYAvisaQueElProgramadorEstaApagado() {
        given(repo.minutosSincronizacion()).willReturn(Optional.empty());
        SincronizacionTfsDto d = (SincronizacionTfsDto) servicio.consultar().getData();
        assertThat(d.getNumMinutos()).isEqualTo(60);
        assertThat(d.getIndConfigurado()).isFalse();
        assertThat(d.getIndProgramador()).isFalse();
        assertThat(d.getIndTfsHabilitado()).isTrue();
    }

    @Test
    void interpretaElParametroIgualQueElProgramador() {
        assertThat(SincronizacionTfsServiceImpl.interpretarMinutos(Optional.of(" 15 "))).isEqualTo(15);
        assertThat(SincronizacionTfsServiceImpl.interpretarMinutos(Optional.of("cada hora"))).isEqualTo(60);
        assertThat(SincronizacionTfsServiceImpl.interpretarMinutos(Optional.of("-3"))).isZero();
        assertThat(SincronizacionTfsServiceImpl.interpretarMinutos(Optional.of(""))).isEqualTo(60);
    }

    @Test
    void guardaConElUsuarioDelToken() {
        given(repo.minutosSincronizacion()).willReturn(Optional.of("0"));
        ResponseServiceDto r = servicio.guardar(new SolicitudSincronizacionTfsDto(BigDecimal.ZERO));
        assertThat(r.getCode()).isEqualTo(200);
        assertThat(r.getBusinessMessage()).contains("antes de cada envío");
        verify(repo).guardarParametro(eq("tfs_sync_minutos"), eq("0"), eq("jefa.demo"), any());
    }

    @Test
    void rechazaFueraDeRangoSinGuardar() {
        for (String m : new String[] {null, "-1", "1441", "2.5", "99999999999"}) {
            ResponseServiceDto r = servicio.guardar(new SolicitudSincronizacionTfsDto(m == null ? null : new BigDecimal(m)));
            assertThat(r.getCode()).isEqualTo(400);
            assertThat(r.getErrorCode()).isEqualTo("MINUTOS_INVALIDOS");
        }
        assertThat(servicio.guardar(null).getCode()).isEqualTo(400);
        assertThat(SincronizacionTfsServiceImpl.entero(new BigDecimal("15.0"))).isEqualTo(15);
        verify(repo, never()).guardarParametro(anyString(), anyString(), anyString(), any());
    }
}
