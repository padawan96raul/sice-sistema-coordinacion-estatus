import { HttpClient, HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { API } from '../../shared/constants/api';
import { MOSTRAR_SPINNER } from '../interceptor/general.interceptor';
import type { PerfilApi } from './perfil.service';

/** Envoltura que regresa el back en todas sus respuestas. */
export type RespuestaServicio<T> = {
  mensaje: string;
  respuesta: T;
  estatus: boolean;
  code: number;
}

export type TokenResponse = {
  accessToken: string;
  /** El back puede regresarlo en null; en ese caso la sesión no se puede renovar. */
  refreshToken: string | null;
  tokenType: string;
  /** Vigencia del accessToken en segundos. */
  expiresIn: number;
  primerAcceso: boolean;
}

/** directorio: usuario de red (OpenShift). local: cuenta de SICE (servidor del equipo en la PC del jefe). */
export type ModoAutenticacion = { modo: 'directorio' | 'local'; registroAbierto: boolean };

export type SolicitudRegistro = { usuario: string; nombreCompleto: string; correo: string | null; password: string };

@Injectable({
  providedIn: 'root',
})
export class AutenticacionService {

  private http = inject(HttpClient);

  /** Usuario de red sin dominio y su contraseña de red. */
  public autenticar(usuario: string, password: string): Observable<RespuestaServicio<TokenResponse>> {
    return this.http.post<RespuestaServicio<TokenResponse>>(API.AUTENTICACION.LOGIN, { usuario, password });
  }

  public renovarToken(refreshToken: string): Observable<RespuestaServicio<TokenResponse>> {
    return this.http.post<RespuestaServicio<TokenResponse>>(API.AUTENTICACION.REFRESH, { refreshToken });
  }

  /** El token viaja en el header Authorization que agrega el interceptor. */
  public cerrarSesion(): Observable<RespuestaServicio<null>> {
    return this.http.post<RespuestaServicio<null>>(API.AUTENTICACION.LOGOUT, {});
  }

  /** Nombre, perfil y adscripción del usuario del token. Responde 403 si la cuenta ya no está vigente. */
  /** Público: la pantalla de inicio lo pide antes de que haya sesión. */
  public obtenerModo(): Observable<RespuestaServicio<ModoAutenticacion>> {
    return this.http.get<RespuestaServicio<ModoAutenticacion>>(API.AUTENTICACION.MODO, { context: new HttpContext().set(MOSTRAR_SPINNER, false) });
  }

  public registrar(solicitud: SolicitudRegistro): Observable<RespuestaServicio<null>> {
    return this.http.post<RespuestaServicio<null>>(API.AUTENTICACION.REGISTRO, solicitud);
  }

  /** Regresa un par de tokens nuevo: el anterior queda revocado. */
  public cambiarContrasena(passwordActual: string, passwordNueva: string): Observable<RespuestaServicio<TokenResponse>> {
    return this.http.post<RespuestaServicio<TokenResponse>>(API.AUTENTICACION.CONTRASENA, { passwordActual, passwordNueva });
  }

  public obtenerPerfil(): Observable<RespuestaServicio<PerfilApi | null>> {
    return this.http.get<RespuestaServicio<PerfilApi | null>>(API.AUTENTICACION.PERFIL, { context: new HttpContext().set(MOSTRAR_SPINNER, false) });
  }


}
