package mx.gob.imss.mssice.tfs.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import mx.gob.imss.mssice.tfs.dto.CapturasTfsDto;
import mx.gob.imss.mssice.tfs.exception.IntentionalException;
import mx.gob.imss.mssice.tfs.helpers.HelpersResponseService;
import mx.gob.imss.mssice.tfs.security.SecurityConfig;
import mx.gob.imss.mssice.tfs.service.CapturaService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Capa web de las capturas: service mockeado, token simulado, seguridad real. */
@WebMvcTest(CapturaController.class)
@Import({SecurityConfig.class, HelpersResponseService.class})
class CapturaControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean CapturaService capturaService;
    @Autowired HelpersResponseService helpers;

    private static final String BASE = "/v1/proyectos/3/tfs/capturas";
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'};

    private static RequestPostProcessor tokenCon(String rol) {
        return jwt().jwt(j -> j.subject("ana.demo")).authorities(new SimpleGrantedAuthority(rol));
    }

    @Test
    void consultaEnSnakeCase() throws Exception {
        given(capturaService.consultar(3L)).willReturn(helpers.buildExito("Consulta exitosa.", new CapturasTfsDto(
                new CapturasTfsDto.Archivo(7L, "consulta.png", "image/png", 10L, null),
                List.of(new CapturasTfsDto.Dashboard("Avance (demo)", "https://tfs.ejemplo.mx/d", null)), 5, 5242880L)));
        mockMvc.perform(get(BASE).with(tokenCon("ROLE_JEFE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.imagen.id_archivo").value(7))
                .andExpect(jsonPath("$.data.dashboards[0].des_titulo").value("Avance (demo)"))
                .andExpect(jsonPath("$.data.num_max_dashboards").value(5));
    }

    @Test
    void elOperativoSubeLaImagenYAgregaUnDashboard() throws Exception {
        given(capturaService.subirImagen(eq(3L), any())).willReturn(helpers.buildExito("Se guardó la imagen de la consulta de TFS.", null));
        given(capturaService.agregarDashboard(eq(3L), eq("Avance"), eq("https://tfs.ejemplo.mx/d"), any()))
                .willReturn(helpers.buildExito("Se agregó el dashboard «Avance».", null));
        MockMultipartFile archivo = new MockMultipartFile("archivo", "c.png", "image/png", PNG);
        mockMvc.perform(multipart(BASE + "/imagen").file(archivo).with(r -> { r.setMethod("PUT"); return r; }).with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isOk());
        mockMvc.perform(multipart(BASE + "/dashboards").file(archivo).param("titulo", "Avance").param("url", "https://tfs.ejemplo.mx/d")
                        .with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isOk());
        verify(capturaService).agregarDashboard(eq(3L), eq("Avance"), eq("https://tfs.ejemplo.mx/d"), any());
    }

    @Test
    void elJefeNoEscribe() throws Exception {
        mockMvc.perform(delete(BASE + "/imagen").with(tokenCon("ROLE_JEFE"))).andExpect(status().isForbidden());
        mockMvc.perform(delete(BASE + "/dashboards/9").with(tokenCon("ROLE_JEFE"))).andExpect(status().isForbidden());
        verifyNoInteractions(capturaService);
    }

    @Test
    void sinTokenResponde401() throws Exception {
        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        verifyNoInteractions(capturaService);
    }

    @Test
    void propagaEl400() throws Exception {
        given(capturaService.subirImagen(eq(3L), any())).willReturn(helpers.buildIntentionalException(
                new IntentionalException("La captura debe ser PNG o JPEG.", HttpStatus.BAD_REQUEST, "CAPTURA_INVALIDA")));
        mockMvc.perform(multipart(BASE + "/imagen").file(new MockMultipartFile("archivo", "x.txt", "text/plain", "hola".getBytes()))
                        .with(r -> { r.setMethod("PUT"); return r; }).with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("CAPTURA_INVALIDA"));
    }

    @Test
    void elContenidoSaleComoImagenYElErrorEnElSobre() throws Exception {
        given(capturaService.contenido(3L, 7L)).willReturn(new CapturaService.Contenido("image/png", PNG));
        mockMvc.perform(get(BASE + "/7/contenido").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(PNG));
        given(capturaService.contenido(3L, 8L)).willThrow(new IntentionalException("No existe ese archivo en el proyecto.", HttpStatus.NOT_FOUND,
                "RESOURCE_NOT_FOUND"));
        mockMvc.perform(get(BASE + "/8/contenido").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"));
    }
}
