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
import mx.gob.imss.mssice.envios.dto.FrasesDto;
import mx.gob.imss.mssice.envios.exception.IntentionalException;
import mx.gob.imss.mssice.envios.helpers.HelpersResponseService;
import mx.gob.imss.mssice.envios.security.SecurityConfig;
import mx.gob.imss.mssice.envios.service.FraseService;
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

/** Capa web de las frases: service mockeado, token simulado, seguridad real (SecurityConfig). */
@WebMvcTest(FraseController.class)
@Import({SecurityConfig.class, HelpersResponseService.class})
class FraseControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean FraseService fraseService;
    @Autowired HelpersResponseService helpers;

    private static RequestPostProcessor tokenCon(String rol) {
        return jwt().jwt(j -> j.subject("jefa.demo")).authorities(new SimpleGrantedAuthority(rol));
    }

    @Test
    void elOperativoLeeEnElSobreYEnSnakeCase() throws Exception {
        given(fraseService.consultar()).willReturn(helpers.buildExito("Consulta exitosa.",
                new FrasesDto(List.of("UX"), List.of("Sin bloqueos"), List.of(), false, true)));
        mockMvc.perform(get("/v1/frases").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tarea[0]").value("UX"))
                .andExpect(jsonPath("$.data.observacion[0]").value("Sin bloqueos"))
                .andExpect(jsonPath("$.data.ind_editable").value(false))
                .andExpect(jsonPath("$.data.ind_predeterminadas").value(true));
    }

    @Test
    void elJefeGuardaYElCuerpoLlegaCompleto() throws Exception {
        given(fraseService.guardar(any())).willReturn(helpers.buildExito("Frases guardadas.", null));
        mockMvc.perform(put("/v1/frases").with(tokenCon("ROLE_JEFE")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tarea\":[\"UX\",\"Pruebas\"],\"nota\":[]}"))
                .andExpect(status().isOk());
        ArgumentCaptor<FrasesDto> c = ArgumentCaptor.forClass(FrasesDto.class);
        verify(fraseService).guardar(c.capture());
        assertThat(c.getValue().tarea()).containsExactly("UX", "Pruebas");
        assertThat(c.getValue().observacion()).isNull(); // no vino: no se toca
        assertThat(c.getValue().nota()).isEmpty();
    }

    @Test
    void elOperativoNoGuarda() throws Exception {
        mockMvc.perform(put("/v1/frases").with(tokenCon("ROLE_OPERATIVO")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(fraseService);
    }

    @Test
    void sinTokenResponde401() throws Exception {
        mockMvc.perform(get("/v1/frases")).andExpect(status().isUnauthorized());
        verifyNoInteractions(fraseService);
    }

    @Test
    void propagaEl400DelService() throws Exception {
        given(fraseService.guardar(any())).willReturn(helpers.buildIntentionalException(
                new IntentionalException("Tareas: admite hasta 100 frases.", HttpStatus.BAD_REQUEST, "FRASES_INVALIDAS")));
        mockMvc.perform(put("/v1/frases").with(tokenCon("ROLE_JEFE")).contentType(MediaType.APPLICATION_JSON).content("{\"tarea\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("FRASES_INVALIDAS"));
    }
}
