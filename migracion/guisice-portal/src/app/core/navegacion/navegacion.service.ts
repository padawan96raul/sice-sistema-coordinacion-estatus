import { inject, Injectable, signal } from '@angular/core';
import { NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs';
import { RUTA } from '../../shared/constants/rutas';

/**
 * Seccion de lo privado que se esta viendo.
 *
 * La URL es la unica fuente: el menu lateral y cualquier pestana leen esta senal, asi que
 * cambian juntos sin importar desde donde se navegue. Si en vez de esto cada componente
 * guardara su propio estado, el menu y el contenido se desincronizan al usar el boton de
 * atras del navegador.
 */
@Injectable({
  providedIn: 'root',
})
export class NavegacionService {

  private router = inject(Router);

  private readonly _seccionActiva = signal<string>(this.leerSeccion(this.router.url));
  public readonly seccionActiva = this._seccionActiva.asReadonly();

  constructor() {
    this.router.events
      .pipe(filter(evento => evento instanceof NavigationEnd))
      .subscribe(evento => this._seccionActiva.set(this.leerSeccion(evento.urlAfterRedirects)));
  }

  public ir(seccion: string): void {
    this.router.navigate([RUTA.PRIVADO.RAIZ, seccion]);
  }

  /** /privado/ejemplo?x=1 -> ejemplo */
  private leerSeccion(url: string): string {
    const [, raiz, seccion] = url.split('?')[0].split('#')[0].split('/');
    return raiz === RUTA.PRIVADO.RAIZ ? (seccion ?? '') : '';
  }

}
