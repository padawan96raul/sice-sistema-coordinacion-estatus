package mx.gob.imss.mssice.equipo.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.AlertasDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.KpiEquipoDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.ResumenEquipoDto;
import mx.gob.imss.mssice.equipo.dto.SolicitudEvaluacionDto;
import mx.gob.imss.mssice.equipo.exception.IntentionalException;
import mx.gob.imss.mssice.equipo.helpers.HelpersResponseService;
import mx.gob.imss.mssice.equipo.security.SecurityConfig;
import mx.gob.imss.mssice.equipo.service.EquipoService;
import mx.gob.imss.mssice.equipo.service.EvaluacionService;
import mx.gob.imss.mssice.equipo.service.ResumenJefeService;
import mx.gob.imss.mssice.equipo.dto.VistaResumenJefeDto;
import mx.gob.imss.mssice.equipo.dto.SolicitudResumenJefeDto;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import org.springframework.http.HttpStatus;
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

/** Capa web del tablero y de las evaluaciones: services simulados, token simulado, seguridad real (SecurityConfig). */
@WebMvcTest({EquipoController.class, EvaluacionController.class})
@Import({SecurityConfig.class, HelpersResponseService.class})
class EquipoControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean EquipoService equipoService;
    @MockitoBean EvaluacionService evaluacionService;
    @MockitoBean ResumenJefeService resumenJefeService;
    @Autowired HelpersResponseService helpers;

    private static RequestPostProcessor tokenCon(String rol) {
        return jwt().jwt(j -> j.subject("ana.demo")).authorities(new SimpleGrantedAuthority(rol));
    }

    @Test
    void elResumenRespondeEnElSobreYEnSnakeCase() throws Exception {
        given(equipoService.resumen()).willReturn(helpers.buildExito("Consulta exitosa.", new ResumenEquipoDto(
                new KpiEquipoDto(3, 2, 50, 6, 10, 62, 1, 0, 2), List.of(), List.of(), List.of(), new AlertasDto(List.of(), List.of(), List.of(), List.of()), 48)));
        mockMvc.perform(get("/v1/equipo/resumen").with(tokenCon("ROLE_JEFE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.kpi.num_proyectos_activos").value(2))
                .andExpect(jsonPath("$.data.kpi.por_hallazgos_cerrados").value(62))
                .andExpect(jsonPath("$.data.alertas.por_enviar").isArray())
                .andExpect(jsonPath("$.data.num_aviso_horas").value(48));
    }

    @Test
    void sinTokenResponde401() throws Exception {
        mockMvc.perform(get("/v1/equipo/resumen")).andExpect(status().isUnauthorized());
        verifyNoInteractions(equipoService);
    }

    @Test
    void conUnRolAjenoResponde403() throws Exception {
        mockMvc.perform(get("/v1/equipo/resumen").with(tokenCon("ROLE_OTRO"))).andExpect(status().isForbidden());
        verifyNoInteractions(equipoService);
    }

    @Test
    void losFiltrosDeIncidenciasLleganCompletosAlService() throws Exception {
        given(equipoService.incidencias(any(), any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt())).willReturn(helpers.buildExito("Consulta exitosa.", List.of()));
        mockMvc.perform(get("/v1/equipo/incidencias").with(tokenCon("ROLE_OPERATIVO"))
                        .param("cveCuenta", "ana.demo").param("idProyecto", "3").param("severidad", "1 - Crítica")
                        .param("estado", "Activo").param("asignado", "Ana (demo)").param("pagina", "2").param("tamano", "25"))
                .andExpect(status().isOk());
        ArgumentCaptor<String> textos = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Long> id = ArgumentCaptor.forClass(Long.class);
        ArgumentCaptor<Integer> numeros = ArgumentCaptor.forClass(Integer.class);
        verify(equipoService).incidencias(textos.capture(), id.capture(), textos.capture(), textos.capture(), textos.capture(),
                numeros.capture(), numeros.capture());
        org.assertj.core.api.Assertions.assertThat(textos.getAllValues()).containsExactly("ana.demo", "1 - Crítica", "Activo", "Ana (demo)");
        org.assertj.core.api.Assertions.assertThat(id.getValue()).isEqualTo(3L);
        org.assertj.core.api.Assertions.assertThat(numeros.getAllValues()).containsExactly(2, 25);
    }

    @Test
    void laTendenciaPropagaEl404DelService() throws Exception {
        given(equipoService.semanas(3L)).willReturn(helpers.buildIntentionalException(IntentionalException.notFound("No existe el proyecto 3.")));
        mockMvc.perform(get("/v1/equipo/proyectos/3/semanas").with(tokenCon("ROLE_OPERATIVO")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.businessMessage").value("No existe el proyecto 3."));
    }

    @Test
    void cualquieraDejaSuOpinion() throws Exception {
        given(evaluacionService.registrar(any())).willReturn(helpers.buildExito("Gracias: se guardó tu opinión.", null));
        mockMvc.perform(post("/v1/evaluaciones").with(tokenCon("ROLE_OPERATIVO")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cve_pantalla\":\"equipo\",\"cve_opinion\":\"util\",\"des_comentario\":\"Claro (demo)\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.businessMessage").value("Gracias: se guardó tu opinión."));
        ArgumentCaptor<SolicitudEvaluacionDto> c = ArgumentCaptor.forClass(SolicitudEvaluacionDto.class);
        verify(evaluacionService).registrar(c.capture());
        org.assertj.core.api.Assertions.assertThat(c.getValue().cvePantalla()).isEqualTo("equipo");
        org.assertj.core.api.Assertions.assertThat(c.getValue().cveOpinion()).isEqualTo("util");
    }

    @Test
    void unaPantallaConCaracteresRarosEs400SinLlegarAlService() throws Exception {
        mockMvc.perform(post("/v1/evaluaciones").with(tokenCon("ROLE_OPERATIVO")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cve_pantalla\":\"<script>\",\"cve_opinion\":\"util\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
        verifyNoInteractions(evaluacionService);
    }

    @Test
    void lasOpinionesSoloLasLeeElJefe() throws Exception {
        mockMvc.perform(get("/v1/evaluaciones").with(tokenCon("ROLE_OPERATIVO"))).andExpect(status().isForbidden());
        verifyNoInteractions(evaluacionService);

        given(evaluacionService.listar(null, 0, 50)).willReturn(helpers.buildExito("Consulta exitosa.", List.of()));
        mockMvc.perform(get("/v1/evaluaciones").with(tokenCon("ROLE_JEFE"))).andExpect(status().isOk());
        verify(evaluacionService).listar(null, 0, 50);
    }

    @Test
    void elJefeVeLaVistaPreviaDelResumen() throws Exception {
        VistaResumenJefeDto vista = new VistaResumenJefeDto("Resumen de avance del equipo - Semana del 21 al 25 de diciembre",
                List.of("jefa.demo@ejemplo.mx"), "<html></html>", 2, false, false, true, List.of("Viernes"), List.of(4), "19:00", null, null,
                List.of("El envío desde SICE no está habilitado en este ambiente (relay SMTP apagado)."));
        given(resumenJefeService.vistaPrevia()).willReturn(helpers.buildExito("Consulta exitosa.", vista));
        mockMvc.perform(get("/v1/equipo/resumen-jefe").with(tokenCon("ROLE_JEFE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ref_para[0]").value("jefa.demo@ejemplo.mx"))
                .andExpect(jsonPath("$.data.ind_smtp_habilitado").value(false))
                .andExpect(jsonPath("$.data.nom_dias[0]").value("Viernes"))
                .andExpect(jsonPath("$.data.avisos").isArray());
    }

    @Test
    void elOperativoNoVeNiEnviaElResumenDelJefe() throws Exception {
        mockMvc.perform(get("/v1/equipo/resumen-jefe").with(tokenCon("ROLE_OPERATIVO"))).andExpect(status().isForbidden());
        mockMvc.perform(post("/v1/equipo/resumen-jefe/enviar").with(tokenCon("ROLE_OPERATIVO"))).andExpect(status().isForbidden());
        mockMvc.perform(post("/v1/equipo/resumen-jefe/enviar")).andExpect(status().isUnauthorized());
        verifyNoInteractions(resumenJefeService);
    }

    @Test
    void enviarElResumenPropagaElStatusDelService() throws Exception {
        given(resumenJefeService.enviar()).willReturn(helpers.buildIntentionalException(
                new IntentionalException("El envío desde SICE no está habilitado en este ambiente.", HttpStatus.SERVICE_UNAVAILABLE, "ENVIO_NO_HABILITADO")));
        mockMvc.perform(post("/v1/equipo/resumen-jefe/enviar").with(tokenCon("ROLE_JEFE")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errorCode").value("ENVIO_NO_HABILITADO"));
    }

    @Test
    void laConfiguracionDelResumenLlegaCompletaAlServiceYSoloLaGuardaElJefe() throws Exception {
        given(resumenJefeService.guardarConfiguracion(any())).willReturn(helpers.buildExito("Se guardó la configuración del resumen.", null));
        String cuerpo = "{\"ind_activo\":true,\"num_dias\":[0,4],\"ref_hora\":\"18:30\",\"ref_para\":\"jefa.demo@ejemplo.mx\"}";
        mockMvc.perform(put("/v1/equipo/resumen-jefe/configuracion").with(tokenCon("ROLE_OPERATIVO"))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo)).andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/equipo/resumen-jefe/configuracion").with(tokenCon("ROLE_JEFE"))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo)).andExpect(status().isOk());
        ArgumentCaptor<SolicitudResumenJefeDto> captor = ArgumentCaptor.forClass(SolicitudResumenJefeDto.class);
        verify(resumenJefeService).guardarConfiguracion(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue())
                .isEqualTo(new SolicitudResumenJefeDto(true, List.of(0, 4), "18:30", "jefa.demo@ejemplo.mx"));
    }

    @Test
    void unaHoraOUnDiaFueraDeRangoResponde400SinLlegarAlService() throws Exception {
        for (String cuerpo : new String[]{
                "{\"ind_activo\":true,\"num_dias\":[4],\"ref_hora\":\"25:00\"}",
                "{\"ind_activo\":true,\"num_dias\":[7],\"ref_hora\":\"19:00\"}",
                "{\"ind_activo\":true,\"num_dias\":[],\"ref_hora\":\"19:00\"}"})
            mockMvc.perform(put("/v1/equipo/resumen-jefe/configuracion").with(tokenCon("ROLE_JEFE"))
                    .contentType(MediaType.APPLICATION_JSON).content(cuerpo)).andExpect(status().isBadRequest());
        verifyNoInteractions(resumenJefeService);
    }
}
