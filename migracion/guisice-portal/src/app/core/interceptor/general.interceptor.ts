import { DOCUMENT } from '@angular/common';
import { HttpContextToken, HttpErrorResponse, HttpEvent, HttpHandlerFn, HttpInterceptorFn, HttpRequest, HttpStatusCode } from '@angular/common/http';
import { inject, Injector } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, finalize, from, Observable, switchMap, throwError } from 'rxjs';
import { API, PREFIJOS_API } from '../../shared/constants/api';
import { RUTA } from '../../shared/constants/rutas';
import { MODAL_DIALOG_SESION_EXPIRADA } from '../../shared/constants/mensajes-dialog';
import { SesionService } from '../state-manager/elf/sesion/sesion.service';
import { LoginService } from '../../features/public/login/login.service';
import { SpinnerService } from '../../shared/components/spinner/spinner.service';
import { MENSAJES_ERROR } from '../../shared/constants/mensajes';
import { ModalDialogService } from '../../shared/components/modal-dialog/modal-dialog.service';
import { ModalDialogModel, TIPO_MODAL } from '../../shared/components/modal-dialog/modal-dialog.model';

export const ADD_JSON_HEADER = new HttpContextToken<boolean>(() => true);
export const MOSTRAR_SPINNER = new HttpContextToken<boolean>(() => true);
const SIN_TOKEN: readonly string[] = [API.AUTENTICACION.LOGIN, API.AUTENTICACION.REFRESH];
const SIN_RENOVACION: readonly string[] = [API.AUTENTICACION.LOGOUT];

export function esApiPropia(url: string, base: string): boolean {
  try {
    const destino = new URL(url, base);
    return destino.origin === new URL(base).origin && PREFIJOS_API.some(prefijo => destino.pathname.startsWith(prefijo));
  } catch { return false; }
}

/**
 * Una descarga (responseType blob) recibe el error también como Blob. Si es el sobre JSON del micro, se convierte en
 * objeto: así el modal y `normalizarErrorApi` leen su `businessMessage` como en cualquier otra llamada.
 */
export function leerErrorBlob(error: unknown): Observable<never> {
  if (!(error instanceof HttpErrorResponse) || !(error.error instanceof Blob) || !/json/i.test(error.error.type))
    return throwError(() => error);
  return from(error.error.text()).pipe(switchMap(texto => {
    let cuerpo: unknown = null;
    try { cuerpo = JSON.parse(texto); } catch { /* se queda sin cuerpo: sale como error HTTP genérico */ }
    return throwError(() => new HttpErrorResponse({ error: cuerpo, headers: error.headers, status: error.status,
      statusText: error.statusText, url: error.url ?? undefined }));
  }));
}

export const generalInterceptor: HttpInterceptorFn = (req, next): Observable<HttpEvent<unknown>> => {
  const base = inject(DOCUMENT).baseURI;
  if (!esApiPropia(req.url, base)) return next(req);
  const spinner = inject(SpinnerService);
  const modal = inject(ModalDialogService);
  const sesion = inject(SesionService);
  const router = inject(Router);
  // Resolución tardía: LoginService usa HttpClient y no debe crear un ciclo al construirlo.
  const injector = inject(Injector);
  const ruta = new URL(req.url, base).pathname;
  const sinToken = SIN_TOKEN.includes(ruta);
  const revision = sesion.obtenerRevision();
  const tokenEnviado = sesion.obtenerTokenSesion();
  if (req.context.get(MOSTRAR_SPINNER)) spinner.show();
  if (req.context.get(ADD_JSON_HEADER) && req.body != null && !(req.body instanceof FormData) && !req.headers.has('Content-Type'))
    req = req.clone({ headers: req.headers.set('Content-Type', 'application/json;charset=utf-8') });

  const conToken = (peticion: HttpRequest<unknown>): HttpRequest<unknown> => {
    const token = sesion.obtenerTokenSesion();
    return token && !sinToken ? peticion.clone({ setHeaders: { Authorization: `${sesion.obtenerTipoToken()} ${token}` } }) : peticion;
  };
  const cerrarPorExpiracion = (): void => {
    if (sesion.obtenerRevision() !== revision || !sesion.obtenerTokenSesion()) return;
    sesion.limpiarSesion();
    modal.showDialog(new ModalDialogModel({ ...MODAL_DIALOG_SESION_EXPIRADA }));
    void router.navigate([RUTA.LOGIN]);
  };
  const reintentar = (): Observable<HttpEvent<unknown>> => next(conToken(req)).pipe(catchError(leerErrorBlob), catchError(error => {
    if (error.status === HttpStatusCode.Unauthorized) cerrarPorExpiracion();
    return throwError(() => error);
  }));

  return next(conToken(req)).pipe(
    catchError(leerErrorBlob),
    catchError(error => {
      if (error.status === HttpStatusCode.Unauthorized && !sinToken && !SIN_RENOVACION.includes(ruta) && tokenEnviado) {
        if (sesion.obtenerRevision() !== revision) return throwError(() => error);
        // Otro 401 ya renovó esta misma sesión: reutilizar el token, sin otra renovación.
        if (sesion.obtenerTokenSesion() && sesion.obtenerTokenSesion() !== tokenEnviado) return reintentar();
        return injector.get(LoginService).renovarToken().pipe(switchMap(renovada => {
          if (renovada && sesion.obtenerRevision() === revision) return reintentar();
          cerrarPorExpiracion();
          return throwError(() => error);
        }));
      }
      if (ruta !== API.AUTENTICACION.REFRESH && [HttpStatusCode.InternalServerError, HttpStatusCode.ServiceUnavailable, HttpStatusCode.BadRequest, HttpStatusCode.Forbidden].includes(error.status)) {
        // /v1/auth usa el sobre del login (mensaje); los demás micros, ResponseServiceDto (businessMessage).
        const mensaje = error.error?.businessMessage ?? error.error?.mensaje;
        if (error.status === HttpStatusCode.InternalServerError || error.status === HttpStatusCode.ServiceUnavailable || (!sinToken && mensaje))
          modal.showDialog(new ModalDialogModel({ tipoModal: TIPO_MODAL.INFORMATIVO, titulo: 'Error', mensajeModel: { mensaje: mensaje ?? MENSAJES_ERROR.http500 } }));
      }
      return throwError(() => error);
    }),
    finalize(() => { if (req.context.get(MOSTRAR_SPINNER)) spinner.hide(); }),
  );
};
