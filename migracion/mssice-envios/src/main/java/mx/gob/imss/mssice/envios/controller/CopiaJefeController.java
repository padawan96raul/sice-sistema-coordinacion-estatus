package mx.gob.imss.mssice.envios.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.envios.dto.CopiaJefeDto;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;
import mx.gob.imss.mssice.envios.security.CodigoRol;
import mx.gob.imss.mssice.envios.service.CopiaJefeService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Copia de cada correo de estatus al jefe de área. Sin lógica. */
@RestController
@CrossOrigin(origins = "*", allowedHeaders = "*")
@RequestMapping("/v1/copia-jefe")
@RequiredArgsConstructor
@PreAuthorize(CodigoRol.ADMINISTRACION)
@Tag(name = "5 - Copia al jefe", description = "Si cada correo de estatus lleva al jefe de área en CC y a quién. "
        + "Una configuración para todo el equipo; solo el jefe.")
public class CopiaJefeController {

    private final CopiaJefeService copiaJefeService;

    @Operation(summary = "Lo guardado, a quién va la copia hoy y sus avisos.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content),
            @ApiResponse(responseCode = "403", description = "Solo el jefe", content = @Content)})
    @GetMapping
    public ResponseEntity<ResponseServiceDto> consultar() {
        return responder(copiaJefeService.consultar());
    }

    @Operation(summary = "Guarda si va encendida y a quién (vacío = los jefes con correo en su cuenta).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Guardada"),
            @ApiResponse(responseCode = "400", description = "Falta ind_activa (COPIA_INVALIDA), un correo no es válido (CORREO_INVALIDO) o son más de 20", content = @Content),
            @ApiResponse(responseCode = "403", description = "Solo el jefe", content = @Content)})
    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ResponseServiceDto> guardar(@RequestBody(required = false) CopiaJefeDto solicitud) {
        return responder(copiaJefeService.guardar(solicitud));
    }

    private static ResponseEntity<ResponseServiceDto> responder(ResponseServiceDto r) {
        return ResponseEntity.status(r.getCode()).body(r);
    }
}
