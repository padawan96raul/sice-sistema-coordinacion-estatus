package mx.gob.imss.mssice.tfs.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import mx.gob.imss.mssice.tfs.dto.ConfiguracionTfsDto;
import mx.gob.imss.mssice.tfs.dto.ConteoTipoDto;
import mx.gob.imss.mssice.tfs.dto.ResultadoCargaDto;
import mx.gob.imss.mssice.tfs.dto.ResumenTfsDto;
import mx.gob.imss.mssice.tfs.exception.IntentionalException;
import mx.gob.imss.mssice.tfs.helpers.HelpersResponseService;
import mx.gob.imss.mssice.tfs.security.SecurityConfig;
import mx.gob.imss.mssice.tfs.service.TfsService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.multipart.MultipartFile;

/** Capa web de datos de TFS: service mockeado, token simulado, seguridad real (SecurityConfig). */
@WebMvcTest(TfsController.class)
@Import({SecurityConfig.class, HelpersResponseService.class})
class TfsControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    TfsService tfsService;

    @Autowired
    HelpersResponseService helpers;

    private static RequestPostProcessor tokenCon(String rol) {
        return jwt().jwt(j -> j.subject("ana.demo")).authorities(new SimpleGrantedAuthority(rol));
    }

    @Test
    void elResumenRespondeConElSobreYEnSnakeCase() throws Exception {
        ResumenTfsDto resumen = ResumenTfsDto.builder().idProyecto(7L).nomProyecto("Proyecto (demo)").indTfsHabilitado(false)
                .conteos(List.of(ConteoTipoDto.builder().cveTipoItemTfs("hallazgo").desTipoItemTfs("Hallazgo").numElementos(3).build()))
                .build();
        given(tfsService.consultarResumen(7L)).willReturn(helpers.buildExito("Consulta exitosa.", resumen));

        mockMvc.perform(get("/v1/proyectos/7/tfs").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id_proyecto").value(7))
                .andExpect(jsonPath("$.data.ind_tfs_habilitado").value(false))
                .andExpect(jsonPath("$.data.conteos[0].cve_tipo_item_tfs").value("hallazgo"))
                .andExpect(jsonPath("$.data.conteos[0].num_elementos").value(3));
    }

    @Test
    void sinTokenResponde401() throws Exception {
        mockMvc.perform(get("/v1/proyectos/7/tfs"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHENTICATED"));
        verifyNoInteractions(tfsService);
    }

    @Test
    void elJefeLeePeroNoSincronizaNiImporta() throws Exception {
        given(tfsService.consultarElementos(eq(7L), any(), anyInt(), anyInt())).willReturn(helpers.buildExito("Consulta exitosa.", List.of()));
        mockMvc.perform(get("/v1/proyectos/7/tfs/elementos").with(tokenCon("ROLE_JEFE"))).andExpect(status().isOk());

        mockMvc.perform(post("/v1/proyectos/7/tfs/sincronizar").with(tokenCon("ROLE_JEFE")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));
        mockMvc.perform(multipart("/v1/proyectos/7/tfs/importar").param("tipo", "hallazgo").param("texto", "x").with(tokenCon("ROLE_JEFE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/proyectos/7/tfs/configuracion").contentType(MediaType.APPLICATION_JSON).content("{}").with(tokenCon("ROLE_JEFE")))
                .andExpect(status().isForbidden());
        verify(tfsService, never()).sincronizar(any());
        verify(tfsService, never()).importar(any(), any(), any(), any());
    }

    @Test
    void laImportacionLlegaCompletaAlService() throws Exception {
        given(tfsService.importar(any(), any(), any(), any())).willReturn(helpers.buildExito("Se cargaron 2 hallazgos desde h.csv.",
                ResultadoCargaDto.builder().cveTipoItemTfs("hallazgo").numCargados(2).numOmitidos(0).build()));
        MockMultipartFile archivo = new MockMultipartFile("archivo", "h.csv", "text/csv", "ID,Title\n1,Uno\n2,Dos".getBytes());

        mockMvc.perform(multipart("/v1/proyectos/7/tfs/importar").file(archivo).param("tipo", "hallazgo").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.num_cargados").value(2))
                .andExpect(jsonPath("$.data.cve_tipo_item_tfs").value("hallazgo"));

        ArgumentCaptor<MultipartFile> captor = ArgumentCaptor.forClass(MultipartFile.class);
        verify(tfsService).importar(eq(7L), eq("hallazgo"), captor.capture(), eq(null));
        assertThat(captor.getValue().getOriginalFilename()).isEqualTo("h.csv");
    }

    @Test
    void elTextoPegadoLlegaSinArchivo() throws Exception {
        given(tfsService.importar(any(), any(), any(), any())).willReturn(helpers.buildExito("ok", null));
        mockMvc.perform(multipart("/v1/proyectos/7/tfs/importar").param("tipo", "caso").param("texto", "ID\tTitle\n1\tUno")
                        .with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isOk());
        verify(tfsService).importar(eq(7L), eq("caso"), eq(null), eq("ID\tTitle\n1\tUno"));
    }

    @Test
    void propagaElErrorDeTfsYElNoEncontrado() throws Exception {
        given(tfsService.sincronizar(7L)).willReturn(helpers.buildError(HttpStatus.BAD_GATEWAY,
                "TFS rechazó el acceso de la cuenta de servicio de SICE.", "ERROR_TFS"));
        mockMvc.perform(post("/v1/proyectos/7/tfs/sincronizar").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value(502))
                .andExpect(jsonPath("$.errorCode").value("ERROR_TFS"));

        given(tfsService.consultarResumen(9L)).willReturn(helpers.buildIntentionalException(
                new IntentionalException("No existe el proyecto 9.", HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND")));
        mockMvc.perform(get("/v1/proyectos/9/tfs").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.businessMessage").value("No existe el proyecto 9."));
    }

    @Test
    void laConfiguracionLlegaEnSnakeCase() throws Exception {
        given(tfsService.actualizarConfiguracion(any(), any())).willReturn(helpers.buildExito("Actualización exitosa.", null));
        mockMvc.perform(put("/v1/proyectos/7/tfs/configuracion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ref_consulta_url\":\"https://tfs.ejemplo.mx/tfs/Col/Proy/_queries/query/x\",\"ref_enlace_tfs\":null}")
                        .with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isOk());
        ArgumentCaptor<ConfiguracionTfsDto> captor = ArgumentCaptor.forClass(ConfiguracionTfsDto.class);
        verify(tfsService).actualizarConfiguracion(eq(7L), captor.capture());
        assertThat(captor.getValue().getRefConsultaUrl()).startsWith("https://tfs.ejemplo.mx/");
    }
}
