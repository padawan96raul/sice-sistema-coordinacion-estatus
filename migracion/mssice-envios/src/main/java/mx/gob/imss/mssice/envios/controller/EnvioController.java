package mx.gob.imss.mssice.envios.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;
import mx.gob.imss.mssice.envios.security.CodigoRol;
import mx.gob.imss.mssice.envios.service.EnvioService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Historial de envíos. */
@RestController
@CrossOrigin(origins = "*", allowedHeaders = "*")
@RequestMapping("/v1/envios")
@RequiredArgsConstructor
@PreAuthorize(CodigoRol.LECTURA)
@Tag(name = "2 - Historial de envíos", description = "Lo que se envió, se dejó como .eml o falló, más reciente primero.")
public class EnvioController {

    private final EnvioService envioService;

    @Operation(summary = "Historial paginado. El jefe ve todos; el operativo, los de sus proyectos.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content)})
    @GetMapping
    public ResponseEntity<ResponseServiceDto> historial(
            @Parameter(description = "Solo los de este proyecto") @RequestParam(value = "idProyecto", required = false) Long idProyecto,
            @RequestParam(value = "pagina", defaultValue = "0") int pagina,
            @Parameter(description = "Tope 200") @RequestParam(value = "tamano", defaultValue = "20") int tamano) {
        ResponseServiceDto r = envioService.historial(idProyecto, pagina, tamano);
        return ResponseEntity.status(r.getCode()).body(r);
    }
}
