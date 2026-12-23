package mx.gob.imss.mssice.envios.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import mx.gob.imss.mssice.envios.dto.ArchivoDescarga;
import mx.gob.imss.mssice.envios.dto.CorreoDto;
import mx.gob.imss.mssice.envios.dto.SolicitudEnvioDto;
import mx.gob.imss.mssice.envios.exception.IntentionalException;
import mx.gob.imss.mssice.envios.helpers.HelpersResponseService;
import mx.gob.imss.mssice.envios.security.SecurityConfig;
import mx.gob.imss.mssice.envios.service.EnvioService;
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

/** Capa web del correo y del historial: service mockeado, token simulado, seguridad real (SecurityConfig). */
@WebMvcTest({CorreoController.class, EnvioController.class})
@Import({SecurityConfig.class, HelpersResponseService.class})
class CorreoControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean EnvioService envioService;
    @Autowired HelpersResponseService helpers;

    private static RequestPostProcessor tokenCon(String rol) {
        return jwt().jwt(j -> j.subject("ana.demo")).authorities(new SimpleGrantedAuthority(rol));
    }

    @Test
    void laVistaPreviaRespondeEnElSobreYEnSnakeCase() throws Exception {
        given(envioService.vistaPrevia(3L)).willReturn(helpers.buildExito("Consulta exitosa.", CorreoDto.builder()
                .idProyecto(3L).desAsunto("Estatus (demo)").refPara(List.of("lider.demo@ejemplo.mx")).indSmtpHabilitado(false)
                .desAvisos(List.of("aviso")).build()));
        mockMvc.perform(get("/v1/proyectos/3/correo/vista-previa").with(tokenCon("ROLE_JEFE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.des_asunto").value("Estatus (demo)"))
                .andExpect(jsonPath("$.data.ref_para[0]").value("lider.demo@ejemplo.mx"))
                .andExpect(jsonPath("$.data.ind_smtp_habilitado").value(false))
                .andExpect(jsonPath("$.data.des_avisos[0]").value("aviso"));
    }

    @Test
    void elEmlSeDescargaComoArchivoConNombreUtf8() throws Exception {
        given(envioService.generarEml(3L)).willReturn(ArchivoDescarga.de("Estatus Diseño 2026-12-18.eml", "X-Unsent: 1\r\n".getBytes(StandardCharsets.US_ASCII)));
        mockMvc.perform(post("/v1/proyectos/3/correo/eml").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isOk())
                .andExpect(content().contentType("message/rfc822"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("filename*=UTF-8''Estatus%20Dise%C3%B1o")))
                .andExpect(content().bytes("X-Unsent: 1\r\n".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void unErrorDelEmlLlegaEnElSobre() throws Exception {
        given(envioService.generarEml(3L)).willReturn(ArchivoDescarga.conError(helpers.buildIntentionalException(
                new IntentionalException("Sin destinatarios", HttpStatus.CONFLICT, "SIN_DESTINATARIOS"))));
        mockMvc.perform(post("/v1/proyectos/3/correo/eml").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.errorCode").value("SIN_DESTINATARIOS"));
    }

    @Test
    void elJefeNoGeneraNiEnvia() throws Exception {
        mockMvc.perform(post("/v1/proyectos/3/correo/eml").with(tokenCon("ROLE_JEFE"))).andExpect(status().isForbidden());
        mockMvc.perform(post("/v1/proyectos/3/correo/enviar").with(tokenCon("ROLE_JEFE"))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        verifyNoInteractions(envioService);
    }

    @Test
    void enviarPropagaEl503DelCanalApagadoYLlevaLaBandera() throws Exception {
        given(envioService.enviar(eq(3L), any())).willReturn(helpers.buildIntentionalException(
                new IntentionalException("Apagado", HttpStatus.SERVICE_UNAVAILABLE, "ENVIO_NO_HABILITADO")));
        mockMvc.perform(post("/v1/proyectos/3/correo/enviar").with(tokenCon("ROLE_OPERATIVO"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ind_solo_a_mi\":true}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errorCode").value("ENVIO_NO_HABILITADO"));
        ArgumentCaptor<SolicitudEnvioDto> s = ArgumentCaptor.forClass(SolicitudEnvioDto.class);
        verify(envioService).enviar(eq(3L), s.capture());
        org.assertj.core.api.Assertions.assertThat(s.getValue().getIndSoloAMi()).isTrue();
    }

    @Test
    void sinTokenResponde401() throws Exception {
        mockMvc.perform(get("/v1/proyectos/3/correo/vista-previa")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHENTICATED"));
    }

    @Test
    void elHistorialPasaFiltroYPaginaAlService() throws Exception {
        given(envioService.historial(eq(3L), anyInt(), anyInt())).willReturn(helpers.buildExito("Consulta exitosa.", List.of()));
        mockMvc.perform(get("/v1/envios").param("idProyecto", "3").param("pagina", "2").param("tamano", "50").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isOk());
        verify(envioService).historial(3L, 2, 50);
        given(envioService.historial(isNull(), anyInt(), anyInt())).willReturn(helpers.buildExito("Consulta exitosa.", List.of()));
        mockMvc.perform(get("/v1/envios").with(tokenCon("ROLE_JEFE"))).andExpect(status().isOk());
        verify(envioService).historial(null, 0, 20);
    }
}
