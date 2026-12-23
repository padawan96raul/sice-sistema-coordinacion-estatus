package mx.gob.imss.mssice.envios.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.envios.dto.ArchivoDescarga;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;
import mx.gob.imss.mssice.envios.dto.SolicitudEnvioDto;
import mx.gob.imss.mssice.envios.security.CodigoRol;
import mx.gob.imss.mssice.envios.service.EnvioService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Correo de estatus de un proyecto. Sin lógica: delega y propaga el status del sobre. */
@RestController
@CrossOrigin(origins = "*", allowedHeaders = "*")
@RequestMapping("/v1/proyectos/{idProyecto}/correo")
@RequiredArgsConstructor
@PreAuthorize(CodigoRol.LECTURA)
@Tag(name = "1 - Correo de estatus", description = "Vista previa, archivo .eml para Outlook y envío por el relay institucional.")
public class CorreoController {

    static final MediaType EML = MediaType.parseMediaType("message/rfc822");

    private final EnvioService envioService;

    @Operation(summary = "El correo como saldría ahora: asunto, destinatarios, HTML, texto y avisos.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content)})
    @GetMapping("/vista-previa")
    public ResponseEntity<ResponseServiceDto> vistaPrevia(@PathVariable("idProyecto") Long idProyecto) {
        return responder(envioService.vistaPrevia(idProyecto));
    }

    @Operation(summary = "Archivo .eml para abrir en Outlook y enviar desde tu buzón. Queda en el historial como borrador.",
            description = "Responde el archivo (message/rfc822). Los errores llegan en el sobre de respuesta, en JSON.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "El archivo .eml", content = @Content(mediaType = "message/rfc822")),
            @ApiResponse(responseCode = "403", description = "Solo el operativo dueño", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content),
            @ApiResponse(responseCode = "409", description = "Sin destinatarios o tu cuenta sin correo", content = @Content)})
    @PreAuthorize(CodigoRol.ESCRITURA)
    @PostMapping(value = "/eml", produces = {"message/rfc822", MediaType.APPLICATION_JSON_VALUE})
    public ResponseEntity<?> generarEml(@PathVariable("idProyecto") Long idProyecto) {
        ArchivoDescarga archivo = envioService.generarEml(idProyecto);
        if (archivo.error() != null)
            return ResponseEntity.status(archivo.error().getCode()).contentType(MediaType.APPLICATION_JSON).body(archivo.error());
        return ResponseEntity.ok()
                .contentType(EML)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(archivo.nombre(), StandardCharsets.UTF_8).build().toString())
                .body(archivo.datos());
    }

    @Operation(summary = "Envía el correo por el relay SMTP institucional. Con ind_solo_a_mi va solo a tu cuenta.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Enviado"),
            @ApiResponse(responseCode = "400", description = "Un destinatario está fuera de los dominios permitidos", content = @Content),
            @ApiResponse(responseCode = "403", description = "Solo el operativo dueño", content = @Content),
            @ApiResponse(responseCode = "404", description = "No existe o no es tuyo", content = @Content),
            @ApiResponse(responseCode = "409", description = "Sin destinatarios o tu cuenta sin correo", content = @Content),
            @ApiResponse(responseCode = "502", description = "El relay rechazó el correo", content = @Content),
            @ApiResponse(responseCode = "503", description = "El envío está apagado en este ambiente", content = @Content),
            @ApiResponse(responseCode = "504", description = "El relay no respondió a tiempo", content = @Content)})
    @PreAuthorize(CodigoRol.ESCRITURA)
    @PostMapping(value = "/enviar", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ResponseServiceDto> enviar(@PathVariable("idProyecto") Long idProyecto,
                                                     @RequestBody(required = false) SolicitudEnvioDto solicitud) {
        return responder(envioService.enviar(idProyecto, solicitud));
    }

    private static ResponseEntity<ResponseServiceDto> responder(ResponseServiceDto r) {
        return ResponseEntity.status(r.getCode()).body(r);
    }
}
