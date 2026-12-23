package mx.gob.imss.mssice.tfs.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.tfs.dto.ResponseServiceDto;
import mx.gob.imss.mssice.tfs.exception.IntentionalException;
import mx.gob.imss.mssice.tfs.helpers.HelpersResponseService;
import mx.gob.imss.mssice.tfs.security.CodigoRol;
import mx.gob.imss.mssice.tfs.service.CapturaService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Capturas de TFS del anexo del correo. Sin lógica. */
@RestController
@CrossOrigin(origins = "*", allowedHeaders = "*")
@RequestMapping("/v1/proyectos/{idProyecto}/tfs/capturas")
@RequiredArgsConstructor
@PreAuthorize(CodigoRol.LECTURA)
@Tag(name = "3 - Capturas de TFS", description = "Imagen de la consulta y dashboards que van en el anexo del correo (PNG o JPEG, en el NFS).")
public class CapturaController {

    private final CapturaService capturaService;
    private final HelpersResponseService helpers;

    @Operation(summary = "La imagen de la consulta y los dashboards del proyecto.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content)})
    @GetMapping
    public ResponseEntity<ResponseServiceDto> consultar(@PathVariable("idProyecto") Long idProyecto) {
        return responder(capturaService.consultar(idProyecto));
    }

    @Operation(summary = "Sube o reemplaza la imagen de la consulta de TFS.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Guardada"),
            @ApiResponse(responseCode = "400", description = "Sin archivo (ARCHIVO_REQUERIDO), no es PNG/JPEG o pasa de 5 MB (CAPTURA_INVALIDA)", content = @Content),
            @ApiResponse(responseCode = "403", description = "Solo el operativo escribe", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content)})
    @PreAuthorize(CodigoRol.ESCRITURA)
    @PutMapping(value = "/imagen", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResponseServiceDto> subirImagen(@PathVariable("idProyecto") Long idProyecto,
                                                          @RequestPart(value = "archivo", required = false) MultipartFile archivo) {
        return responder(capturaService.subirImagen(idProyecto, archivo));
    }

    @Operation(summary = "Quita la imagen de la consulta (baja lógica; el archivo se queda en el NFS).")
    @PreAuthorize(CodigoRol.ESCRITURA)
    @DeleteMapping("/imagen")
    public ResponseEntity<ResponseServiceDto> quitarImagen(@PathVariable("idProyecto") Long idProyecto) {
        return responder(capturaService.quitarImagen(idProyecto));
    }

    @Operation(summary = "Agrega un dashboard con su título, su liga y su captura (hasta 5).")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Agregado"),
            @ApiResponse(responseCode = "400", description = "Falta el título, liga no http(s), imagen inválida o ya hay 5", content = @Content),
            @ApiResponse(responseCode = "403", description = "Solo el operativo escribe", content = @Content)})
    @PreAuthorize(CodigoRol.ESCRITURA)
    @PostMapping(value = "/dashboards", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResponseServiceDto> agregarDashboard(@PathVariable("idProyecto") Long idProyecto,
                                                               @RequestParam(value = "titulo", required = false) String titulo,
                                                               @RequestParam(value = "url", required = false) String url,
                                                               @RequestPart(value = "archivo", required = false) MultipartFile archivo) {
        return responder(capturaService.agregarDashboard(idProyecto, titulo, url, archivo));
    }

    @Operation(summary = "Quita un dashboard.")
    @PreAuthorize(CodigoRol.ESCRITURA)
    @DeleteMapping("/dashboards/{idArchivo}")
    public ResponseEntity<ResponseServiceDto> quitarDashboard(@PathVariable("idProyecto") Long idProyecto,
                                                              @PathVariable("idArchivo") Long idArchivo) {
        return responder(capturaService.quitarDashboard(idProyecto, idArchivo));
    }

    @Operation(summary = "La imagen tal cual (PNG o JPEG); en error, el sobre JSON.")
    @GetMapping("/{idArchivo}/contenido")
    public ResponseEntity<?> contenido(@PathVariable("idProyecto") Long idProyecto, @PathVariable("idArchivo") Long idArchivo) {
        try {
            CapturaService.Contenido c = capturaService.contenido(idProyecto, idArchivo);
            return ResponseEntity.ok().contentType(MediaType.parseMediaType(c.mime())).cacheControl(CacheControl.noStore())
                    .header("X-Content-Type-Options", "nosniff").body(c.bytes());
        } catch (IntentionalException ie) {
            return responder(helpers.buildIntentionalException(ie));
        }
    }

    private static ResponseEntity<ResponseServiceDto> responder(ResponseServiceDto r) {
        return ResponseEntity.status(r.getCode()).body(r);
    }
}
