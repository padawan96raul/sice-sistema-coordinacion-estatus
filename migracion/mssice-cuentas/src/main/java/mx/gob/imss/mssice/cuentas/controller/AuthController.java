package mx.gob.imss.mssice.cuentas.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.cuentas.dto.CambioContrasenaDto;
import mx.gob.imss.mssice.cuentas.dto.LoginSolicitudDto;
import mx.gob.imss.mssice.cuentas.dto.ModoDto;
import mx.gob.imss.mssice.cuentas.dto.RegistroSolicitudDto;
import mx.gob.imss.mssice.cuentas.dto.PerfilDto;
import mx.gob.imss.mssice.cuentas.dto.RefreshSolicitudDto;
import mx.gob.imss.mssice.cuentas.dto.RespuestaLoginDto;
import mx.gob.imss.mssice.cuentas.dto.TokenDto;
import mx.gob.imss.mssice.cuentas.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Login institucional de SICE. Sin logica: delega y propaga el code del sobre. */
@RestController
@CrossOrigin(origins = "*", allowedHeaders = "*")
@RequestMapping("/v1/auth")
@RequiredArgsConstructor
@Tag(name = "1 - Autenticación", description = "Login con Directorio Activo y token de SICE. Sobre mensaje/respuesta/estatus/code.")
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "Entra con usuario y contraseña de red; regresa el par de tokens de SICE.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Sesión iniciada"),
            @ApiResponse(responseCode = "400", description = "Falta el usuario o la contraseña, o el usuario trae dominio", content = @Content),
            @ApiResponse(responseCode = "401", description = "Credenciales incorrectas, usuario bloqueado o contraseña vencida", content = @Content),
            @ApiResponse(responseCode = "403", description = "Sin cuenta en SICE o cuenta pendiente de aprobar", content = @Content),
            @ApiResponse(responseCode = "503", description = "El Directorio Activo no responde", content = @Content)})
    @PostMapping("/login")
    public ResponseEntity<RespuestaLoginDto<TokenDto>> iniciarSesion(@RequestBody LoginSolicitudDto solicitud) {
        return responder(authService.iniciarSesion(solicitud));
    }

    @Operation(summary = "Renueva el par con un refresh token, que queda revocado (rotación).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Sesión renovada"),
            @ApiResponse(responseCode = "401", description = "Refresh vencido, revocado o inválido", content = @Content)})
    @PostMapping("/refresh")
    public ResponseEntity<RespuestaLoginDto<TokenDto>> renovar(@RequestBody RefreshSolicitudDto solicitud) {
        return responder(authService.renovar(solicitud == null ? null : solicitud.getRefreshToken()));
    }

    @Operation(summary = "Revoca el access token de la petición.")
    @PostMapping("/logout")
    public ResponseEntity<RespuestaLoginDto<Void>> cerrarSesion() {
        return responder(authService.cerrarSesion());
    }

    @Operation(summary = "Nombre, correo y rol de quien llama, para el encabezado del portal.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta exitosa"),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content),
            @ApiResponse(responseCode = "403", description = "La cuenta ya no está vigente", content = @Content)})
    @GetMapping("/perfil")
    public ResponseEntity<RespuestaLoginDto<PerfilDto>> consultarPerfil() {
        return responder(authService.consultarPerfil());
    }

    @Operation(summary = "Cómo se entra: directorio (usuario de red) o local (cuenta de SICE, servidor del equipo).")
    @GetMapping("/modo")
    public ResponseEntity<RespuestaLoginDto<ModoDto>> consultarModo() {
        return responder(authService.consultarModo());
    }

    @Operation(summary = "Solo modo local: la persona solicita su cuenta con su contraseña; queda pendiente de que el jefe la apruebe.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Solicitud registrada"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos o contraseña débil", content = @Content),
            @ApiResponse(responseCode = "404", description = "SICE usa el Directorio Activo", content = @Content),
            @ApiResponse(responseCode = "409", description = "Ya existe una cuenta con ese usuario", content = @Content)})
    @PostMapping("/registro")
    public ResponseEntity<RespuestaLoginDto<Void>> registrar(@RequestBody RegistroSolicitudDto solicitud) {
        return responder(authService.registrar(solicitud));
    }

    @Operation(summary = "Solo modo local: cambia la contraseña propia con la actual; regresa un par de tokens nuevo.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Contraseña cambiada"),
            @ApiResponse(responseCode = "400", description = "Contraseña actual incorrecta o nueva débil", content = @Content),
            @ApiResponse(responseCode = "401", description = "Sin token o cuenta bloqueada", content = @Content)})
    @PostMapping("/contrasena")
    public ResponseEntity<RespuestaLoginDto<TokenDto>> cambiarContrasena(@RequestBody CambioContrasenaDto solicitud) {
        return responder(authService.cambiarContrasena(solicitud));
    }

    private static <T> ResponseEntity<RespuestaLoginDto<T>> responder(RespuestaLoginDto<T> respuesta) {
        return ResponseEntity.status(respuesta.getCode()).body(respuesta);
    }
}
