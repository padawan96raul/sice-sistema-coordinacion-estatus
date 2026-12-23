import { DOCUMENT } from '@angular/common';
import { DestroyRef, Injectable, inject, signal } from '@angular/core';
import { Subject } from 'rxjs';
import { POLITICA_SESION } from './politica-sesion';

export type EstadoInactividad = 'desactivada' | 'activa' | 'aviso' | 'expirada';

/** Reloj de actividad independiente del token y de los estilos del portal. */
@Injectable({ providedIn: 'root' })
export class InactividadService {
  private readonly documento = inject(DOCUMENT);
  private readonly politica = inject(POLITICA_SESION);
  private readonly vencimiento = new Subject<void>();
  private readonly estadoInterno = signal<EstadoInactividad>('desactivada');
  private readonly restanteInterno = signal(0);
  private ultimaActividad = 0;
  private timer?: ReturnType<typeof setInterval>;
  private escuchando = false;
  private readonly eventos = ['pointerdown', 'pointermove', 'keydown', 'wheel', 'touchstart'];
  readonly estado = this.estadoInterno.asReadonly();
  readonly restanteMs = this.restanteInterno.asReadonly();
  readonly vencida$ = this.vencimiento.asObservable();

  constructor() { inject(DestroyRef).onDestroy(() => this.detener()); }

  iniciar(): void {
    if (this.escuchando || this.politica.inactividadMs === null) return;
    const { inactividadMs, avisoAntesMs, revisionMs } = this.politica;
    if (!Number.isSafeInteger(inactividadMs) || inactividadMs <= 0 || !Number.isSafeInteger(avisoAntesMs) || avisoAntesMs < 0 || avisoAntesMs >= inactividadMs || !Number.isSafeInteger(revisionMs) || revisionMs <= 0 || revisionMs > 2_147_483_647)
      throw new Error('La política de inactividad no es válida.');
    this.ultimaActividad = Date.now();
    this.restanteInterno.set(inactividadMs);
    this.estadoInterno.set('activa');
    for (const evento of this.eventos) this.documento.addEventListener(evento, this.actividad, { passive: true });
    this.documento.addEventListener('visibilitychange', this.visibilidad);
    this.escuchando = true;
    this.timer = setInterval(() => this.verificar(), revisionMs);
  }

  detener(): void {
    this.liberar();
    this.estadoInterno.set('desactivada');
    this.restanteInterno.set(0);
  }

  private readonly actividad = (): void => {
    if (!this.escuchando) return;
    // Una pestaña suspendida no puede prolongar una sesión cuyo plazo ya terminó.
    if (Date.now() - this.ultimaActividad >= this.politica.inactividadMs!) { this.verificar(); return; }
    this.ultimaActividad = Date.now();
    this.estadoInterno.set('activa');
    this.restanteInterno.set(this.politica.inactividadMs!);
  };
  private readonly visibilidad = (): void => { if (!this.documento.hidden) this.verificar(); };

  private verificar(): void {
    if (!this.escuchando) return;
    const restante = Math.max(0, this.politica.inactividadMs! - (Date.now() - this.ultimaActividad));
    this.restanteInterno.set(restante);
    if (restante === 0) {
      this.liberar();
      this.estadoInterno.set('expirada');
      this.vencimiento.next();
    } else this.estadoInterno.set(restante <= this.politica.avisoAntesMs ? 'aviso' : 'activa');
  }

  private liberar(): void {
    if (this.timer !== undefined) clearInterval(this.timer);
    this.timer = undefined;
    for (const evento of this.eventos) this.documento.removeEventListener(evento, this.actividad);
    this.documento.removeEventListener('visibilitychange', this.visibilidad);
    this.escuchando = false;
  }
}
