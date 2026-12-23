package mx.gob.imss.mssice.proyectos.controller;

import mx.gob.imss.mssice.proyectos.repository.DestinatarioRepository;
import mx.gob.imss.mssice.proyectos.repository.ProyectoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration"
})
@AutoConfigureMockMvc
class OpenApiTest {
    @Autowired MockMvc mvc;
    @MockitoBean ProyectoRepository proyectoRepository;
    @MockitoBean DestinatarioRepository destinatarioRepository;
    @MockitoBean mx.gob.imss.mssice.proyectos.repository.DiaEnvioRepository diaEnvioRepository;
    @MockitoBean mx.gob.imss.mssice.proyectos.repository.IntegranteRepository integranteRepository;
    @MockitoBean mx.gob.imss.mssice.proyectos.repository.PlantillaRepository plantillaRepository;

    @Test void publicaElContratoOpenApiSinConectarUnaBase() throws Exception {
        mvc.perform(get("/docs/api-docs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.openapi").exists())
            .andExpect(jsonPath("$.paths['/v1/proyectos']").exists());
    }
}
