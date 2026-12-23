package mx.gob.imss.mssice.cuentas.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import mx.gob.imss.mssice.cuentas.dto.CuentaDto;
import mx.gob.imss.mssice.cuentas.dto.PageResponseDto;
import mx.gob.imss.mssice.cuentas.dto.ResponseServiceDto;
import mx.gob.imss.mssice.cuentas.helpers.HelpersResponseService;
import mx.gob.imss.mssice.cuentas.security.DecodificadorTokens;
import mx.gob.imss.mssice.cuentas.security.ListaNegraTokens;
import mx.gob.imss.mssice.cuentas.security.SecurityConfig;
import mx.gob.imss.mssice.cuentas.service.CuentaService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Capa web de cuentas: servicio simulado, seguridad real. Solo el jefe entra. */
@WebMvcTest(CuentaController.class)
@Import({SecurityConfig.class, DecodificadorTokens.class, ListaNegraTokens.class, HelpersResponseService.class})
class CuentaControllerTest {

    @Autowired MockMvc mvc;
    @Autowired HelpersResponseService helpers;
    @MockitoBean CuentaService cuentaService;

    private static RequestPostProcessor token(String rol) {
        return jwt().jwt(j -> j.subject("jefa.demo")).authorities(new SimpleGrantedAuthority(rol));
    }

    @Test
    void elJefeVeLasCuentasEnSnakeCase() throws Exception {
        PageResponseDto<CuentaDto> pagina = PageResponseDto.<CuentaDto>builder()
                .content(List.of(CuentaDto.builder().idCuenta(3L).cveCuenta("ana.demo").nomCuenta("Ana (demo)")
                        .cveRol("operativo").indPendiente(true).build()))
                .pageNumber(0).pageSize(20).totalElements(1).totalPages(1).last(true).build();
        given(cuentaService.consultarCuentas(any(), anyInt(), anyInt())).willReturn(helpers.buildExito("Consulta exitosa.", pagina));

        mvc.perform(get("/v1/cuentas").with(token("ROLE_JEFE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content[0].cve_cuenta").value("ana.demo"))
                .andExpect(jsonPath("$.data.content[0].ind_pendiente").value(true));
    }

    @Test
    void elOperativoNoAdministraCuentas() throws Exception {
        mvc.perform(get("/v1/cuentas").with(token("ROLE_OPERATIVO")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));
        verifyNoInteractions(cuentaService);
    }

    @Test
    void sinTokenResponde401() throws Exception {
        mvc.perform(get("/v1/cuentas")).andExpect(status().isUnauthorized());
    }

    @Test
    void elAltaPropagaEl201DelServicio() throws Exception {
        ResponseServiceDto creado = helpers.buildExito("La información se guardó correctamente.",
                CuentaDto.builder().idCuenta(4L).cveCuenta("luis.demo").build());
        creado.setCode(201);
        given(cuentaService.registrarCuenta(any())).willReturn(creado);

        mvc.perform(post("/v1/cuentas").with(token("ROLE_JEFE")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cve_cuenta\":\"luis.demo\",\"nom_cuenta\":\"Luis (demo)\",\"cve_rol\":\"operativo\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id_cuenta").value(4));
    }

    @Test
    void elJefeRestableceUnaContrasenaYSeMuestraUnaVez() throws Exception {
        given(cuentaService.restablecerContrasena(4L)).willReturn(helpers.buildExito("Contraseña restablecida.",
                CuentaDto.builder().idCuenta(4L).cveCuenta("luis.demo").indTieneContrasena(true).contrasenaTemporal("Abc234defg").build()));
        mvc.perform(post("/v1/cuentas/4/contrasena").with(token("ROLE_JEFE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contrasena_temporal").value("Abc234defg"))
                .andExpect(jsonPath("$.data.ind_tiene_contrasena").value(true));
        mvc.perform(post("/v1/cuentas/4/contrasena").with(token("ROLE_OPERATIVO"))).andExpect(status().isForbidden());
    }

    @Test
    void sinContrasenaTemporalNoSaleElCampo() throws Exception {
        given(cuentaService.consultarCuenta(4L)).willReturn(helpers.buildExito("Consulta exitosa.",
                CuentaDto.builder().idCuenta(4L).cveCuenta("luis.demo").build()));
        mvc.perform(get("/v1/cuentas/4").with(token("ROLE_JEFE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contrasena_temporal").doesNotExist());
    }
}
