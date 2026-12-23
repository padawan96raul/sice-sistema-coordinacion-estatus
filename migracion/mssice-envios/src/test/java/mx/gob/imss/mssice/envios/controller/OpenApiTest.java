package mx.gob.imss.mssice.envios.controller;

import mx.gob.imss.mssice.envios.repository.CorreoRepository;
import mx.gob.imss.mssice.envios.repository.EnvioRepository;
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
    @MockitoBean CorreoRepository correoRepository;
    @MockitoBean EnvioRepository envioRepository;
    @MockitoBean mx.gob.imss.mssice.envios.repository.ConexionCorreoRepository conexionRepository;

    @Test void publicaElContratoOpenApiSinConectarUnaBase() throws Exception {
        mvc.perform(get("/docs/api-docs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.openapi").exists())
            .andExpect(jsonPath("$.paths['/v1/proyectos/{idProyecto}/correo/vista-previa']").exists())
            .andExpect(jsonPath("$.paths['/v1/proyectos/{idProyecto}/correo/eml']").exists())
            .andExpect(jsonPath("$.paths['/v1/proyectos/{idProyecto}/correo/enviar']").exists())
            .andExpect(jsonPath("$.paths['/v1/envios']").exists())
            .andExpect(jsonPath("$.paths['/v1/proyectos/{idProyecto}/avance']").exists())
            .andExpect(jsonPath("$.paths['/v1/proyectos/{idProyecto}/avance/formato'].get").exists())
            .andExpect(jsonPath("$.paths['/v1/proyectos/{idProyecto}/avance/excel'].post").exists());
    }
}
