package mx.gob.imss.mssice.proyectos.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.proyectos.dto.ProyectoSolicitudDto;
import mx.gob.imss.mssice.proyectos.dto.ResponseServiceDto;
import mx.gob.imss.mssice.proyectos.security.CodigoRol;
import mx.gob.imss.mssice.proyectos.service.ProyectoService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Proyectos de SICE. Sin logica: delega y propaga el status del sobre. */
@Slf4j
@RestController
@CrossOrigin(origins = "*", allowedHeaders = "*")
@RequestMapping("/v1/proyectos")
@RequiredArgsConstructor
@PreAuthorize(CodigoRol.LECTURA)
@Tag(name = "1 - Proyectos", description = "Proyectos de pruebas QA, sus destinatarios y su pausa.")
public class ProyectoController {

    private final ProyectoService proyectoService;

    @Operation(summary = "Proyectos vigentes: los propios para el operativo, todos para el jefe.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token invalido", content = @Content),
            @ApiResponse(responseCode = "403", description = "El rol del token no tiene permiso de lectura", content = @Content)})
    @GetMapping
    public ResponseEntity<ResponseServiceDto> consultarProyectos(
            @Parameter(description = "Texto a buscar en el nombre del proyecto.")
            @RequestParam(value = "busqueda", required = false) String busqueda,
            @Parameter(description = "Pagina solicitada, base cero.")
            @RequestParam(value = "pagina", defaultValue = "0") int pagina,
            @Parameter(description = "Renglones por pagina (maximo 200).")
            @RequestParam(value = "tamano", defaultValue = "20") int tamano) {
        log.info("Consultando proyectos (busqueda={}, pagina={}, tamano={})", busqueda, pagina, tamano);
        return responder(proyectoService.consultarProyectos(busqueda, pagina, tamano));
    }

    @Operation(summary = "El equipo: cuentas vigentes con correo, para ponerlas en copia del correo de un proyecto.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token invalido", content = @Content)})
    @GetMapping("/equipo")
    public ResponseEntity<ResponseServiceDto> consultarEquipo() {
        return responder(proyectoService.consultarEquipo());
    }

    @Operation(summary = "Un proyecto con sus destinatarios, días de envío e integrantes en copia.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token invalido", content = @Content),
            @ApiResponse(responseCode = "403", description = "El rol del token no tiene permiso de lectura", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content)})
    @GetMapping("/{idProyecto:\\d+}")
    public ResponseEntity<ResponseServiceDto> consultarProyecto(@PathVariable("idProyecto") Long idProyecto) {
        return responder(proyectoService.consultarProyecto(idProyecto));
    }

    @Operation(summary = "Registra un proyecto del operativo que llama, con al menos un destinatario.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Proyecto registrado"),
            @ApiResponse(responseCode = "400", description = "Datos invalidos", content = @Content),
            @ApiResponse(responseCode = "401", description = "Sin token o token invalido", content = @Content),
            @ApiResponse(responseCode = "403", description = "No es operativo o no tiene cuenta en SICE", content = @Content)})
    @PostMapping
    @PreAuthorize(CodigoRol.ESCRITURA)
    public ResponseEntity<ResponseServiceDto> registrarProyecto(@RequestBody ProyectoSolicitudDto solicitud) {
        return responder(proyectoService.registrarProyecto(solicitud));
    }

    @Operation(summary = "Actualiza un proyecto propio y reemplaza sus destinatarios.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Actualizacion exitosa"),
            @ApiResponse(responseCode = "400", description = "Datos invalidos", content = @Content),
            @ApiResponse(responseCode = "401", description = "Sin token o token invalido", content = @Content),
            @ApiResponse(responseCode = "403", description = "No es operativo", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content)})
    @PutMapping("/{idProyecto}")
    @PreAuthorize(CodigoRol.ESCRITURA)
    public ResponseEntity<ResponseServiceDto> actualizarProyecto(@PathVariable("idProyecto") Long idProyecto,
                                                                 @RequestBody ProyectoSolicitudDto solicitud) {
        return responder(proyectoService.actualizarProyecto(idProyecto, solicitud));
    }

    @Operation(summary = "Pausa o reanuda los envios de un proyecto propio (ind_pausado, H-01).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Actualizacion exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token invalido", content = @Content),
            @ApiResponse(responseCode = "403", description = "No es operativo", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content)})
    @PatchMapping("/{idProyecto}/pausa")
    @PreAuthorize(CodigoRol.ESCRITURA)
    public ResponseEntity<ResponseServiceDto> cambiarPausa(@PathVariable("idProyecto") Long idProyecto,
                                                           @RequestParam("pausado") boolean pausado) {
        return responder(proyectoService.cambiarPausa(idProyecto, pausado));
    }

    @Operation(summary = "Baja logica de un proyecto propio.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Eliminacion exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token invalido", content = @Content),
            @ApiResponse(responseCode = "403", description = "No es operativo", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content)})
    @DeleteMapping("/{idProyecto}")
    @PreAuthorize(CodigoRol.ESCRITURA)
    public ResponseEntity<ResponseServiceDto> darDeBaja(@PathVariable("idProyecto") Long idProyecto) {
        return responder(proyectoService.darDeBaja(idProyecto));
    }

    private ResponseEntity<ResponseServiceDto> responder(ResponseServiceDto response) {
        return ResponseEntity.status(response.getCode()).body(response);
    }
}
