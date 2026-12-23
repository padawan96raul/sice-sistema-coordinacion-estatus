import { HttpStatusCode } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { catchError, defer, finalize, map, Observable, of, shareReplay, timeout } from 'rxjs';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { AutenticacionService, RespuestaServicio, TokenResponse } from '../../../core/auth/autenticacion.service';
import { ADAPTADOR_SESION } from '../../../core/auth/adaptador-sesion';
import { POLITICA_SESION } from '../../../core/auth/politica-sesion';

/** Si falló, `mensaje` trae el texto del back; `mostrado` indica que el interceptor ya lo avisó (500 y 503). */
export type ResultadoLogin = { exitoso: boolean; mensaje?: string; mostrado?: boolean; primerAcceso?: boolean };

@Injectable({
  providedIn: 'root',
})
export class LoginService {

  private sesionService = inject(SesionService);
  private autenticacionService = inject(AutenticacionService);
  private readonly adaptarSesion = inject(ADAPTADOR_SESION);
  private readonly politica = inject(POLITICA_SESION);
  private renovacion?: { revision: number; resultado$: Observable<boolean> };

  public limpiarSesion(): void {
    this.sesionService.limpiarSesion();
  }

  /** Usuario y contraseña: mssice-cuentas los valida contra el Directorio Activo (o contra su hash BCrypt en el modo local). */
  public iniciarSesion(usuario: string, password: string): Observable<ResultadoLogin> {
    const revision = this.sesionService.obtenerRevision();

    return this.autenticacionService.autenticar(usuario, password).pipe(
      map((response): ResultadoLogin => {
        if (this.sesionService.obtenerRevision() !== revision) return { exitoso: false };
        this.guardarTokens(response);
        return { exitoso: true, primerAcceso: !!response.respuesta?.primerAcceso };
      }),
      catchError(error => of<ResultadoLogin>({
        exitoso: false,
        mensaje: error?.error?.mensaje,
        mostrado: error?.status === HttpStatusCode.InternalServerError || error?.status === HttpStatusCode.ServiceUnavailable,
      }))
    );
  }

  /** Modo local: cambia la contraseña propia y guarda el par nuevo (ya con roles). */
  public cambiarContrasena(actual: string, nueva: string): Observable<ResultadoLogin> {
    const revision = this.sesionService.obtenerRevision();
    return this.autenticacionService.cambiarContrasena(actual, nueva).pipe(
      map((response): ResultadoLogin => {
        if (this.sesionService.obtenerRevision() !== revision) return { exitoso: false };
        this.guardarTokens(response, false);
        return { exitoso: true, mensaje: response.mensaje };
      }),
      catchError(error => of<ResultadoLogin>({
        exitoso: false,
        mensaje: error?.error?.mensaje,
        mostrado: error?.status === HttpStatusCode.InternalServerError || error?.status === HttpStatusCode.ServiceUnavailable,
      }))
    );
  }

  /** Pide un accessToken nuevo con el refreshToken guardado. Regresa false si no se pudo renovar. */
  public renovarToken(): Observable<boolean> {
    const revision = this.sesionService.obtenerRevision();
    if (this.renovacion?.revision === revision) return this.renovacion.resultado$;
    const refreshToken = this.sesionService.obtenerRefreshToken();

    if (!refreshToken)
      return of(false);

    const resultado$ = defer(() => this.autenticacionService.renovarToken(refreshToken)).pipe(
      timeout(this.politica.renovacionTimeoutMs),
      map(response => {
        if (this.sesionService.obtenerRevision() !== revision) return false;
        this.guardarTokens(response, false);
        return true;
      }),
      catchError(() => of(false)),
      finalize(() => { if (this.renovacion?.resultado$ === resultado$) this.renovacion = undefined; }),
      shareReplay({ bufferSize: 1, refCount: false }),
    );
    this.renovacion = { revision, resultado$ };
    return resultado$;
  }

  /** Avisa al back y limpia la sesión local aunque la llamada falle (token vencido, sin red, etc.). */
  public cerrarSesion(): Observable<void> {
    const revision = this.sesionService.obtenerRevision();
    return this.autenticacionService.cerrarSesion().pipe(
      timeout(this.politica.renovacionTimeoutMs),
      catchError(() => of(null)),
      map(() => { if (this.sesionService.obtenerRevision() === revision) this.sesionService.limpiarSesion(); })
    );
  }

  private guardarTokens(response: RespuestaServicio<TokenResponse>, nuevaSesion = true): void {
    if (!response.estatus || !response.respuesta?.accessToken) throw new Error('No se recibió una sesión válida.');
    const sesion = this.adaptarSesion(response.respuesta);
    if (!sesion.access_token || !Number.isFinite(sesion.exp)) throw new Error('El adaptador no devolvió una sesión válida.');
    this.sesionService.guardarSesionProps(sesion, nuevaSesion);
  }

}
