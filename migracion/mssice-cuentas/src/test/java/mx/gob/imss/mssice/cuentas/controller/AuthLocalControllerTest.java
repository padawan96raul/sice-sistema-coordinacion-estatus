package mx.gob.imss.mssice.cuentas.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import mx.gob.imss.mssice.cuentas.contrasena.ContrasenasLocales;
import mx.gob.imss.mssice.cuentas.contrasena.ModoAutenticacion;
import mx.gob.imss.mssice.cuentas.entity.CredencialEntity;
import mx.gob.imss.mssice.cuentas.entity.CuentaEntity;
import mx.gob.imss.mssice.cuentas.exception.IntentionalException;
import mx.gob.imss.mssice.cuentas.helpers.HelpersResponseService;
import mx.gob.imss.mssice.cuentas.repository.CredencialRepository;
import mx.gob.imss.mssice.cuentas.repository.ConexionRepository;
import mx.gob.imss.mssice.cuentas.repository.CuentaRepository;
import mx.gob.imss.mssice.cuentas.security.DecodificadorTokens;
import mx.gob.imss.mssice.cuentas.security.EmisorToken;
import mx.gob.imss.mssice.cuentas.security.ListaNegraTokens;
import mx.gob.imss.mssice.cuentas.security.SecurityConfig;
import mx.gob.imss.mssice.cuentas.service.implement.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Modo servidor del equipo (SICE_AUTENTICACION=local): contrasenas de SICE reales (BCrypt) sobre una tabla simulada en memoria.
 */
@WebMvcTest(AuthController.class)
@TestPropertySource(properties = "SICE_AUTENTICACION=local")
@Import({SecurityConfig.class, AuthServiceImpl.class, EmisorToken.class, DecodificadorTokens.class, ListaNegraTokens.class,
        HelpersResponseService.class, ModoAutenticacion.class, ContrasenasLocales.class, AuthLocalControllerTest.Transacciones.class})
class AuthLocalControllerTest {

    @TestConfiguration
    static class Transacciones {
        @Bean
        TransactionTemplate transactionTemplate() {
            return new TransactionTemplate(mock(PlatformTransactionManager.class));
        }
    }

    @Autowired MockMvc mvc;
    @Autowired DecodificadorTokens decodificadores;
    @Autowired ContrasenasLocales contrasenas;
    @MockitoBean CuentaRepository cuentas;
    @MockitoBean ConexionRepository conexiones;
    @MockitoBean org.springframework.jdbc.core.JdbcTemplate jdbc;
    @MockitoBean CredencialRepository credenciales;

    private final Map<Long, CredencialEntity> tabla = new HashMap<>();

    @BeforeEach
    void tablaEnMemoria() throws IntentionalException {
        // La cuenta del token sigue vigente (CuentaVigente lo consulta en la base).
        given(jdbc.queryForObject(anyString(), eq(Boolean.class), org.mockito.ArgumentMatchers.<Object>any())).willReturn(true);
        given(credenciales.findByIdCuenta(anyLong())).willAnswer(i -> Optional.ofNullable(tabla.get(i.<Long>getArgument(0))));
        given(credenciales.save(any())).willAnswer(i -> {
            CredencialEntity c = i.getArgument(0);
            tabla.put(c.getIdCuenta(), c);
            return c;
        });
        given(cuentas.consultarPorUsuario("ana.demo")).willReturn(Optional.of(CuentaDemo.operativa("ana.demo")));
        given(cuentas.consultarPorUsuario("luis.demo")).willReturn(Optional.empty());
        contrasenas.establecer(1L, "Temporal123", true, "jefa.demo");
    }

    private String login(String usuario, String password) {
        return "{\"usuario\":\"" + usuario + "\",\"password\":\"" + password + "\"}";
    }

    private String entrar(String password) throws Exception {
        return mvc.perform(post("/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("ana.demo", password)))
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void elModoLocalAbreElRegistro() throws Exception {
        mvc.perform(get("/v1/auth/modo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respuesta.modo").value("local"))
                .andExpect(jsonPath("$.respuesta.registroAbierto").value(true));
    }

    @Test
    void conContrasenaTemporalEntraSinRolesHastaCambiarla() throws Exception {
        String cuerpo = entrar("Temporal123");
        assertThat(JsonPath.<Boolean>read(cuerpo, "$.respuesta.primerAcceso")).isTrue();
        String access = JsonPath.read(cuerpo, "$.respuesta.accessToken");
        Jwt jwt = decodificadores.access().decode(access);
        assertThat(jwt.getClaims()).doesNotContainKey("roles");

        String cambio = mvc.perform(post("/v1/auth/contrasena").header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"passwordActual\":\"Temporal123\",\"passwordNueva\":\"MiClave2026\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<Boolean>read(cambio, "$.respuesta.primerAcceso")).isFalse();
        Jwt nuevo = decodificadores.access().decode(JsonPath.read(cambio, "$.respuesta.accessToken"));
        assertThat(nuevo.getClaimAsStringList("roles")).containsExactly("ROLE_OPERATIVO");
        assertThat(tabla.get(1L).getIndCambiar()).isFalse();

        // El token temporal quedo revocado y la contrasena vieja ya no sirve.
        mvc.perform(get("/v1/auth/perfil").header("Authorization", "Bearer " + access)).andExpect(status().isUnauthorized());
        assertThat(JsonPath.<Integer>read(entrar("Temporal123"), "$.code")).isEqualTo(401);
        assertThat(JsonPath.<Boolean>read(entrar("MiClave2026"), "$.respuesta.primerAcceso")).isFalse();
    }

    @Test
    void contrasenaNuevaDebilSeRechaza() throws Exception {
        String access = JsonPath.read(entrar("Temporal123"), "$.respuesta.accessToken");
        mvc.perform(post("/v1/auth/contrasena").header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"passwordActual\":\"Temporal123\",\"passwordNueva\":\"corta\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("La contraseña debe tener de 8 a 72 caracteres, con al menos una letra y un número."));
    }

    @Test
    void cincoIntentosFallidosBloqueanAunConLaCorrecta() throws Exception {
        for (int i = 0; i < 4; i++)
            assertThat(JsonPath.<String>read(entrar("Mala12345"), "$.mensaje")).isEqualTo("Usuario o contraseña incorrectos.");
        assertThat(JsonPath.<String>read(entrar("Mala12345"), "$.mensaje")).startsWith("Tu cuenta se bloqueó");
        assertThat(JsonPath.<String>read(entrar("Temporal123"), "$.mensaje")).startsWith("Tu cuenta se bloqueó");
        verify(cuentas, never()).registrarAcceso(1L);
    }

    @Test
    void usuarioSinCuentaRecibeElMismoMensaje() throws Exception {
        mvc.perform(post("/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("luis.demo", "Temporal123")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensaje").value("Usuario o contraseña incorrectos."));
    }

    @Test
    void elRegistroQuedaPendienteConLaContrasenaDeLaPersona() throws Exception {
        given(cuentas.findByCveCuenta("luis.demo")).willReturn(Optional.empty());
        given(cuentas.idRolVigente("operativo")).willReturn(Optional.of(1));
        given(cuentas.saveAndFlush(any())).willAnswer(i -> {
            CuentaEntity c = i.getArgument(0);
            c.setIdCuenta(7L);
            return c;
        });
        mvc.perform(post("/v1/auth/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usuario\":\"Luis.Demo\",\"nombreCompleto\":\"Luis (demo)\",\"correo\":\"luis.demo@ejemplo.mx\",\"password\":\"MiClave2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estatus").value(true));
        verify(cuentas).saveAndFlush(org.mockito.ArgumentMatchers.argThat(c -> c.getIndPendiente() && "luis.demo".equals(c.getCveCuenta())));
        assertThat(tabla.get(7L).getIndCambiar()).isFalse();
        assertThat(tabla.get(7L).getRefHash()).startsWith("$2").doesNotContain("MiClave2026");
    }

    @Test
    void registroConUsuarioExistenteResponde409() throws Exception {
        CuentaEntity existente = new CuentaEntity();
        existente.setCveCuenta("ana.demo");
        given(cuentas.findByCveCuenta("ana.demo")).willReturn(Optional.of(existente));
        given(cuentas.idRolVigente("operativo")).willReturn(Optional.of(1));
        mvc.perform(post("/v1/auth/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usuario\":\"ana.demo\",\"nombreCompleto\":\"Ana (demo)\",\"password\":\"MiClave2026\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void solicitarUnaCuentaDadaDeBajaLaReactivaSinSuContrasenaDelInstituto() throws Exception {
        CuentaEntity deBaja = new CuentaEntity();
        deBaja.setIdCuenta(5L);
        deBaja.setCveCuenta("ana.demo");
        deBaja.setStpBaja(java.time.Instant.parse("2026-12-20T10:00:00Z"));
        deBaja.setCveUsuarioBaja("jefa.demo");
        given(cuentas.findByCveCuenta("ana.demo")).willReturn(Optional.of(deBaja));
        given(cuentas.idRolVigente("operativo")).willReturn(Optional.of(1));
        given(cuentas.saveAndFlush(any())).willAnswer(i -> i.getArgument(0));
        mvc.perform(post("/v1/auth/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usuario\":\"ana.demo\",\"nombreCompleto\":\"Ana (demo)\",\"password\":\"MiClave2026\"}"))
                .andExpect(status().isOk());
        assertThat(deBaja.getStpBaja()).isNull();
        assertThat(deBaja.getIndPendiente()).isTrue();
        verify(conexiones).darDeBajaPorCuenta(org.mockito.ArgumentMatchers.eq(5L), org.mockito.ArgumentMatchers.eq("ana.demo"), any());
    }
}
