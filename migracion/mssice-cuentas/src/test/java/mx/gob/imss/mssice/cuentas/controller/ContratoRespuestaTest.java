package mx.gob.imss.mssice.cuentas.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import mx.gob.imss.mssice.cuentas.exception.IntentionalException;
import mx.gob.imss.mssice.cuentas.helpers.HelpersResponseService;
import mx.gob.imss.mssice.cuentas.security.DecodificadorTokens;
import mx.gob.imss.mssice.cuentas.security.ListaNegraTokens;
import mx.gob.imss.mssice.cuentas.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.*;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ContratoRespuestaTest.PruebaController.class)
@Import({SecurityConfig.class, DecodificadorTokens.class, ListaNegraTokens.class, HelpersResponseService.class, ContratoRespuestaTest.PruebaController.class})
class ContratoRespuestaTest {
    @Autowired MockMvc mvc;
    @RestController
    @RequestMapping("/prueba-contrato")
    static class PruebaController {
        record Entrada(@NotBlank String nombre) { }
        @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
        Object registrar(@Valid @RequestBody Entrada entrada) { return entrada; }
        @GetMapping("/cantidad")
        Object cantidad(@RequestParam int numero) { return numero; }
        @GetMapping("/negocio")
        Object negocio() throws IntentionalException { throw new IntentionalException("El registro ya fue procesado.", org.springframework.http.HttpStatus.CONFLICT, "REGISTRO_PROCESADO"); }
        @GetMapping("/inesperado")
        Object inesperado() { throw new IllegalStateException("SQL interno que nunca debe salir"); }
        @GetMapping("/exito")
        ResponseEntity<?> exito() { return ResponseEntity.ok(new HelpersResponseService().buildExito("Registro consultado.", null)); }
    }

    private ResultActions error(ResultActions resultado, int status, String errorCode) throws Exception {
        return resultado.andExpect(status().is(status)).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false)).andExpect(jsonPath("$.code").value(status))
                .andExpect(jsonPath("$.errorCode").value(errorCode)).andExpect(jsonPath("$.businessMessage").isNotEmpty())
                .andExpect(jsonPath("$.data").doesNotExist()).andExpect(jsonPath("$.trace").doesNotExist());
    }
    @Test void parametroInvalidoResponde400() throws Exception {
        error(mvc.perform(get("/prueba-contrato/cantidad").param("numero", "texto").with(jwt())), 400, "INVALID_REQUEST");
    }
    @Test void validacionDeCamposResponde400SinExponerValores() throws Exception {
        error(mvc.perform(post("/prueba-contrato").with(jwt()).contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"\"}")), 400, "INVALID_REQUEST");
    }
    @Test void jsonMalformadoResponde400() throws Exception {
        error(mvc.perform(post("/prueba-contrato").with(jwt()).contentType(MediaType.APPLICATION_JSON).content("{")), 400, "INVALID_REQUEST");
    }
    @Test void metodoInvalidoConservaAllow() throws Exception {
        error(mvc.perform(delete("/prueba-contrato").with(jwt())), 405, "METHOD_NOT_ALLOWED").andExpect(header().exists("Allow"));
    }
    @Test void tipoNoSoportadoResponde415() throws Exception {
        error(mvc.perform(post("/prueba-contrato").with(jwt()).contentType(MediaType.TEXT_PLAIN).content("texto")), 415, "UNSUPPORTED_MEDIA_TYPE");
    }
    @Test void negocioConservaIdentificadorYMensaje() throws Exception {
        error(mvc.perform(get("/prueba-contrato/negocio").with(jwt())), 409, "REGISTRO_PROCESADO")
                .andExpect(jsonPath("$.businessMessage").value("El registro ya fue procesado."));
    }
    @Test void falloInesperadoNoFiltraDetalleInterno() throws Exception {
        error(mvc.perform(get("/prueba-contrato/inesperado").with(jwt())), 500, "INTERNAL_ERROR")
                .andExpect(jsonPath("$.businessMessage").value("No fue posible completar la operación. Intenta más tarde."));
    }
    @Test void rutaDesconocidaResponde404() throws Exception {
        error(mvc.perform(get("/ruta-ausente").with(jwt())), 404, "RESOURCE_NOT_FOUND");
    }
    @Test void seguridadResponde401ConElMismoContrato() throws Exception {
        error(mvc.perform(get("/prueba-contrato/exito")), 401, "UNAUTHENTICATED");
    }
    @Test void exitoPermiteDataNuloYOmiteErrorCode() throws Exception {
        mvc.perform(get("/prueba-contrato/exito").with(jwt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true)).andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.businessMessage").value("Registro consultado.")).andExpect(jsonPath("$.errorCode").doesNotExist());
    }
}
