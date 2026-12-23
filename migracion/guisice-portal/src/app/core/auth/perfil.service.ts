import { inject, Injectable, signal } from '@angular/core';
import { catchError, map, Observable, of, tap } from 'rxjs';
import { AutenticacionService } from './autenticacion.service';
import { SesionService } from '../state-manager/elf/sesion/sesion.service';

/**
 * Respuesta de mssice-cuentas GET /v1/auth/perfil.
 *
 * camelCase, como todo el contrato de /v1/auth (sobre mensaje/respuesta/estatus/code).
 */
export interface PerfilApi {
  /** Usuario de red. */
  usuario: string;
  correo: string | null;
  nombreCompleto: string;
  cveRol: string;
  desRol: string;
}

/** Datos del usuario autenticado que se pintan en el encabezado. */
export interface PerfilUsuario {
  nombre: string;
  rol: string;
}

@Injectable({
  providedIn: 'root',
})
export class PerfilService {

  private autenticacionService = inject(AutenticacionService);
  private readonly sesion = inject(SesionService);

  public readonly perfil = signal<PerfilUsuario | null>(null);

  /** Pide el perfil con el token de la sesion. Si falla regresa null y el encabezado se queda con lo que trae el token. */
  public cargar(): Observable<PerfilUsuario | null> {
    const revision = this.sesion.obtenerRevision();
    this.perfil.set(null);

    return this.autenticacionService.obtenerPerfil().pipe(
      map(response => response.estatus && response.respuesta ? this.aPerfilUsuario(response.respuesta) : null),
      catchError(() => of(null)),
      tap(perfil => { if (this.sesion.obtenerRevision() === revision) this.perfil.set(perfil); })
    );
  }

  private aPerfilUsuario(perfil: PerfilApi): PerfilUsuario {
    return {
      nombre: perfil.nombreCompleto,
      rol: perfil.desRol,
    };
  }

}
