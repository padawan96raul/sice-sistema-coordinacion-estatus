package mx.gob.imss.mssice.equipo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.equipo.dto.ResponseServiceDto;
import mx.gob.imss.mssice.equipo.dto.SolicitudResumenJefeDto;
import mx.gob.imss.mssice.equipo.security.CodigoRol;
import mx.gob.imss.mssice.equipo.service.EquipoService;
import mx.gob.imss.mssice.equipo.service.ResumenJefeService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Tablero del equipo. El jefe ve a todo el equipo; el operativo, solo lo suyo (la misma pantalla, filtrada). */
@RestController
@CrossOrigin(origins = "*", allowedHeaders = "*")
@RequestMapping("/v1/equipo")
@RequiredArgsConstructor
@PreAuthorize(CodigoRol.LECTURA)
@Tag(name = "1 - Equipo", description = "Avance por operativo y proyecto, alertas de estatus sin actualizar y hallazgos abiertos.")
public class EquipoController {

    private final EquipoService equipoService;
    private final ResumenJefeService resumenJefeService;

    @Operation(summary = "Tablero: KPI, operativos, proyectos, sprints y alertas")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content)})
    @GetMapping("/resumen")
    public ResponseEntity<ResponseServiceDto> resumen() {
        ResponseServiceDto r = equipoService.resumen();
        return ResponseEntity.status(r.getCode()).body(r);
    }

    @Operation(summary = "Hallazgos abiertos del equipo, de mayor a menor severidad. Paginado, tope 200.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content)})
    @GetMapping("/incidencias")
    public ResponseEntity<ResponseServiceDto> incidencias(
            @Parameter(description = "Usuario de red del operativo") @RequestParam(value = "cveCuenta", required = false) String cveCuenta,
            @RequestParam(value = "idProyecto", required = false) Long idProyecto,
            @RequestParam(value = "severidad", required = false) String severidad,
            @RequestParam(value = "estado", required = false) String estado,
            @RequestParam(value = "asignado", required = false) String asignado,
            @RequestParam(value = "pagina", defaultValue = "0") int pagina,
            @Parameter(description = "Tope 200") @RequestParam(value = "tamano", defaultValue = "50") int tamano) {
        ResponseServiceDto r = equipoService.incidencias(cveCuenta, idProyecto, severidad, estado, asignado, pagina, tamano);
        return ResponseEntity.status(r.getCode()).body(r);
    }

    @Operation(summary = "Severidades, estados y asignados de los hallazgos abiertos, para los filtros")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content)})
    @GetMapping("/incidencias/filtros")
    public ResponseEntity<ResponseServiceDto> filtros() {
        ResponseServiceDto r = equipoService.filtrosIncidencias();
        return ResponseEntity.status(r.getCode()).body(r);
    }

    @Operation(summary = "Estatus de las últimas 12 semanas de un proyecto (tendencia)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "404", description = "No existe o es de otro operativo", content = @Content),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content)})
    @GetMapping("/proyectos/{idProyecto}/semanas")
    public ResponseEntity<ResponseServiceDto> semanas(@PathVariable("idProyecto") Long idProyecto) {
        ResponseServiceDto r = equipoService.semanas(idProyecto);
        return ResponseEntity.status(r.getCode()).body(r);
    }

    @Operation(summary = "Resumen al jefe: el correo como saldría hoy, sus destinatarios y su programación (solo jefe)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content),
            @ApiResponse(responseCode = "403", description = "No es jefe", content = @Content)})
    @PreAuthorize(CodigoRol.ADMINISTRACION)
    @GetMapping("/resumen-jefe")
    public ResponseEntity<ResponseServiceDto> resumenJefe() {
        ResponseServiceDto r = resumenJefeService.vistaPrevia();
        return ResponseEntity.status(r.getCode()).body(r);
    }

    @Operation(summary = "Envía ahora el resumen al jefe por el relay SMTP (solo jefe)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Enviado"),
            @ApiResponse(responseCode = "400", description = "Destinatario fuera de los dominios permitidos o inválido", content = @Content),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content),
            @ApiResponse(responseCode = "403", description = "No es jefe", content = @Content),
            @ApiResponse(responseCode = "409", description = "Sin destinatarios o sin proyectos activos", content = @Content),
            @ApiResponse(responseCode = "502", description = "El relay no aceptó el correo", content = @Content),
            @ApiResponse(responseCode = "503", description = "Relay SMTP apagado en este ambiente", content = @Content),
            @ApiResponse(responseCode = "504", description = "El relay no respondió a tiempo", content = @Content)})
    @PreAuthorize(CodigoRol.ADMINISTRACION)
    @PostMapping("/resumen-jefe/enviar")
    public ResponseEntity<ResponseServiceDto> enviarResumenJefe() {
        ResponseServiceDto r = resumenJefeService.enviar();
        return ResponseEntity.status(r.getCode()).body(r);
    }

    @Operation(summary = "Guarda la configuración del resumen al jefe: activo, días (0 = lunes), hora HH:MM y destinatarios (solo jefe)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Guardado"),
            @ApiResponse(responseCode = "400", description = "Día, hora o correo inválidos", content = @Content),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content),
            @ApiResponse(responseCode = "403", description = "No es jefe", content = @Content)})
    @PreAuthorize(CodigoRol.ADMINISTRACION)
    @PutMapping(value = "/resumen-jefe/configuracion", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ResponseServiceDto> configurarResumenJefe(@Valid @RequestBody SolicitudResumenJefeDto solicitud) {
        ResponseServiceDto r = resumenJefeService.guardarConfiguracion(solicitud);
        return ResponseEntity.status(r.getCode()).body(r);
    }
}
