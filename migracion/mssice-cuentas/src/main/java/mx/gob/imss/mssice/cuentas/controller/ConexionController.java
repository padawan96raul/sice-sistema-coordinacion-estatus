package mx.gob.imss.mssice.cuentas.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.cuentas.dto.ConexionSolicitudDto;
import mx.gob.imss.mssice.cuentas.dto.ResponseServiceDto;
import mx.gob.imss.mssice.cuentas.security.CodigoRol;
import mx.gob.imss.mssice.cuentas.service.ConexionService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** «Mi conexión»: cada quien la suya, operativo o jefe. Sin lógica: delega y propaga el status del sobre. */
@RestController
@CrossOrigin(origins = "*", allowedHeaders = "*")
@RequestMapping("/v1/mi-conexion")
@RequiredArgsConstructor
@PreAuthorize(CodigoRol.LECTURA)
@Tag(name = "3 - Mi conexión", description = "Contraseña del Instituto con que SICE entra a TFS y al correo a nombre de quien llama.")
public class ConexionController {

    private final ConexionService conexionService;

    @Operation(summary = "Estado de la conexión: usuario, desde cuándo, y si hay que pedir la contraseña otra vez. Nunca la devuelve.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content)})
    @GetMapping
    public ResponseEntity<ResponseServiceDto> consultar() {
        return responder(conexionService.consultar());
    }

    @Operation(summary = "Guarda (cifrada) la contraseña del Instituto y limpia los rechazos anteriores.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Guardada"),
            @ApiResponse(responseCode = "400", description = "Falta la contraseña o el usuario no es válido", content = @Content),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content)})
    @PutMapping
    public ResponseEntity<ResponseServiceDto> guardar(@RequestBody ConexionSolicitudDto solicitud) {
        return responder(conexionService.guardar(solicitud));
    }

    @Operation(summary = "Quitar mi contraseña: SICE la borra y deja de usarla para TFS y el correo hasta que se vuelva a capturar.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Quitada (o no había ninguna)"),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content)})
    @DeleteMapping
    public ResponseEntity<ResponseServiceDto> quitar() {
        return responder(conexionService.quitar());
    }

    private static ResponseEntity<ResponseServiceDto> responder(ResponseServiceDto r) {
        return ResponseEntity.status(r.getCode()).body(r);
    }
}
