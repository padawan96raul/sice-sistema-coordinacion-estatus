import { inject, Injectable, signal } from '@angular/core';
import { catchError, map, Observable, of, shareReplay } from 'rxjs';
import { AutenticacionService, ModoAutenticacion } from './autenticacion.service';

/**
 * Cómo se entra a SICE. Se pide una vez: no cambia mientras el portal está abierto.
 * Si no responde se asume el Directorio Activo, que es lo que no ofrece crear cuenta ni cambiar contraseña.
 */
@Injectable({
  providedIn: 'root',
})
export class ModoAutenticacionService {

  private readonly autenticacion = inject(AutenticacionService);
  private carga$?: Observable<ModoAutenticacion>;

  public readonly modo = signal<ModoAutenticacion | null>(null);
  public readonly isLocal = () => this.modo()?.modo === 'local';

  public cargar(): Observable<ModoAutenticacion> {
    this.carga$ ??= this.autenticacion.obtenerModo().pipe(
      map(r => r.respuesta),
      catchError(() => of<ModoAutenticacion>({ modo: 'directorio', registroAbierto: false })),
      map(m => { this.modo.set(m); return m; }),
      shareReplay({ bufferSize: 1, refCount: false }),
    );
    return this.carga$;
  }
}
