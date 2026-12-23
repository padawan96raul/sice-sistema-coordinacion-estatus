package mx.gob.imss.mssice.proyectos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import mx.gob.imss.mssice.proyectos.dto.PageResponseDto;
import mx.gob.imss.mssice.proyectos.dto.ProyectoDto;
import mx.gob.imss.mssice.proyectos.dto.ProyectoSolicitudDto;
import mx.gob.imss.mssice.proyectos.dto.ResponseServiceDto;
import mx.gob.imss.mssice.proyectos.exception.IntentionalException;
import mx.gob.imss.mssice.proyectos.helpers.HelpersResponseService;
import mx.gob.imss.mssice.proyectos.security.SecurityConfig;
import mx.gob.imss.mssice.proyectos.service.ProyectoService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Capa web de proyectos: service mockeado, token simulado, seguridad real (SecurityConfig). */
@WebMvcTest(ProyectoController.class)
@Import({SecurityConfig.class, HelpersResponseService.class})
class ProyectoControllerTest {

    private static final String CUERPO = """
            {"nom_proyecto":"Proyecto (demo)","ref_hora_envio":"18:00",
             "destinatarios":[{"cve_tipo_destinatario":"para","ref_correo":"lider.demo@ejemplo.mx"}]}
            """;

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ProyectoService proyectoService;

    @Autowired
    HelpersResponseService helpers;

    private static RequestPostProcessor tokenCon(String rol) {
        return jwt().jwt(j -> j.subject("operativo.demo")).authorities(new SimpleGrantedAuthority(rol));
    }

    @Test
    void elListadoRespondeConElSobreYLosCamposEnSnakeCase() throws Exception {
        PageResponseDto<ProyectoDto> pagina = PageResponseDto.<ProyectoDto>builder()
                .content(List.of(ProyectoDto.builder().idProyecto(7L).nomProyecto("Proyecto (demo)")
                        .refHoraEnvio("18:00").indPausado(false).numDestinatarios(2).build()))
                .pageNumber(0).pageSize(20).totalElements(1).totalPages(1).last(true)
                .build();
        given(proyectoService.consultarProyectos(any(), anyInt(), anyInt()))
                .willReturn(helpers.buildExito("Consulta exitosa.", pagina));

        mockMvc.perform(get("/v1/proyectos").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id_proyecto").value(7))
                .andExpect(jsonPath("$.data.content[0].ref_hora_envio").value("18:00"))
                .andExpect(jsonPath("$.data.content[0].num_destinatarios").value(2))
                .andExpect(jsonPath("$.data.content[0].destinatarios").doesNotExist());
    }

    @Test
    void elJefeTambienPuedeConsultar() throws Exception {
        given(proyectoService.consultarProyectos(any(), anyInt(), anyInt()))
                .willReturn(helpers.buildExito("Consulta exitosa.", List.of()));
        mockMvc.perform(get("/v1/proyectos").with(tokenCon("ROLE_JEFE"))).andExpect(status().isOk());
    }

    @Test
    void losFiltrosLleganCompletosAlServicio() throws Exception {
        given(proyectoService.consultarProyectos(any(), anyInt(), anyInt()))
                .willReturn(helpers.buildExito("Consulta exitosa.", List.of()));

        mockMvc.perform(get("/v1/proyectos").param("busqueda", "007 Nómina").param("pagina", "2").param("tamano", "50")
                        .with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isOk());

        ArgumentCaptor<String> busqueda = ArgumentCaptor.forClass(String.class);
        verify(proyectoService).consultarProyectos(busqueda.capture(), eq(2), eq(50));
        assertThat(busqueda.getValue()).isEqualTo("007 Nómina");
    }

    @Test
    void elControllerPropagaEl404DelServicio() throws Exception {
        given(proyectoService.consultarProyecto(eq(999L)))
                .willReturn(helpers.buildIntentionalException(IntentionalException.notFound("No existe el proyecto 999.")));

        mockMvc.perform(get("/v1/proyectos/999").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void elAltaRespondeCon201YLeEntregaElCuerpoAlServicio() throws Exception {
        ResponseServiceDto creado = helpers.buildExito("La información se guardó correctamente.",
                ProyectoDto.builder().idProyecto(8L).nomProyecto("Proyecto (demo)").build());
        creado.setCode(201);
        given(proyectoService.registrarProyecto(any())).willReturn(creado);

        mockMvc.perform(post("/v1/proyectos").with(tokenCon("ROLE_OPERATIVO"))
                        .contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.id_proyecto").value(8));

        ArgumentCaptor<ProyectoSolicitudDto> cuerpo = ArgumentCaptor.forClass(ProyectoSolicitudDto.class);
        verify(proyectoService).registrarProyecto(cuerpo.capture());
        assertThat(cuerpo.getValue().getNomProyecto()).isEqualTo("Proyecto (demo)");
        assertThat(cuerpo.getValue().getDestinatarios()).hasSize(1);
        assertThat(cuerpo.getValue().getDestinatarios().get(0).getRefCorreo()).isEqualTo("lider.demo@ejemplo.mx");
    }

    @Test
    void losDiasDeEnvioYLosIntegrantesLleganAlServicio() throws Exception {
        given(proyectoService.actualizarProyecto(eq(4L), any())).willReturn(helpers.buildExito("Actualización exitosa.",
                ProyectoDto.builder().idProyecto(4L).diasEnvio(List.of("0", "3")).build()));

        mockMvc.perform(put("/v1/proyectos/4").with(tokenCon("ROLE_OPERATIVO")).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nom_proyecto":"Proyecto (demo)","dias_envio":["0","3"],
                                 "integrantes":[{"nom_integrante":"Ana (demo)","ref_correo":"ana.demo@ejemplo.mx"}],
                                 "destinatarios":[{"cve_tipo_destinatario":"para","ref_correo":"lider.demo@ejemplo.mx"}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dias_envio[1]").value("3"));

        ArgumentCaptor<ProyectoSolicitudDto> cuerpo = ArgumentCaptor.forClass(ProyectoSolicitudDto.class);
        verify(proyectoService).actualizarProyecto(eq(4L), cuerpo.capture());
        assertThat(cuerpo.getValue().getDiasEnvio()).containsExactly("0", "3");
        assertThat(cuerpo.getValue().getIntegrantes()).singleElement()
                .satisfies(i -> assertThat(i.getRefCorreo()).isEqualTo("ana.demo@ejemplo.mx"));
    }

    @Test
    void elEquipoParaCopiaLoConsultanOperativoYJefe() throws Exception {
        given(proyectoService.consultarEquipo()).willReturn(helpers.buildExito("Consulta exitosa.",
                List.of(mx.gob.imss.mssice.proyectos.dto.IntegranteDto.builder().nomIntegrante("Ana (demo)")
                        .refCorreo("ana.demo@ejemplo.mx").build())));

        mockMvc.perform(get("/v1/proyectos/equipo").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].ref_correo").value("ana.demo@ejemplo.mx"));
        mockMvc.perform(get("/v1/proyectos/equipo").with(tokenCon("ROLE_JEFE"))).andExpect(status().isOk());
        verify(proyectoService, never()).consultarProyecto(any());
    }

    @Test
    void elAltaPropagaEl400DelServicio() throws Exception {
        given(proyectoService.registrarProyecto(any())).willReturn(helpers.buildIntentionalException(
                IntentionalException.badRequest("El nombre del proyecto y al menos un destinatario son obligatorios.")));

        mockMvc.perform(post("/v1/proyectos").with(tokenCon("ROLE_OPERATIVO"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST"));
    }

    @Test
    void elJefeNoPuedeEscribirProyectos() throws Exception {
        mockMvc.perform(post("/v1/proyectos").with(tokenCon("ROLE_JEFE"))
                        .contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
        mockMvc.perform(put("/v1/proyectos/1").with(tokenCon("ROLE_JEFE"))
                        .contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/v1/proyectos/1/pausa").param("pausado", "true").with(tokenCon("ROLE_JEFE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/v1/proyectos/1").with(tokenCon("ROLE_JEFE")))
                .andExpect(status().isForbidden());
        verify(proyectoService, never()).registrarProyecto(any());
    }

    @Test
    void laPausaYLaBajaDelegan() throws Exception {
        given(proyectoService.cambiarPausa(eq(5L), eq(true))).willReturn(helpers.buildExito("Actualización exitosa.", null));
        given(proyectoService.darDeBaja(eq(5L))).willReturn(helpers.buildExito("Eliminación exitosa.", null));

        mockMvc.perform(patch("/v1/proyectos/5/pausa").param("pausado", "true").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/v1/proyectos/5").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isOk());
        verify(proyectoService).cambiarPausa(5L, true);
        verify(proyectoService).darDeBaja(5L);
    }

    @Test
    void sinTokenResponde401ConElSobre() throws Exception {
        mockMvc.perform(get("/v1/proyectos"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void unRolSinPermisoResponde403() throws Exception {
        mockMvc.perform(get("/v1/proyectos").with(tokenCon("ROLE_SIN_PERMISO")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(403));
    }
}
