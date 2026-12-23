package mx.gob.imss.mssice.tfs.controller;

import mx.gob.imss.mssice.tfs.repository.AvanceCasoAreaRepository;
import mx.gob.imss.mssice.tfs.repository.CapturaRepository;
import mx.gob.imss.mssice.tfs.repository.ItemTfsRepository;
import mx.gob.imss.mssice.tfs.repository.ProyectoTfsRepository;
import mx.gob.imss.mssice.tfs.repository.TareaRepository;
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
    @MockitoBean ProyectoTfsRepository proyectoRepository;
    @MockitoBean ItemTfsRepository itemRepository;
    @MockitoBean TareaRepository tareaRepository;
    @MockitoBean AvanceCasoAreaRepository casoRepository;
    @MockitoBean CapturaRepository capturaRepository;
    @MockitoBean mx.gob.imss.mssice.tfs.repository.ConexionTfsRepository conexionRepository;

    @Test void publicaElContratoOpenApiSinConectarUnaBase() throws Exception {
        mvc.perform(get("/docs/api-docs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.openapi").exists())
            .andExpect(jsonPath("$.paths['/v1/proyectos/{idProyecto}/tfs/sincronizar']").exists())
            .andExpect(jsonPath("$.paths['/v1/proyectos/{idProyecto}/tfs/importar']").exists())
            .andExpect(jsonPath("$.paths['/v1/tfs/sincronizacion']").exists());
    }
}
