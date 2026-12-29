package mx.gob.imss.mssice.cuentas.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import mx.gob.imss.mssice.cuentas.dto.ConexionDto;
import mx.gob.imss.mssice.cuentas.dto.ConexionSolicitudDto;
import mx.gob.imss.mssice.cuentas.exception.IntentionalException;
import mx.gob.imss.mssice.cuentas.helpers.HelpersResponseService;
import mx.gob.imss.mssice.cuentas.security.DecodificadorTokens;
import mx.gob.imss.mssice.cuentas.security.ListaNegraTokens;
import mx.gob.imss.mssice.cuentas.security.SecurityConfig;
import mx.gob.imss.mssice.cuentas.service.ConexionService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** «Mi conexión»: operativo y jefe, cada quien la suya; la contraseña nunca regresa. */
@WebMvcTest(ConexionController.class)
@Import({SecurityConfig.class, DecodificadorTokens.class, ListaNegraTokens.class, HelpersResponseService.class})
class ConexionControllerTest {

    @Autowired MockMvc mvc;
    @Autowired HelpersResponseService helpers;
    @MockitoBean ConexionService servicio;

    private static RequestPostProcessor token(String rol) {
        return jwt().jwt(j -> j.subject("ana.demo")).authorities(new SimpleGrantedAuthority(rol));
    }

    @Test
    void elJefeTambienConsultaLaSuya() throws Exception {
        given(servicio.consultar()).willReturn(helpers.buildExito("Consulta exitosa.",
                ConexionDto.builder().refUsuario("jefa.demo").indCapturada(true).indPedir(true).indVencida(true).numDias(31).build()));
        mvc.perform(get("/v1/mi-conexion").with(token("ROLE_JEFE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ref_usuario").value("jefa.demo"))
                .andExpect(jsonPath("$.data.ind_vencida").value(true))
                .andExpect(jsonPath("$.data.ind_pedir").value(true))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.ref_cifrado").doesNotExist());
    }

    @Test
    void guardarLlegaCompletoAlServicio() throws Exception {
        given(servicio.guardar(any())).willReturn(helpers.buildExito("Se guardó.", ConexionDto.builder().indCapturada(true).build()));
        mvc.perform(put("/v1/mi-conexion").with(token("ROLE_OPERATIVO")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ref_usuario\":\"ana.demo\",\"password\":\"Demo-1234\"}"))
                .andExpect(status().isOk());
        ArgumentCaptor<ConexionSolicitudDto> c = ArgumentCaptor.forClass(ConexionSolicitudDto.class);
        org.mockito.Mockito.verify(servicio).guardar(c.capture());
        assertThat(c.getValue().getRefUsuario()).isEqualTo("ana.demo");
        assertThat(c.getValue().getPassword()).isEqualTo("Demo-1234");
        assertThat(c.getValue().toString()).doesNotContain("Demo-1234");
    }

    @Test
    void propagaEl400DelServicio() throws Exception {
        given(servicio.guardar(any())).willReturn(helpers.buildIntentionalException(
                new IntentionalException("Escribe tu contraseña del Instituto.", HttpStatus.BAD_REQUEST)));
        mvc.perform(put("/v1/mi-conexion").with(token("ROLE_OPERATIVO")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.businessMessage").value("Escribe tu contraseña del Instituto."));
    }

    @Test
    void sinTokenResponde401() throws Exception {
        mvc.perform(get("/v1/mi-conexion")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/v1/mi-conexion")).andExpect(status().isUnauthorized());
    }

    @Test
    void quitarMiContrasenaLaPideDeNuevo() throws Exception {
        given(servicio.quitar()).willReturn(helpers.buildExito("Se quitó tu contraseña del Instituto.",
                ConexionDto.builder().refUsuario("ana.demo").indCapturada(false).indPedir(true).build()));
        mvc.perform(delete("/v1/mi-conexion").with(token("ROLE_OPERATIVO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ind_capturada").value(false))
                .andExpect(jsonPath("$.data.ind_pedir").value(true));
        org.mockito.Mockito.verify(servicio).quitar();
    }

    @Test
    void sinRolDeSiceResponde403() throws Exception {
        mvc.perform(get("/v1/mi-conexion").with(token("ROLE_OTRO"))).andExpect(status().isForbidden());
    }
}
