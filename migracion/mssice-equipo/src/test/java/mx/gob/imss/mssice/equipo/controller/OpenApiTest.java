package mx.gob.imss.mssice.equipo.controller;

import mx.gob.imss.mssice.equipo.repository.EquipoRepository;
import mx.gob.imss.mssice.equipo.repository.EvaluacionRepository;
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
    @MockitoBean EquipoRepository equipoRepository;
    @MockitoBean EvaluacionRepository evaluacionRepository;

    @Test void publicaElContratoOpenApiSinConectarUnaBase() throws Exception {
        mvc.perform(get("/docs/api-docs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.openapi").exists())
            .andExpect(jsonPath("$.paths['/v1/equipo/resumen']").exists())
            .andExpect(jsonPath("$.paths['/v1/equipo/incidencias']").exists())
            .andExpect(jsonPath("$.paths['/v1/equipo/incidencias/filtros']").exists())
            .andExpect(jsonPath("$.paths['/v1/equipo/proyectos/{idProyecto}/semanas']").exists())
            .andExpect(jsonPath("$.paths['/v1/evaluaciones']").exists())
            .andExpect(jsonPath("$.paths['/v1/equipo/resumen-jefe']").exists())
            .andExpect(jsonPath("$.paths['/v1/equipo/resumen-jefe/enviar']").exists())
            .andExpect(jsonPath("$.paths['/v1/equipo/resumen-jefe/configuracion']").exists());
    }
}
