package mx.gob.imss.mssice.tfs.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.tfs.dto.ConfiguracionTfsDto;
import mx.gob.imss.mssice.tfs.dto.ResponseServiceDto;
import mx.gob.imss.mssice.tfs.security.CodigoRol;
import mx.gob.imss.mssice.tfs.service.TfsService;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Datos de TFS de un proyecto. Sin lógica: delega y propaga el status del sobre. */
@RestController
@CrossOrigin(origins = "*", allowedHeaders = "*")
@RequestMapping("/v1/proyectos/{idProyecto}/tfs")
@RequiredArgsConstructor
@PreAuthorize(CodigoRol.LECTURA)
@Tag(name = "1 - Datos de TFS", description = "Hallazgos, HU, tareas y casos de TFS de un proyecto: sincronizar, importar y consultar.")
public class TfsController {

    private final TfsService tfsService;

    @Operation(summary = "Configuración de TFS del proyecto, última sincronización y elementos por tipo.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token invalido", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content)})
    @GetMapping
    public ResponseEntity<ResponseServiceDto> consultarResumen(@PathVariable("idProyecto") Long idProyecto) {
        return responder(tfsService.consultarResumen(idProyecto));
    }

    @Operation(summary = "Guarda la URL de la consulta guardada de hallazgos y el enlace del proyecto en TFS.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Actualización exitosa"),
            @ApiResponse(responseCode = "400", description = "URL inválida o de un servidor no permitido", content = @Content),
            @ApiResponse(responseCode = "403", description = "Solo el operativo escribe", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content)})
    @PreAuthorize(CodigoRol.ESCRITURA)
    @PutMapping("/configuracion")
    public ResponseEntity<ResponseServiceDto> actualizarConfiguracion(@PathVariable("idProyecto") Long idProyecto,
                                                                      @RequestBody ConfiguracionTfsDto configuracion) {
        return responder(tfsService.actualizarConfiguracion(idProyecto, configuracion));
    }

    @Operation(summary = "Trae de TFS los hallazgos de la consulta guardada con la cuenta de servicio y reemplaza los anteriores.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Hallazgos cargados"),
            @ApiResponse(responseCode = "403", description = "Solo el operativo escribe", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content),
            @ApiResponse(responseCode = "409", description = "El proyecto no tiene URL de consulta", content = @Content),
            @ApiResponse(responseCode = "502", description = "TFS rechazó la consulta o respondió mal", content = @Content),
            @ApiResponse(responseCode = "503", description = "TFS no está habilitado en este ambiente", content = @Content),
            @ApiResponse(responseCode = "504", description = "TFS tardó demasiado", content = @Content)})
    @PreAuthorize(CodigoRol.ESCRITURA)
    @PostMapping("/sincronizar")
    public ResponseEntity<ResponseServiceDto> sincronizar(@PathVariable("idProyecto") Long idProyecto) {
        return responder(tfsService.sincronizar(idProyecto));
    }

    @Operation(summary = "Carga un archivo exportado de TFS (CSV, TSV o XLSX) o la tabla pegada, para un tipo, y reemplaza los anteriores.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Elementos cargados"),
            @ApiResponse(responseCode = "400", description = "Tipo inválido o archivo que no se puede leer", content = @Content),
            @ApiResponse(responseCode = "403", description = "Solo el operativo escribe", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content)})
    @PreAuthorize(CodigoRol.ESCRITURA)
    @PostMapping(value = "/importar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResponseServiceDto> importar(
            @PathVariable("idProyecto") Long idProyecto,
            @Parameter(description = "hu, hallazgo, tarea o caso.") @RequestParam("tipo") String tipo,
            @RequestPart(value = "archivo", required = false) MultipartFile archivo,
            @Parameter(description = "Tabla copiada de TFS o Excel; se usa si no viene archivo.")
            @RequestParam(value = "texto", required = false) String texto) {
        return responder(tfsService.importar(idProyecto, tipo, archivo, texto));
    }

    @Operation(summary = "Elementos de TFS vigentes del proyecto, paginados.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "400", description = "Tipo inválido", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content)})
    @GetMapping("/elementos")
    public ResponseEntity<ResponseServiceDto> consultarElementos(
            @PathVariable("idProyecto") Long idProyecto,
            @Parameter(description = "hu, hallazgo, tarea o caso; vacío trae todos.") @RequestParam(value = "tipo", required = false) String tipo,
            @Parameter(description = "Pagina solicitada, base cero.") @RequestParam(value = "pagina", defaultValue = "0") int pagina,
            @Parameter(description = "Renglones por pagina (maximo 200).") @RequestParam(value = "tamano", defaultValue = "50") int tamano) {
        return responder(tfsService.consultarElementos(idProyecto, tipo, pagina, tamano));
    }

    private static ResponseEntity<ResponseServiceDto> responder(ResponseServiceDto respuesta) {
        return ResponseEntity.status(respuesta.getCode()).body(respuesta);
    }
}
