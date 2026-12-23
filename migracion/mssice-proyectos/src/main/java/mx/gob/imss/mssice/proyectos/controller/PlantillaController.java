package mx.gob.imss.mssice.proyectos.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.proyectos.dto.PlantillaDto;
import mx.gob.imss.mssice.proyectos.dto.ResponseServiceDto;
import mx.gob.imss.mssice.proyectos.security.CodigoRol;
import mx.gob.imss.mssice.proyectos.service.PlantillaService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Plantillas de los textos del correo. Sin logica: delega y propaga el status del sobre. */
@RestController
@CrossOrigin(origins = "*", allowedHeaders = "*")
@RequestMapping("/v1/plantillas")
@RequiredArgsConstructor
@PreAuthorize(CodigoRol.LECTURA)
@Tag(name = "2 - Plantillas", description = "Plantillas del equipo para llenar asunto, saludo, introducción y cierre del correo.")
public class PlantillaController {

    private final PlantillaService plantillaService;

    @Operation(summary = "Plantillas vigentes, para aplicarlas a un proyecto.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token invalido", content = @Content)})
    @GetMapping
    public ResponseEntity<ResponseServiceDto> consultar() {
        return responder(plantillaService.consultar());
    }

    @Operation(summary = "Registra una plantilla (solo el jefe).")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Plantilla registrada"),
            @ApiResponse(responseCode = "400", description = "Datos invalidos", content = @Content),
            @ApiResponse(responseCode = "403", description = "No es jefe", content = @Content),
            @ApiResponse(responseCode = "409", description = "Nombre repetido", content = @Content)})
    @PostMapping
    @PreAuthorize(CodigoRol.ADMINISTRACION)
    public ResponseEntity<ResponseServiceDto> registrar(@RequestBody PlantillaDto solicitud) {
        return responder(plantillaService.registrar(solicitud));
    }

    @Operation(summary = "Actualiza una plantilla (solo el jefe).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Actualizacion exitosa"),
            @ApiResponse(responseCode = "400", description = "Datos invalidos", content = @Content),
            @ApiResponse(responseCode = "403", description = "No es jefe", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe", content = @Content),
            @ApiResponse(responseCode = "409", description = "Nombre repetido", content = @Content)})
    @PutMapping("/{id}")
    @PreAuthorize(CodigoRol.ADMINISTRACION)
    public ResponseEntity<ResponseServiceDto> actualizar(@PathVariable("id") Long id, @RequestBody PlantillaDto solicitud) {
        return responder(plantillaService.actualizar(id, solicitud));
    }

    @Operation(summary = "Baja logica de una plantilla (solo el jefe). Los proyectos que ya la aplicaron conservan sus textos.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Eliminacion exitosa"),
            @ApiResponse(responseCode = "403", description = "No es jefe", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe", content = @Content)})
    @DeleteMapping("/{id}")
    @PreAuthorize(CodigoRol.ADMINISTRACION)
    public ResponseEntity<ResponseServiceDto> darDeBaja(@PathVariable("id") Long id) {
        return responder(plantillaService.darDeBaja(id));
    }

    private static ResponseEntity<ResponseServiceDto> responder(ResponseServiceDto r) {
        return ResponseEntity.status(r.getCode()).body(r);
    }
}
