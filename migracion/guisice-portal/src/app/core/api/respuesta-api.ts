import { HttpErrorResponse } from '@angular/common/http';

/** code es HTTP; errorCode identifica una causa estable sin interpretar businessMessage. */
export interface RespuestaApi<T> {
  businessMessage: string;
  data: T | null;
  success: boolean;
  code: number;
  errorCode?: string;
}

export type OrigenErrorApi = 'negocio' | 'http' | 'red' | 'contrato';

export class ErrorApi extends Error {
  constructor(mensaje: string, public readonly code: number, public readonly errorCode?: string,
              public readonly origen: OrigenErrorApi = 'negocio', public readonly httpStatus?: number) {
    super(mensaje);
    this.name = 'ErrorApi';
  }
}

export function esRespuestaApi(valor: unknown): valor is RespuestaApi<unknown> {
  if (!valor || typeof valor !== 'object') return false;
  const r = valor as Partial<RespuestaApi<unknown>>;
  return typeof r.businessMessage === 'string' && typeof r.success === 'boolean' &&
    typeof r.code === 'number' && Number.isInteger(r.code) && r.code >= 100 && r.code <= 599 &&
    Object.prototype.hasOwnProperty.call(r, 'data') &&
    (r.errorCode === undefined || r.errorCode === null || typeof r.errorCode === 'string');
}

export function validarRespuestaApi<T>(valor: unknown): RespuestaApi<T> {
  if (!esRespuestaApi(valor)) throw new ErrorApi('El servidor devolvió una respuesta con formato inesperado.', 502, 'INVALID_RESPONSE', 'contrato');
  if (!valor.success) throw new ErrorApi(valor.businessMessage || 'No fue posible completar la operación.', valor.code, valor.errorCode ?? undefined);
  if (valor.code < 200 || valor.code >= 300) throw new ErrorApi('El servidor devolvió una respuesta inconsistente.', 502, 'INVALID_RESPONSE', 'contrato');
  return valor as RespuestaApi<T>;
}

export function normalizarErrorApi(error: unknown): ErrorApi {
  if (error instanceof ErrorApi) return error;
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) return new ErrorApi('No fue posible conectar con el servidor. Revisa la conexión e intenta nuevamente.', 0, 'NETWORK_ERROR', 'red', 0);
    if (error.status >= 200 && error.status < 300) return new ErrorApi('El servidor devolvió una respuesta con formato inesperado.', 502, 'INVALID_RESPONSE', 'contrato', error.status);
    if (esRespuestaApi(error.error) && !error.error.success)
      return new ErrorApi(error.error.businessMessage || 'No fue posible completar la operación.', error.error.code,
        error.error.errorCode ?? undefined, 'http', error.status);
    return new ErrorApi('El servidor no pudo completar la solicitud.', error.status, 'HTTP_ERROR', 'http', error.status);
  }
  return new ErrorApi('No fue posible procesar la respuesta del servidor.', 502, 'INVALID_RESPONSE', 'contrato');
}
