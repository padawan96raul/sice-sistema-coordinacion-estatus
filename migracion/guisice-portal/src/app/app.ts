import { Component, inject, signal } from '@angular/core';
import { CicloSesionService } from './core/auth/ciclo-sesion.service';
import { toSignal } from '@angular/core/rxjs-interop';
import { select } from '@ngneat/elf';
import { sesionStore } from './core/state-manager/elf/sesion/sesion.repository';
import { RouterOutlet } from '@angular/router';
import { Spinner } from './shared/components/spinner/spinner';
import { Alerta } from './shared/components/alerta/alerta';
import { HeaderSuperior } from './shared/components/header-superior/header-superior';
import { ModalDialog } from './shared/components/modal-dialog/modal-dialog';
import { MenuLateral } from './shared/components/menu-lateral/menu-lateral';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, Spinner, Alerta, HeaderSuperior, MenuLateral, ModalDialog],
  templateUrl: './app.html',
  styleUrl: './app.css'
})
export class App {
  constructor() { inject(CicloSesionService).iniciar(); }
  protected readonly title = signal('guisice-portal');

  /** El header superior solo se muestra con sesión iniciada. */
  protected readonly isAutenticado = toSignal(sesionStore.pipe(select(sesion => !!sesion.access_token && !sesion.primerAcceso)), { initialValue: false });
}
