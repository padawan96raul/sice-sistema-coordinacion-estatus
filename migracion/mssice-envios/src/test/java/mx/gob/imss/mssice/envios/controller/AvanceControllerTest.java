package mx.gob.imss.mssice.envios.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import mx.gob.imss.mssice.envios.dto.ArchivoDescarga;
import mx.gob.imss.mssice.envios.dto.AvanceDto;
import mx.gob.imss.mssice.envios.exception.IntentionalException;
import mx.gob.imss.mssice.envios.helpers.HelpersResponseService;
import mx.gob.imss.mssice.envios.security.SecurityConfig;
import mx.gob.imss.mssice.envios.service.AvanceService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Capa web del avance: service mockeado, token simulado, seguridad real (SecurityConfig). */
@WebMvcTest(AvanceController.class)
@Import({SecurityConfig.class, HelpersResponseService.class})
class AvanceControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean AvanceService avanceService;
    @Autowired HelpersResponseService helpers;

    private static RequestPostProcessor tokenCon(String rol) {
        return jwt().jwt(j -> j.subject("ana.demo")).authorities(new SimpleGrantedAuthority(rol));
    }

    @Test
    void consultaEnElSobreYEnSnakeCase() throws Exception {
        given(avanceService.consultar(3L)).willReturn(helpers.buildExito("Consulta exitosa.", new AvanceDto("Sprint (demo)",
                new AvanceDto.Ejecucion(true, "promedio", null, List.of()), null, null, "Nota", true, false, null)));
        mockMvc.perform(get("/v1/proyectos/3/avance").with(tokenCon("ROLE_JEFE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.des_titulo").value("Sprint (demo)"))
                .andExpect(jsonPath("$.data.ejecucion.cve_modo_total").value("promedio"))
                .andExpect(jsonPath("$.data.ind_editable").value(false))
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void guardarPasaElCuerpoCompletoSinPerderDecimales() throws Exception {
        given(avanceService.guardar(eq(3L), any())).willReturn(helpers.buildExito("Avance guardado.", null));
        mockMvc.perform(put("/v1/proyectos/3/avance").with(tokenCon("ROLE_OPERATIVO")).contentType(MediaType.APPLICATION_JSON).content("""
                        {"des_titulo":"S5","des_nota":"n","ejecucion":{"cve_modo_total":"cp","filas":[
                          {"nom_fila":"HU-01","num_total":2.5,"num_exitosos":1}]},
                         "resumen":{"actividades":[{"nom_actividad":"A","por_avance":98.8,"num_peso":10,"cve_fuente":"manual"}]},
                         "enlaces":{"ind_mostrar":true,"lista":[{"des_texto":"Ver:","ref_url":"https://tfs.ejemplo.mx"}]}}"""))
                .andExpect(status().isOk());
        ArgumentCaptor<AvanceDto> c = ArgumentCaptor.forClass(AvanceDto.class);
        verify(avanceService).guardar(eq(3L), c.capture());
        AvanceDto d = c.getValue();
        assertThat(d.ejecucion().filas().get(0).numTotal()).isEqualByComparingTo("2.5"); // el service lo rechaza, no Jackson lo trunca
        assertThat(d.resumen().actividades().get(0).porAvance()).isEqualByComparingTo(new BigDecimal("98.8"));
        assertThat(d.enlaces().lista().get(0).refUrl()).isEqualTo("https://tfs.ejemplo.mx");
        assertThat(d.desNota()).isEqualTo("n");
    }

    @Test
    void guardarPasaLasActividadesYCasosEnSnakeCase() throws Exception {
        given(avanceService.guardar(eq(3L), any())).willReturn(helpers.buildExito("Avance guardado.", null));
        mockMvc.perform(put("/v1/proyectos/3/avance").with(tokenCon("ROLE_OPERATIVO")).contentType(MediaType.APPLICATION_JSON).content("""
                        {"ind_limpiar_concluidas":true,
                         "tareas":[{"des_tarea":"UX","cve_estado_tarea":"concluido","des_observacion":"Se entregó","ind_recurrente":true}],
                         "casos":[{"nom_area":"Agendar cita","num_identificados":12,"num_disenados":10.5}]}"""))
                .andExpect(status().isOk());
        ArgumentCaptor<AvanceDto> c = ArgumentCaptor.forClass(AvanceDto.class);
        verify(avanceService).guardar(eq(3L), c.capture());
        AvanceDto d = c.getValue();
        assertThat(d.indLimpiarConcluidas()).isTrue();
        assertThat(d.tareas()).singleElement().satisfies(x -> {
            assertThat(x.cveEstadoTarea()).isEqualTo("concluido");
            assertThat(x.indRecurrente()).isTrue();
            assertThat(x.desObservacion()).isEqualTo("Se entregó");
        });
        assertThat(d.casos().get(0).numDisenados()).isEqualByComparingTo("10.5"); // lo rechaza el service, no lo trunca Jackson
    }

    @Test
    void propagaEl400DelService() throws Exception {
        given(avanceService.guardar(eq(3L), any())).willReturn(helpers.buildIntentionalException(
                new IntentionalException("Renglón 1 de la ejecución: el total de CP es un número entero de 0 a 100000.", HttpStatus.BAD_REQUEST, "AVANCE_INVALIDO")));
        mockMvc.perform(put("/v1/proyectos/3/avance").with(tokenCon("ROLE_OPERATIVO")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("AVANCE_INVALIDO"));
    }

    @Test
    void propagaEl404() throws Exception {
        given(avanceService.consultar(9L)).willReturn(helpers.buildIntentionalException(
                new IntentionalException("No existe el proyecto 9.", HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND")));
        mockMvc.perform(get("/v1/proyectos/9/avance").with(tokenCon("ROLE_OPERATIVO"))).andExpect(status().isNotFound());
    }

    @Test
    void sinTokenEs401YElJefeNoGuarda() throws Exception {
        mockMvc.perform(get("/v1/proyectos/3/avance")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/v1/proyectos/3/avance").with(tokenCon("ROLE_JEFE")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(avanceService);
    }

    @Test
    void descargaElFormatoComoXlsxConNombreEnUtf8() throws Exception {
        given(avanceService.descargarFormato(3L)).willReturn(ArchivoDescarga.de("Formato_ejecucion_CP_Médico.xlsx", new byte[]{'P', 'K'}));
        mockMvc.perform(get("/v1/proyectos/3/avance/formato").with(tokenCon("ROLE_JEFE")))
                .andExpect(status().isOk())
                .andExpect(content().contentType(AvanceController.XLSX))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("filename*=UTF-8''Formato_ejecucion_CP_M%C3%A9dico.xlsx")))
                .andExpect(content().bytes(new byte[]{'P', 'K'}));
        given(avanceService.descargarFormato(9L)).willReturn(ArchivoDescarga.conError(helpers.buildIntentionalException(
                new IntentionalException("No existe el proyecto 9.", HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND"))));
        mockMvc.perform(get("/v1/proyectos/9/avance/formato").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void cargaElArchivoMultipart_yPropagaEl400() throws Exception {
        given(avanceService.cargarFormato(eq(3L), any())).willReturn(helpers.buildIntentionalException(
                new IntentionalException("El archivo no cumple los criterios de aceptación.", HttpStatus.BAD_REQUEST, "FORMATO_INVALIDO")));
        MockMultipartFile archivo = new MockMultipartFile("archivo", "ejecucion.xlsx", AvanceController.XLSX, new byte[]{1, 2, 3});
        mockMvc.perform(multipart("/v1/proyectos/3/avance/excel").file(archivo).with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("FORMATO_INVALIDO"));
        ArgumentCaptor<MultipartFile> c = ArgumentCaptor.forClass(MultipartFile.class);
        verify(avanceService).cargarFormato(eq(3L), c.capture());
        assertThat(c.getValue().getOriginalFilename()).isEqualTo("ejecucion.xlsx");
        assertThat(c.getValue().getBytes()).containsExactly(1, 2, 3);
    }

    @Test
    void elJefeNoCargaYSinTokenNoDescarga() throws Exception {
        MockMultipartFile archivo = new MockMultipartFile("archivo", "e.csv", "text/csv", new byte[]{1});
        mockMvc.perform(multipart("/v1/proyectos/3/avance/excel").file(archivo).with(tokenCon("ROLE_JEFE"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/v1/proyectos/3/avance/formato")).andExpect(status().isUnauthorized());
        verifyNoInteractions(avanceService);
    }
}
