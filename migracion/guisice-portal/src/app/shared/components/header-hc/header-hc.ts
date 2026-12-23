import { Component, inject, OnInit, signal } from '@angular/core';
import { Router } from '@angular/router';
import { ModalDialogService } from '../modal-dialog/modal-dialog.service';
import { MODAL_DIALOG_CERRAR_SESION } from '../../constants/mensajes-dialog';
import { RUTA } from '../../constants/rutas';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { UsuarioSesion } from '../../../core/state-manager/elf/sesion/sesion.repository';
import { TitleCasePipe } from '@angular/common';

@Component({
  selector: 'app-header-hc',
  imports: [TitleCasePipe],
  templateUrl: './header-hc.html',
  styleUrl: './header-hc.css',
})
export class HeaderHc implements OnInit {

  usuarioSesion = signal<UsuarioSesion | undefined>(undefined);

  private router = inject(Router);
  private modalDialogService = inject(ModalDialogService);
  private sesionService = inject(SesionService);

  ngOnInit(): void {
    // this.usuarioSesion.set(this.sesionService.obtenerUsuarioSesion());
  }

  public cerrarSesion(): void {
    this.modalDialogService.showDialog(MODAL_DIALOG_CERRAR_SESION, (isConfirmado: boolean) => {
      if (isConfirmado) {
        this.router.navigate([RUTA.LOGIN]);
      }
    });
  }

}
