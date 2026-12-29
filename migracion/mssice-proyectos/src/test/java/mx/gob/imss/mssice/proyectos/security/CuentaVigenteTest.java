package mx.gob.imss.mssice.proyectos.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** Una baja cierra la sesión: el token de una cuenta que ya no está vigente no pasa, a lo más 30 s después. */
class CuentaVigenteTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AtomicReference<Instant> ahora = new AtomicReference<>(Instant.parse("2026-12-29T18:00:00Z"));
    private CuentaVigente validador;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void preparar() {
        ObjectProvider<JdbcTemplate> proveedor = mock(ObjectProvider.class);
        given(proveedor.getObject()).willReturn(jdbc);
        Clock reloj = new Clock() {
            @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId z) { return this; }
            @Override public Instant instant() { return ahora.get(); }
        };
        validador = new CuentaVigente(proveedor, reloj);
    }

    private static Jwt token(String usuario) {
        return Jwt.withTokenValue("t").header("alg", "none").subject(usuario).build();
    }

    private void vigente(boolean v) {
        given(jdbc.queryForObject(anyString(), eq(Boolean.class), eq((Object) "ana.demo"))).willReturn(v);
    }

    @Test
    void laCuentaVigentePasaYSeRecuerdaParaNoConsultarEnCadaPeticion() {
        vigente(true);
        assertThat(validador.validate(token("ana.demo")).hasErrors()).isFalse();
        assertThat(validador.validate(token("ana.demo")).hasErrors()).isFalse();
        verify(jdbc, times(1)).queryForObject(anyString(), eq(Boolean.class), eq((Object) "ana.demo"));
    }

    @Test
    void alDarDeBajaLaCuentaSuTokenDejaDePasarEnMenosDe30Segundos() {
        vigente(true);
        assertThat(validador.validate(token("ana.demo")).hasErrors()).isFalse();
        vigente(false);
        ahora.set(ahora.get().plusSeconds(29));
        assertThat(validador.validate(token("ana.demo")).hasErrors()).as("todavía recordada").isFalse();
        ahora.set(ahora.get().plusSeconds(1));
        assertThat(validador.validate(token("ana.demo")).getErrors())
                .singleElement().satisfies(e -> assertThat(e.getErrorCode()).isEqualTo("invalid_token"));
    }

    @Test
    void unaCuentaReactivadaEntraAlMomentoPorqueElNoVigenteNoSeRecuerda() {
        vigente(false);
        assertThat(validador.validate(token("ana.demo")).hasErrors()).isTrue();
        vigente(true);
        assertThat(validador.validate(token("ana.demo")).hasErrors()).isFalse();
    }

    @Test
    void sinBaseOSinUsuarioElTokenNoPasa() {
        given(jdbc.queryForObject(anyString(), eq(Boolean.class), eq((Object) "ana.demo")))
                .willThrow(new DataAccessResourceFailureException("sin base"));
        assertThat(validador.validate(token("ana.demo")).hasErrors()).isTrue();
        assertThat(validador.validate(Jwt.withTokenValue("t").header("alg", "none").claim("x", 1).build()).hasErrors()).isTrue();
    }
}
