import { InjectionToken } from '@angular/core';
import { jwtDecode } from 'jwt-decode';
import type { TokenResponse } from './autenticacion.service';
import { JwtToken, SesionProps, UsuarioSesion } from '../state-manager/elf/sesion/sesion.repository';

/** Sustituir este proveedor cuando cambie el formato de claims del emisor. */
export type AdaptadorSesion = (respuesta: TokenResponse) => SesionProps;

export const adaptarSesionJwt: AdaptadorSesion = respuesta => {
  const token = jwtDecode<Partial<JwtToken>>(respuesta.accessToken);
  if (typeof token.exp !== 'number' || !Number.isFinite(token.exp) || token.exp <= Date.now() / 1000)
    throw new Error('El token no tiene una vigencia válida.');
  const tipo = respuesta.tokenType || 'Bearer';
  if (!/^[A-Za-z][A-Za-z0-9_-]*$/.test(tipo)) throw new Error('Tipo de token no válido.');
  return new SesionProps({
    access_token: respuesta.accessToken,
    refresh_token: respuesta.refreshToken ?? undefined,
    tokenType: tipo,
    iss: token.iss, jti: token.jti, exp: token.exp, iat: token.iat,
    primerAcceso: respuesta.primerAcceso,
    usuario: new UsuarioSesion({
      matricula: token.datos?.matricula != null ? String(token.datos.matricula) : token.sub,
      nombreCompleto: token.datos?.nombreCompleto,
      cveRol: token.datos?.cveRol, desRol: token.datos?.desRol,
      roles: Array.isArray(token.roles) ? token.roles.filter(rol => typeof rol === 'string') : [],
    }),
  });
};

export const ADAPTADOR_SESION = new InjectionToken<AdaptadorSesion>('ADAPTADOR_SESION', {
  providedIn: 'root', factory: () => adaptarSesionJwt,
});
