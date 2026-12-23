package mx.gob.imss.mssice.equipo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.equipo.dto.ResponseServiceDto;
import mx.gob.imss.mssice.equipo.dto.SolicitudEvaluacionDto;
import mx.gob.imss.mssice.equipo.security.CodigoRol;
import mx.gob.imss.mssice.equipo.service.EvaluacionService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Opiniones sobre las pantallas de SICE. */
@RestController
@CrossOrigin(origins = "*", allowedHeaders = "*")
@RequestMapping("/v1/evaluaciones")
@RequiredArgsConstructor
@PreAuthorize(CodigoRol.LECTURA)
@Tag(name = "2 - Evaluaciones", description = "Qué tan útil es cada pantalla: la deja cualquiera, la lee el jefe.")
public class EvaluacionController {

    private final EvaluacionService evaluacionService;

    @Operation(summary = "Deja una opinión (util, mejorar o descartar) sobre una pantalla")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Se guardó"),
            @ApiResponse(responseCode = "400", description = "Pantalla u opinión no válida", content = @Content),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content)})
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ResponseServiceDto> registrar(@Valid @RequestBody SolicitudEvaluacionDto solicitud) {
        ResponseServiceDto r = evaluacionService.registrar(solicitud);
        return ResponseEntity.status(r.getCode()).body(r);
    }

    @Operation(summary = "Opiniones, más recientes primero. Solo el jefe.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "403", description = "No es jefe", content = @Content),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content)})
    @PreAuthorize(CodigoRol.ADMINISTRACION)
    @GetMapping
    public ResponseEntity<ResponseServiceDto> listar(
            @RequestParam(value = "pantalla", required = false) String pantalla,
            @RequestParam(value = "pagina", defaultValue = "0") int pagina,
            @RequestParam(value = "tamano", defaultValue = "50") int tamano) {
        ResponseServiceDto r = evaluacionService.listar(pantalla, pagina, tamano);
        return ResponseEntity.status(r.getCode()).body(r);
    }
}
