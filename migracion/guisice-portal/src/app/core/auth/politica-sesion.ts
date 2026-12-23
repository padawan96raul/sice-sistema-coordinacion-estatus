import { InjectionToken } from '@angular/core';

export interface PoliticaSesion {
  /** null desactiva el cierre por inactividad hasta definir la política del proyecto. */
  inactividadMs: number | null;
  avisoAntesMs: number;
  revisionMs: number;
  renovacionTimeoutMs: number;
}

export const POLITICA_SESION = new InjectionToken<PoliticaSesion>('POLITICA_SESION', {
  providedIn: 'root',
  factory: () => ({ inactividadMs: null, avisoAntesMs: 60_000, revisionMs: 1000, renovacionTimeoutMs: 15_000 }),
});
