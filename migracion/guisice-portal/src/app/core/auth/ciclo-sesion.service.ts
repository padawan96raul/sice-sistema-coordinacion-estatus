import { DestroyRef, Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { distinctUntilChanged, map } from 'rxjs';
import { SesionService } from '../state-manager/elf/sesion/sesion.service';
import { InactividadService } from './inactividad.service';
import { ApiTableroService } from '../api/api-tablero.service';
import { PerfilService } from './perfil.service';
import { RUTA } from '../../shared/constants/rutas';
import { ModalDialogService } from '../../shared/components/modal-dialog/modal-dialog.service';
import { ModalDialogModel, TIPO_MODAL } from '../../shared/components/modal-dialog/modal-dialog.model';

/** Vincula actividad y cachés con la sesión. No fija tiempos ni interpreta claims. */
@Injectable({ providedIn: 'root' })
export class CicloSesionService {
  private readonly sesion = inject(SesionService);
  private readonly inactividad = inject(InactividadService);
  private readonly cache = inject(ApiTableroService);
  private readonly perfil = inject(PerfilService);
  private readonly router = inject(Router);
  private readonly modal = inject(ModalDialogService);
  private readonly destroyRef = inject(DestroyRef);
  private iniciado = false;

  iniciar(): void {
    if (this.iniciado) return;
    this.iniciado = true;
    this.sesion.cambios$.pipe(map(() => this.sesion.obtenerRevision()), distinctUntilChanged(), takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      this.cache.invalidarCache();
      this.perfil.perfil.set(null);
    });
    this.sesion.cambios$.pipe(map(s => ({ activa: !!s.access_token && !s.primerAcceso, revision: this.sesion.obtenerRevision() })), distinctUntilChanged((a, b) => a.activa === b.activa && a.revision === b.revision), takeUntilDestroyed(this.destroyRef)).subscribe(({ activa }) => {
      this.inactividad.detener();
      if (activa) this.inactividad.iniciar();
    });
    this.inactividad.vencida$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
      this.sesion.limpiarSesion();
      this.modal.showDialog(new ModalDialogModel({ tipoModal: TIPO_MODAL.INFORMATIVO, titulo: 'Sesión finalizada', mensajeModel: { mensaje: 'La sesión se cerró por inactividad. Inicia sesión nuevamente para continuar.' } }));
      void this.router.navigate([RUTA.LOGIN]);
    });
    this.destroyRef.onDestroy(() => this.inactividad.detener());
  }
}
