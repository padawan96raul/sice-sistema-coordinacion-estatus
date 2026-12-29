package mx.gob.imss.mssice.cuentas.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.Optional;
import mx.gob.imss.mssice.cuentas.contrasena.ContrasenasLocales;
import mx.gob.imss.mssice.cuentas.contrasena.ModoAutenticacion;
import mx.gob.imss.mssice.cuentas.directorio.DirectorioActivo;
import mx.gob.imss.mssice.cuentas.directorio.ResultadoDirectorio;
import mx.gob.imss.mssice.cuentas.exception.IntentionalException;
import mx.gob.imss.mssice.cuentas.helpers.HelpersResponseService;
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
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Login de punta a punta en la capa web: servicio, emisor, decodificadores y seguridad reales;
 * solo el Directorio Activo y la base estan simulados.
 */
@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, AuthServiceImpl.class, EmisorToken.class, DecodificadorTokens.class,
        ListaNegraTokens.class, HelpersResponseService.class, ModoAutenticacion.class})
class AuthControllerTest {

    @Autowired MockMvc mvc;
    @Autowired DecodificadorTokens decodificadores;
    @MockitoBean DirectorioActivo directorio;
    @MockitoBean CuentaRepository cuentas;
    @MockitoBean ConexionRepository conexiones;
    @MockitoBean org.springframework.jdbc.core.JdbcTemplate jdbc;
    @MockitoBean ContrasenasLocales contrasenas;
    @MockitoBean TransactionTemplate transaccion;

    @BeforeEach
    void cuentaDeAna() throws IntentionalException {
        // La cuenta del token sigue vigente (CuentaVigente lo consulta en la base).
        given(jdbc.queryForObject(anyString(), eq(Boolean.class), org.mockito.ArgumentMatchers.<Object>any())).willReturn(true);
        given(cuentas.consultarPorUsuario("ana.demo")).willReturn(Optional.of(CuentaDemo.operativa("ana.demo")));
        given(directorio.autenticar(eq("ana.demo"), anyString())).willReturn(ResultadoDirectorio.INVALIDO);
        given(directorio.autenticar("ana.demo", "correcta-demo")).willReturn(ResultadoDirectorio.VALIDO);
    }

    private String login(String usuario, String password) {
        return "{\"usuario\":\"" + usuario + "\",\"password\":\"" + password + "\"}";
    }

    private String entrar() throws Exception {
        return mvc.perform(post("/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("Ana.Demo ", "correcta-demo")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void entraConElSobreDelLoginYUnAccessConRolDeSice() throws Exception {
        String cuerpo = entrar();
        assertThat(JsonPath.<Boolean>read(cuerpo, "$.estatus")).isTrue();
        assertThat(JsonPath.<Integer>read(cuerpo, "$.code")).isEqualTo(200);
        assertThat(JsonPath.<String>read(cuerpo, "$.mensaje")).isNotBlank();
        assertThat(JsonPath.<Boolean>read(cuerpo, "$.respuesta.primerAcceso")).isFalse();
        assertThat(JsonPath.<Integer>read(cuerpo, "$.respuesta.expiresIn")).isEqualTo(900);

        Jwt access = decodificadores.access().decode(JsonPath.read(cuerpo, "$.respuesta.accessToken"));
        assertThat(access.getSubject()).isEqualTo("ana.demo");
        assertThat(access.getClaimAsStringList("roles")).containsExactly("ROLE_OPERATIVO");
        assertThat(access.getClaimAsString("iss")).isEqualTo("mssice-cuentas");

        Jwt refresh = decodificadores.refresh().decode(JsonPath.read(cuerpo, "$.respuesta.refreshToken"));
        assertThat(refresh.getClaims()).doesNotContainKey("roles");
        verify(cuentas).registrarAcceso(1L);
    }

    @Test
    void contrasenaIncorrectaResponde401SinMirarLaBase() throws Exception {
        mvc.perform(post("/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("ana.demo", "mala")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.estatus").value(false))
                .andExpect(jsonPath("$.mensaje").value("Usuario o contraseña incorrectos."))
                .andExpect(jsonPath("$.respuesta").isEmpty());
        verify(cuentas, never()).consultarPorUsuario(any());
    }

    @Test
    void contrasenaVaciaNoLlegaAlDirectorio() throws Exception {
        mvc.perform(post("/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("ana.demo", "  ")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(directorio);
    }

    @Test
    void usuarioConDominioSeRechazaConUnaExplicacion() throws Exception {
        mvc.perform(post("/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("IMSS\\\\ana.demo", "correcta-demo")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("Escribe tu usuario de red sin dominio, por ejemplo nombre.apellido."));
        verifyNoInteractions(directorio);
    }

    @Test
    void usuarioDeRedSinCuentaEnSiceResponde403() throws Exception {
        given(directorio.autenticar("luis.demo", "correcta-demo")).willReturn(ResultadoDirectorio.VALIDO);
        given(cuentas.consultarPorUsuario("luis.demo")).willReturn(Optional.empty());
        mvc.perform(post("/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("luis.demo", "correcta-demo")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensaje").value("Tu usuario de red no tiene cuenta en SICE. Pide el alta a tu jefe de área."));
    }

    @Test
    void cuentaPendienteDeAprobarResponde403() throws Exception {
        given(directorio.autenticar("eva.demo", "correcta-demo")).willReturn(ResultadoDirectorio.VALIDO);
        given(cuentas.consultarPorUsuario("eva.demo")).willReturn(Optional.of(
                new CuentaDemo(2L, "eva.demo", "Eva (demo)", null, "operativo", "Operativo", true)));
        mvc.perform(post("/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("eva.demo", "correcta-demo")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensaje").value("Tu cuenta de SICE espera la aprobación de tu jefe de área."));
    }

    @Test
    void usuarioBloqueadoEnElDirectorioSeExplica() throws Exception {
        given(directorio.autenticar("ana.demo", "otra")).willReturn(ResultadoDirectorio.BLOQUEADO);
        mvc.perform(post("/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("ana.demo", "otra")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensaje").value("Tu usuario de red está bloqueado. Pide el desbloqueo a Mesa de Servicio."));
    }

    @Test
    void directorioCaidoResponde503() throws Exception {
        given(directorio.autenticar("ana.demo", "correcta-demo")).willThrow(new IntentionalException(
                "El Directorio Activo no responde. Intenta de nuevo en unos minutos.", HttpStatus.SERVICE_UNAVAILABLE, "DIRECTORIO_NO_DISPONIBLE"));
        mvc.perform(post("/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("ana.demo", "correcta-demo")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value(503));
    }

    @Test
    void elPerfilSaleDelAccessYElRefreshNoSirveComoAccess() throws Exception {
        String cuerpo = entrar();
        String access = JsonPath.read(cuerpo, "$.respuesta.accessToken");
        String refresh = JsonPath.read(cuerpo, "$.respuesta.refreshToken");

        mvc.perform(get("/v1/auth/perfil").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respuesta.usuario").value("ana.demo"))
                .andExpect(jsonPath("$.respuesta.nombreCompleto").value("Ana (demo)"))
                .andExpect(jsonPath("$.respuesta.desRol").value("Operativo"));
        mvc.perform(get("/v1/auth/perfil").header("Authorization", "Bearer " + refresh))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void elRefreshRotaYSoloSirveUnaVez() throws Exception {
        String cuerpo = entrar();
        String refresh = JsonPath.read(cuerpo, "$.respuesta.refreshToken");
        String peticion = "{\"refreshToken\":\"" + refresh + "\"}";

        String renovado = mvc.perform(post("/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(peticion))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(renovado, "$.respuesta.refreshToken")).isNotEqualTo(refresh);

        mvc.perform(post("/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(peticion))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensaje").value("El token ha expirado o es inválido."));
    }

    @Test
    void unAccessNoSirveParaRenovar() throws Exception {
        String access = JsonPath.read(entrar(), "$.respuesta.accessToken");
        mvc.perform(post("/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"" + access + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void despuesDelLogoutElAccessQuedaRevocado() throws Exception {
        String access = JsonPath.read(entrar(), "$.respuesta.accessToken");
        mvc.perform(post("/v1/auth/logout").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk());
        mvc.perform(get("/v1/auth/perfil").header("Authorization", "Bearer " + access))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unTokenFirmadoConOtraLlaveSeRechaza() throws Exception {
        EmisorToken falso = new EmisorToken("otra-llave-de-prueba-de-32-caracteres-o-mas", "mssice-cuentas", 15, 20);
        String access = falso.emitirPar(CuentaDemo.operativa("ana.demo")).getAccessToken();
        mvc.perform(get("/v1/auth/perfil").header("Authorization", "Bearer " + access))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void conDirectorioElModoLoDiceYNoHayRegistroNiCambioDeContrasena() throws Exception {
        mvc.perform(get("/v1/auth/modo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respuesta.modo").value("directorio"))
                .andExpect(jsonPath("$.respuesta.registroAbierto").value(false));
        mvc.perform(post("/v1/auth/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usuario\":\"luis.demo\",\"nombreCompleto\":\"Luis (demo)\",\"password\":\"clave-demo-1\"}"))
                .andExpect(status().isNotFound());
        verifyNoInteractions(contrasenas);
    }
}
