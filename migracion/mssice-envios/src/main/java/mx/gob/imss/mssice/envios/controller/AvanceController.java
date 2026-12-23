package mx.gob.imss.mssice.envios.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.envios.dto.ArchivoDescarga;
import mx.gob.imss.mssice.envios.dto.AvanceDto;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;
import mx.gob.imss.mssice.envios.security.CodigoRol;
import mx.gob.imss.mssice.envios.service.AvanceService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Avance que lleva el correo: tabla de ejecución, resumen de actividades, enlaces y nota. Sin lógica. */
@RestController
@CrossOrigin(origins = "*", allowedHeaders = "*")
@RequestMapping("/v1/proyectos/{idProyecto}/avance")
@RequiredArgsConstructor
@PreAuthorize(CodigoRol.LECTURA)
@Tag(name = "3 - Avance del correo", description = "Captura de la tabla de ejecución, el resumen de actividades, los enlaces y la nota, "
        + "y el formato de Excel de la ejecución de casos de prueba.")
public class AvanceController {

    static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final AvanceService avanceService;

    @Operation(summary = "El avance guardado (o lo que se propone si no hay) y los porcentajes que saldrían en el correo.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content)})
    @GetMapping
    public ResponseEntity<ResponseServiceDto> consultar(@PathVariable("idProyecto") Long idProyecto) {
        return responder(avanceService.consultar(idProyecto));
    }

    @Operation(summary = "Guarda el avance y la nota. Reemplaza lo anterior completo.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Guardado"),
            @ApiResponse(responseCode = "400", description = "Un dato no cumple (AVANCE_INVALIDO); el mensaje dice cuál", content = @Content),
            @ApiResponse(responseCode = "403", description = "Solo el operativo dueño", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content)})
    @PreAuthorize(CodigoRol.ESCRITURA)
    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ResponseServiceDto> guardar(@PathVariable("idProyecto") Long idProyecto,
                                                      @RequestBody(required = false) AvanceDto avance) {
        return responder(avanceService.guardar(idProyecto, avance));
    }

    @Operation(summary = "Formato de Excel de la ejecución de casos de prueba, con los criterios de aceptación y la tabla guardada.",
            description = "Responde el archivo .xlsx. Los errores llegan en el sobre de respuesta, en JSON.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "El archivo .xlsx", content = @Content(mediaType = XLSX)),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content)})
    @GetMapping(value = "/formato", produces = {XLSX, MediaType.APPLICATION_JSON_VALUE})
    public ResponseEntity<?> descargarFormato(@PathVariable("idProyecto") Long idProyecto) {
        ArchivoDescarga archivo = avanceService.descargarFormato(idProyecto);
        if (archivo.error() != null)
            return ResponseEntity.status(archivo.error().getCode()).contentType(MediaType.APPLICATION_JSON).body(archivo.error());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(XLSX))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(archivo.nombre(), StandardCharsets.UTF_8).build().toString())
                .body(archivo.datos());
    }

    @Operation(summary = "Carga el formato lleno (o el SGMP de Diseño y Ejecución de Pruebas). Si cumple, reemplaza la tabla de ejecución.",
            description = "Acepta .xlsx o .csv. Si una fila no cumple, no se guarda nada y el mensaje dice hoja, fila y columna.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cargado; responde el avance con los porcentajes"),
            @ApiResponse(responseCode = "400", description = "Sin archivo (ARCHIVO_REQUERIDO) o no cumple los criterios (FORMATO_INVALIDO)",
                    content = @Content),
            @ApiResponse(responseCode = "403", description = "Solo el operativo dueño", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content),
            @ApiResponse(responseCode = "413", description = "El archivo pasa del tamaño máximo", content = @Content)})
    @PreAuthorize(CodigoRol.ESCRITURA)
    @PostMapping(value = "/excel", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResponseServiceDto> cargarFormato(@PathVariable("idProyecto") Long idProyecto,
                                                            @RequestPart(value = "archivo", required = false) MultipartFile archivo) {
        return responder(avanceService.cargarFormato(idProyecto, archivo));
    }

    private static ResponseEntity<ResponseServiceDto> responder(ResponseServiceDto r) {
        return ResponseEntity.status(r.getCode()).body(r);
    }
}
