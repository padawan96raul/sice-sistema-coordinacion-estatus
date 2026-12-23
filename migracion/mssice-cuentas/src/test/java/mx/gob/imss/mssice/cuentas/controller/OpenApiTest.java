package mx.gob.imss.mssice.cuentas.controller;

import mx.gob.imss.mssice.cuentas.repository.CuentaRepository;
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
    @MockitoBean CuentaRepository repository;
    @MockitoBean mx.gob.imss.mssice.cuentas.repository.CredencialRepository credenciales;
    @MockitoBean org.springframework.transaction.support.TransactionTemplate transaccion;
    @MockitoBean mx.gob.imss.mssice.cuentas.repository.ConexionRepository conexiones;

    @Test void publicaElContratoOpenApiSinConectarUnaBase() throws Exception {
        mvc.perform(get("/docs/api-docs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.openapi").exists())
            .andExpect(jsonPath("$.paths['/v1/auth/login']").exists())
            .andExpect(jsonPath("$.paths['/v1/cuentas']").exists());
    }
}
