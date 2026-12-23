import { HttpClient, HttpContext, HttpParams, HttpResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { MOSTRAR_SPINNER } from '../interceptor/general.interceptor';
import { catchError, map, Observable, shareReplay, tap, throwError } from 'rxjs';
import { ErrorApi, normalizarErrorApi, RespuestaApi, validarRespuestaApi } from './respuesta-api';
export { ErrorApi } from './respuesta-api';
export type { RespuestaApi } from './respuesta-api';

/** Forma de `data` en las listas paginadas. `pagina` es base cero. */
export interface Pagina<T> {
  content: T[];
  pageNumber: number;
  pageSize: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

/** Archivo que manda un micro (p. ej. el .eml de mssice-envios), con el nombre de su Content-Disposition. */
export interface ArchivoDescargado {
  nombre: string;
  datos: Blob;
}

/** Los arreglos se mandan repetidos (`?cveOoad=01&cveOoad=05`); los valores vacíos se omiten. */
export type ParametrosApi = Record<string, string | number | boolean | readonly string[] | null | undefined>;

/** `spinner: false` para consultas lentas que se pintan por partes y no deben bloquear la pantalla. */
export interface OpcionesApi {
  spinner?: boolean;
  /** false para snapshots de escucha activa y otras lecturas que deben ir al servidor. */
  cache?: boolean;
}

/**
 * Tamano maximo de pagina que acepta el back: **si se manda mas, lo recorta en silencio**.
 *
 * Verificado el 2/11/2026 en los 11 micros de PTA: todos declaran `TAMANO_MAXIMO = 200` y lo
 * aplican con `Math.clamp`. No hay error ni aviso: se piden 10000 renglones, llegan 200, y la
 * pantalla se ve incompleta sin que nada falle.
 */
export const TAMANO_MAXIMO = 200;

/** Los datos son un corte, no tiempo real: una misma consulta no se repite durante este tiempo. */
const VIGENCIA_CACHE_MS = 5 * 60 * 1000;

@Injectable({
  providedIn: 'root',
})
export class ApiTableroService {

  private http = inject(HttpClient);
  private cache = new Map<string, { expira: number; consulta: Observable<unknown> }>();

  /** Hace el GET y entrega directamente `data`. Lee `success`, no solo el status. La misma consulta se resuelve de memoria si ya se pidió. */
  public get<T>(url: string, parametros: ParametrosApi = {}, opciones: OpcionesApi = {}): Observable<T> {
    const params = this.armarParametros(parametros);
    const llave = `${url}?${params.toString()}`;
    const guardada = this.cache.get(llave);

    if (opciones.cache !== false && guardada && guardada.expira > Date.now())
      return guardada.consulta as Observable<T>;

    const consulta = this.http.get<RespuestaApi<T>>(url, { params, context: new HttpContext().set(MOSTRAR_SPINNER, opciones.spinner ?? true) }).pipe(
      map(respuesta => validarRespuestaApi<T>(respuesta)),
      map(respuesta => {
        if (respuesta.data === null) throw new ErrorApi('La consulta no devolvió los datos esperados.', 502, 'INVALID_RESPONSE', 'contrato');
        return respuesta.data;
      }),
      // Un error no se guarda: el siguiente intento vuelve a pedir.
      catchError(error => {
        if (this.cache.get(llave)?.consulta === consulta) this.cache.delete(llave);
        return throwError(() => normalizarErrorApi(error));
      }),
      shareReplay({ bufferSize: 1, refCount: false })
    );

    if (opciones.cache !== false) this.cache.set(llave, { expira: Date.now() + VIGENCIA_CACHE_MS, consulta });
    return consulta;
  }

  /** Descarta lo guardado: la siguiente consulta va al servidor. Se usa cuando el usuario cambia un filtro a propósito. */
  public invalidarCache(): void {
    this.cache.clear();
  }

  /** Escrituras sin caché: conserva mensaje y data nulo de éxito; invalida solo al confirmar éxito. */
  public mutar<T>(metodo: 'POST' | 'PUT' | 'PATCH' | 'DELETE', url: string, cuerpo?: unknown,
                   opciones: Pick<OpcionesApi, 'spinner'> = {}): Observable<RespuestaApi<T>> {
    return this.http.request<RespuestaApi<T>>(metodo, url, {
      body: cuerpo, context: new HttpContext().set(MOSTRAR_SPINNER, opciones.spinner ?? true),
    }).pipe(
      map(respuesta => validarRespuestaApi<T>(respuesta)),
      tap(() => this.invalidarCache()),
      catchError(error => throwError(() => normalizarErrorApi(error))),
    );
  }

  /**
   * POST (o GET) que responde un archivo en vez del sobre. Si el micro responde error, manda el sobre JSON: el interceptor lo
   * lee del Blob, así que el `ErrorApi` trae el `businessMessage` igual que en `mutar`.
   */
  public descargar(url: string, cuerpo?: unknown, nombrePorOmision = 'archivo', metodo: 'GET' | 'POST' = 'POST'): Observable<ArchivoDescargado> {
    return this.http.request(metodo, url, {
      body: metodo === 'GET' ? undefined : cuerpo ?? null,
      observe: 'response', responseType: 'blob', context: new HttpContext().set(MOSTRAR_SPINNER, true),
    }).pipe(
      map((respuesta: HttpResponse<Blob>) => {
        if (!respuesta.body) throw new ErrorApi('El servidor no devolvió el archivo.', 502, 'INVALID_RESPONSE', 'contrato');
        return { nombre: nombreDeArchivo(respuesta.headers.get('Content-Disposition'), nombrePorOmision), datos: respuesta.body };
      }),
      catchError(error => throwError(() => normalizarErrorApi(error))),
    );
  }

  public getPagina<T>(url: string, parametros: ParametrosApi = {}): Observable<Pagina<T>> {
    return this.get<Pagina<T>>(url, parametros);
  }

  private armarParametros(parametros: ParametrosApi): HttpParams {
    let params = new HttpParams();

    for (const [clave, valor] of Object.entries(parametros)) {
      if (valor === null || valor === undefined || valor === '')
        continue;

      if (Array.isArray(valor)) {
        for (const elemento of valor)
          params = params.append(clave, elemento);
      } else {
        params = params.set(clave, String(valor));
      }
    }

    return params;
  }

}

/** `filename*=UTF-8''...` (RFC 6266) gana sobre `filename="..."`: es el que conserva acentos. */
export function nombreDeArchivo(disposicion: string | null, porOmision: string): string {
  if (!disposicion) return porOmision;
  const extendido = /filename\*\s*=\s*UTF-8''([^;]+)/i.exec(disposicion);
  if (extendido) {
    try { return decodeURIComponent(extendido[1].trim()); } catch { /* cae al nombre simple */ }
  }
  const simple = /filename\s*=\s*"([^"]*)"/i.exec(disposicion) ?? /filename\s*=\s*([^;]+)/i.exec(disposicion);
  return simple?.[1].trim() || porOmision;
}
