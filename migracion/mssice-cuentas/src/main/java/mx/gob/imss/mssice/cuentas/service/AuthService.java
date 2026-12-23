package mx.gob.imss.mssice.cuentas.service;

import mx.gob.imss.mssice.cuentas.dto.CambioContrasenaDto;
import mx.gob.imss.mssice.cuentas.dto.LoginSolicitudDto;
import mx.gob.imss.mssice.cuentas.dto.ModoDto;
import mx.gob.imss.mssice.cuentas.dto.RegistroSolicitudDto;
import mx.gob.imss.mssice.cuentas.dto.PerfilDto;
import mx.gob.imss.mssice.cuentas.dto.RespuestaLoginDto;
import mx.gob.imss.mssice.cuentas.dto.TokenDto;

public interface AuthService {
    RespuestaLoginDto<TokenDto> iniciarSesion(LoginSolicitudDto solicitud);
    RespuestaLoginDto<TokenDto> renovar(String refreshToken);
    RespuestaLoginDto<Void> cerrarSesion();
    RespuestaLoginDto<PerfilDto> consultarPerfil();
    RespuestaLoginDto<ModoDto> consultarModo();
    /** Solo modo local: la persona solicita su cuenta; queda pendiente de aprobar. */
    RespuestaLoginDto<Void> registrar(RegistroSolicitudDto solicitud);
    /** Solo modo local: cambia la contrasena propia y regresa un par de tokens ya con roles. */
    RespuestaLoginDto<TokenDto> cambiarContrasena(CambioContrasenaDto solicitud);
}
