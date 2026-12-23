package mx.gob.imss.mssice.cuentas.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.cuentas.dto.CuentaSolicitudDto;
import mx.gob.imss.mssice.cuentas.dto.ResponseServiceDto;
import mx.gob.imss.mssice.cuentas.security.CodigoRol;
import mx.gob.imss.mssice.cuentas.service.CuentaService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Cuentas de SICE: quien puede entrar y con que rol. Solo el jefe de area. */
@RestController
@CrossOrigin(origins = "*", allowedHeaders = "*")
@RequestMapping("/v1/cuentas")
@RequiredArgsConstructor
@PreAuthorize(CodigoRol.ADMINISTRACION)
@Tag(name = "2 - Cuentas", description = "Alta, edición, aprobación y baja de cuentas. Solo jefe de área.")
public class CuentaController {

    private final CuentaService cuentaService;

    @Operation(summary = "Cuentas vigentes, primero las pendientes de aprobar.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content),
            @ApiResponse(responseCode = "403", description = "No es jefe de área", content = @Content)})
    @GetMapping
    public ResponseEntity<ResponseServiceDto> consultarCuentas(
            @Parameter(description = "Texto a buscar en el usuario de red o el nombre.")
            @RequestParam(value = "busqueda", required = false) String busqueda,
            @Parameter(description = "Página solicitada, base cero.")
            @RequestParam(value = "pagina", defaultValue = "0") int pagina,
            @Parameter(description = "Renglones por página (máximo 200).")
            @RequestParam(value = "tamano", defaultValue = "20") int tamano) {
        return responder(cuentaService.consultarCuentas(busqueda, pagina, tamano));
    }

    @Operation(summary = "Una cuenta vigente.")
    @GetMapping("/{idCuenta}")
    public ResponseEntity<ResponseServiceDto> consultarCuenta(@PathVariable("idCuenta") Long idCuenta) {
        return responder(cuentaService.consultarCuenta(idCuenta));
    }

    @Operation(summary = "Da de alta un usuario de red con su rol (o reactiva el que estaba de baja).")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Cuenta registrada"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos", content = @Content),
            @ApiResponse(responseCode = "409", description = "Ya existe una cuenta vigente con ese usuario", content = @Content)})
    @PostMapping
    public ResponseEntity<ResponseServiceDto> registrarCuenta(@RequestBody CuentaSolicitudDto solicitud) {
        return responder(cuentaService.registrarCuenta(solicitud));
    }

    @Operation(summary = "Cambia nombre, correo, rol o aprueba una cuenta pendiente.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Actualización exitosa"),
            @ApiResponse(responseCode = "404", description = "No existe", content = @Content),
            @ApiResponse(responseCode = "409", description = "Intento de cambiar el rol propio", content = @Content)})
    @PutMapping("/{idCuenta}")
    public ResponseEntity<ResponseServiceDto> actualizarCuenta(@PathVariable("idCuenta") Long idCuenta,
                                                               @RequestBody CuentaSolicitudDto solicitud) {
        return responder(cuentaService.actualizarCuenta(idCuenta, solicitud));
    }

    @Operation(summary = "Baja lógica de una cuenta (no la propia).")
    @DeleteMapping("/{idCuenta}")
    public ResponseEntity<ResponseServiceDto> darDeBaja(@PathVariable("idCuenta") Long idCuenta) {
        return responder(cuentaService.darDeBaja(idCuenta));
    }

    @Operation(summary = "Solo en el modo servidor del equipo: nueva contraseña temporal para la cuenta (la desbloquea). Se muestra una sola vez.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Contraseña restablecida"),
            @ApiResponse(responseCode = "404", description = "No existe, o SICE usa el Directorio Activo", content = @Content),
            @ApiResponse(responseCode = "409", description = "Es la cuenta propia", content = @Content)})
    @PostMapping("/{idCuenta}/contrasena")
    public ResponseEntity<ResponseServiceDto> restablecerContrasena(@PathVariable("idCuenta") Long idCuenta) {
        return responder(cuentaService.restablecerContrasena(idCuenta));
    }

    private ResponseEntity<ResponseServiceDto> responder(ResponseServiceDto response) {
        return ResponseEntity.status(response.getCode()).body(response);
    }
}
