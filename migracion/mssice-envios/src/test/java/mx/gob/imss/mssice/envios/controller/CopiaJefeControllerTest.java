package mx.gob.imss.mssice.envios.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import mx.gob.imss.mssice.envios.dto.CopiaJefeDto;
import mx.gob.imss.mssice.envios.exception.IntentionalException;
import mx.gob.imss.mssice.envios.helpers.HelpersResponseService;
import mx.gob.imss.mssice.envios.security.SecurityConfig;
import mx.gob.imss.mssice.envios.service.CopiaJefeService;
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

/** Capa web de la copia al jefe: service mockeado, token simulado, seguridad real (SecurityConfig). */
@WebMvcTest(CopiaJefeController.class)
@Import({SecurityConfig.class, HelpersResponseService.class})
class CopiaJefeControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean CopiaJefeService copiaJefeService;
    @Autowired HelpersResponseService helpers;

    private static RequestPostProcessor tokenCon(String rol) {
        return jwt().jwt(j -> j.subject("jefa.demo")).authorities(new SimpleGrantedAuthority(rol));
    }

    @Test
    void elJefeLeeEnSnakeCase() throws Exception {
        given(copiaJefeService.consultar()).willReturn(helpers.buildExito("Consulta exitosa.",
                new CopiaJefeDto(true, null, List.of("Jefa (demo) <jefa.demo@ejemplo.mx>"), List.of())));
        mockMvc.perform(get("/v1/copia-jefe").with(tokenCon("ROLE_JEFE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ind_activa").value(true))
                .andExpect(jsonPath("$.data.destinatarios[0]").value("Jefa (demo) <jefa.demo@ejemplo.mx>"))
                .andExpect(jsonPath("$.data.ref_para").doesNotExist());
    }

    @Test
    void elJefeGuardaYElCuerpoLlega() throws Exception {
        given(copiaJefeService.guardar(any())).willReturn(helpers.buildExito("Se guardó la copia al jefe de área.", null));
        mockMvc.perform(put("/v1/copia-jefe").with(tokenCon("ROLE_JEFE")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ind_activa\":false,\"ref_para\":\"jefa.demo@ejemplo.mx\"}"))
                .andExpect(status().isOk());
        ArgumentCaptor<CopiaJefeDto> c = ArgumentCaptor.forClass(CopiaJefeDto.class);
        verify(copiaJefeService).guardar(c.capture());
        assertThat(c.getValue().indActiva()).isFalse();
        assertThat(c.getValue().refPara()).isEqualTo("jefa.demo@ejemplo.mx");
    }

    @Test
    void elOperativoNiLeeNiGuarda() throws Exception {
        mockMvc.perform(get("/v1/copia-jefe").with(tokenCon("ROLE_OPERATIVO"))).andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/copia-jefe").with(tokenCon("ROLE_OPERATIVO")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(copiaJefeService);
    }

    @Test
    void sinTokenResponde401() throws Exception {
        mockMvc.perform(get("/v1/copia-jefe")).andExpect(status().isUnauthorized());
        verifyNoInteractions(copiaJefeService);
    }

    @Test
    void propagaEl400DelService() throws Exception {
        given(copiaJefeService.guardar(any())).willReturn(helpers.buildIntentionalException(
                new IntentionalException("No son correos válidos: x.", HttpStatus.BAD_REQUEST, "CORREO_INVALIDO")));
        mockMvc.perform(put("/v1/copia-jefe").with(tokenCon("ROLE_JEFE")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ind_activa\":true,\"ref_para\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("CORREO_INVALIDO"));
    }
}
