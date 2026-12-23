package mx.gob.imss.mssice.tfs.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.tfs.dto.ResponseServiceDto;
import mx.gob.imss.mssice.tfs.dto.SolicitudSincronizacionTfsDto;
import mx.gob.imss.mssice.tfs.security.CodigoRol;
import mx.gob.imss.mssice.tfs.service.SincronizacionTfsService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Periodo de la sincronización automática de TFS. Solo el jefe. Sin lógica: delega y propaga el status del sobre. */
@RestController
@CrossOrigin(origins = "*", allowedHeaders = "*")
@RequestMapping("/v1/tfs/sincronizacion")
@RequiredArgsConstructor
@PreAuthorize(CodigoRol.ADMINISTRACION)
@Tag(name = "2 - Sincronización automática", description = "Cada cuántos minutos se sincronizan los proyectos con TFS (tfs_sync_minutos).")
public class SincronizacionTfsController {

    private final SincronizacionTfsService servicio;

    @Operation(summary = "Periodo vigente y si el programador y la conexión con TFS están encendidos en este ambiente.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token invalido", content = @Content),
            @ApiResponse(responseCode = "403", description = "Solo el jefe", content = @Content)})
    @GetMapping
    public ResponseEntity<ResponseServiceDto> consultar() {
        return responder(servicio.consultar());
    }

    @Operation(summary = "Guarda el periodo: 0 (solo antes de cada envío) a 1440 minutos.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Actualización exitosa"),
            @ApiResponse(responseCode = "400", description = "Minutos fuera de 0 a 1440", content = @Content),
            @ApiResponse(responseCode = "401", description = "Sin token o token invalido", content = @Content),
            @ApiResponse(responseCode = "403", description = "Solo el jefe", content = @Content)})
    @PutMapping
    public ResponseEntity<ResponseServiceDto> guardar(@RequestBody SolicitudSincronizacionTfsDto solicitud) {
        return responder(servicio.guardar(solicitud));
    }

    private static ResponseEntity<ResponseServiceDto> responder(ResponseServiceDto r) {
        return ResponseEntity.status(r.getCode()).body(r);
    }
}
