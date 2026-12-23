package mx.gob.imss.mssice.proyectos.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import mx.gob.imss.mssice.proyectos.dto.PlantillaDto;
import mx.gob.imss.mssice.proyectos.dto.ResponseServiceDto;
import mx.gob.imss.mssice.proyectos.exception.IntentionalException;
import mx.gob.imss.mssice.proyectos.helpers.HelpersResponseService;
import mx.gob.imss.mssice.proyectos.security.SecurityConfig;
import mx.gob.imss.mssice.proyectos.service.PlantillaService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Plantillas: todos las leen, solo el jefe las escribe. */
@WebMvcTest(PlantillaController.class)
@Import({SecurityConfig.class, HelpersResponseService.class})
class PlantillaControllerTest {

    private static final String CUERPO = """
            {"nom_plantilla":"Semanal (demo)","des_asunto":"Estatus {proyecto} - Semana {semana}","cve_saludo":"auto"}
            """;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    HelpersResponseService helpers;

    @MockitoBean
    PlantillaService plantillaService;

    private static RequestPostProcessor token(String rol) {
        return jwt().jwt(j -> j.subject("jefa.demo")).authorities(new SimpleGrantedAuthority(rol));
    }

    @Test
    void elOperativoLeeLasPlantillasEnSnakeCase() throws Exception {
        given(plantillaService.consultar()).willReturn(helpers.buildExito("Consulta exitosa.",
                List.of(PlantillaDto.builder().idPlantillaCorreo(1L).nomPlantilla("Semanal (demo)").desAsunto("Estatus {proyecto}").build())));
        mockMvc.perform(get("/v1/plantillas").with(token("ROLE_OPERATIVO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].nom_plantilla").value("Semanal (demo)"))
                .andExpect(jsonPath("$.data[0].des_asunto").value("Estatus {proyecto}"));
    }

    @Test
    void elJefeRegistraActualizaYDaDeBaja() throws Exception {
        ResponseServiceDto creado = helpers.buildExito("Registro exitoso.", PlantillaDto.builder().idPlantillaCorreo(2L).build());
        creado.setCode(201);
        given(plantillaService.registrar(any())).willReturn(creado);
        given(plantillaService.actualizar(eq(2L), any())).willReturn(helpers.buildExito("Actualización exitosa.", null));
        given(plantillaService.darDeBaja(2L)).willReturn(helpers.buildExito("Eliminación exitosa.", null));

        mockMvc.perform(post("/v1/plantillas").with(token("ROLE_JEFE")).contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/v1/plantillas/2").with(token("ROLE_JEFE")).contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/v1/plantillas/2").with(token("ROLE_JEFE"))).andExpect(status().isOk());
    }

    @Test
    void elOperativoNoEscribePlantillas() throws Exception {
        mockMvc.perform(post("/v1/plantillas").with(token("ROLE_OPERATIVO")).contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/v1/plantillas/2").with(token("ROLE_OPERATIVO"))).andExpect(status().isForbidden());
        verify(plantillaService, never()).registrar(any());
    }

    @Test
    void propagaElNombreRepetido() throws Exception {
        given(plantillaService.registrar(any())).willReturn(helpers.buildIntentionalException(
                new IntentionalException("Ya hay una plantilla con el nombre «Semanal (demo)».", HttpStatus.CONFLICT, "PLANTILLA_REPETIDA")));
        mockMvc.perform(post("/v1/plantillas").with(token("ROLE_JEFE")).contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("PLANTILLA_REPETIDA"));
    }
}
