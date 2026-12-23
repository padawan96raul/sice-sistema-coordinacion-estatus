package mx.gob.imss.mssice.tfs.controller;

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

import mx.gob.imss.mssice.tfs.dto.SincronizacionTfsDto;
import mx.gob.imss.mssice.tfs.dto.SolicitudSincronizacionTfsDto;
import mx.gob.imss.mssice.tfs.exception.IntentionalException;
import mx.gob.imss.mssice.tfs.helpers.HelpersResponseService;
import mx.gob.imss.mssice.tfs.security.SecurityConfig;
import mx.gob.imss.mssice.tfs.service.SincronizacionTfsService;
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

/** Periodo de la sincronización automática: solo el jefe, seguridad real (SecurityConfig). */
@WebMvcTest(SincronizacionTfsController.class)
@Import({SecurityConfig.class, HelpersResponseService.class})
class SincronizacionTfsControllerTest {

    private static final String URL = "/v1/tfs/sincronizacion";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    SincronizacionTfsService servicio;

    @Autowired
    HelpersResponseService helpers;

    private static RequestPostProcessor tokenCon(String rol) {
        return jwt().jwt(j -> j.subject("jefa.demo")).authorities(new SimpleGrantedAuthority(rol));
    }

    @Test
    void elJefeConsultaElPeriodoEnSnakeCase() throws Exception {
        given(servicio.consultar()).willReturn(helpers.buildExito("Consulta exitosa.", SincronizacionTfsDto.builder()
                .numMinutos(60).indConfigurado(false).indProgramador(true).indTfsHabilitado(true).build()));
        mockMvc.perform(get(URL).with(tokenCon("ROLE_JEFE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.num_minutos").value(60))
                .andExpect(jsonPath("$.data.ind_configurado").value(false))
                .andExpect(jsonPath("$.data.ind_programador").value(true));
    }

    @Test
    void elJefeGuardaYElCuerpoLlegaCompleto() throws Exception {
        given(servicio.guardar(any())).willReturn(helpers.buildExito("Guardado.", null));
        mockMvc.perform(put(URL).with(tokenCon("ROLE_JEFE")).contentType(MediaType.APPLICATION_JSON).content("{\"num_minutos\":15}"))
                .andExpect(status().isOk());
        ArgumentCaptor<SolicitudSincronizacionTfsDto> c = ArgumentCaptor.forClass(SolicitudSincronizacionTfsDto.class);
        verify(servicio).guardar(c.capture());
        assertThat(c.getValue().getNumMinutos()).isEqualByComparingTo("15");
    }

    @Test
    void propagaElCuatrocientosDelServicio() throws Exception {
        given(servicio.guardar(any())).willReturn(helpers.buildIntentionalException(
                new IntentionalException("Los minutos deben ser un número entero de 0 a 1440.", HttpStatus.BAD_REQUEST, "MINUTOS_INVALIDOS")));
        mockMvc.perform(put(URL).with(tokenCon("ROLE_JEFE")).contentType(MediaType.APPLICATION_JSON).content("{\"num_minutos\":5000}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("MINUTOS_INVALIDOS"));
    }

    @Test
    void sinTokenEsCuatrocientosUno() throws Exception {
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
        verifyNoInteractions(servicio);
    }

    @Test
    void elOperativoNoLoVeNiLoCambia() throws Exception {
        mockMvc.perform(get(URL).with(tokenCon("ROLE_OPERATIVO"))).andExpect(status().isForbidden());
        mockMvc.perform(put(URL).with(tokenCon("ROLE_OPERATIVO")).contentType(MediaType.APPLICATION_JSON).content("{\"num_minutos\":5}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }
}
