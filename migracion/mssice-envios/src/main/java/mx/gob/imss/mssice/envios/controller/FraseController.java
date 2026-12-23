package mx.gob.imss.mssice.envios.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.envios.dto.FrasesDto;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;
import mx.gob.imss.mssice.envios.security.CodigoRol;
import mx.gob.imss.mssice.envios.service.FraseService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Frases sugeridas al capturar el avance. Sin lógica. */
@RestController
@CrossOrigin(origins = "*", allowedHeaders = "*")
@RequestMapping("/v1/frases")
@RequiredArgsConstructor
@PreAuthorize(CodigoRol.LECTURA)
@Tag(name = "4 - Frases sugeridas", description = "Frases de tareas, observaciones y nota que la pantalla del avance sugiere. "
        + "Una lista para todo el equipo; la administra el jefe.")
public class FraseController {

    private final FraseService fraseService;

    @Operation(summary = "Las frases vigentes por tipo (las de la 4.13 si nadie ha guardado).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content)})
    @GetMapping
    public ResponseEntity<ResponseServiceDto> consultar() {
        return responder(fraseService.consultar());
    }

    @Operation(summary = "Reemplaza las listas que vengan; una lista nula no se toca.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Guardadas"),
            @ApiResponse(responseCode = "400", description = "Una frase no cumple (FRASES_INVALIDAS); el mensaje dice cuál", content = @Content),
            @ApiResponse(responseCode = "403", description = "Solo el jefe", content = @Content)})
    @PreAuthorize(CodigoRol.ADMINISTRACION)
    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ResponseServiceDto> guardar(@RequestBody(required = false) FrasesDto frases) {
        return responder(fraseService.guardar(frases));
    }

    private static ResponseEntity<ResponseServiceDto> responder(ResponseServiceDto r) {
        return ResponseEntity.status(r.getCode()).body(r);
    }
}
