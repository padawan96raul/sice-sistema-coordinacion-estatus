import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ModoAutenticacionService } from '../../../core/auth/modo-autenticacion.service';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { LoginService } from './login.service';
import { FormErrorManagerComponent } from '../../../shared/components/form-error-manager/form-error-manager.component';
import { EstiloControlInvalidoDirective } from '../../../shared/directives/estilo-control-invalido.directive';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { MODAL_DIALOG_ERROR_LOGIN } from '../../../shared/constants/mensajes-dialog';
import { ModalDialogModel, TIPO_MODAL } from '../../../shared/components/modal-dialog/modal-dialog.model';
import { RUTA } from '../../../shared/constants/rutas';

/**
 * Entrada a SICE. Con el Directorio Activo (OpenShift) es el usuario y la contraseña de red, y el cambio o el desbloqueo
 * los hace Mesa de Servicio. En el modo local (servidor del equipo) es la cuenta de SICE: se puede solicitar una cuenta
 * y el jefe restablece la contraseña olvidada.
 */
@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, RouterLink, FormErrorManagerComponent, EstiloControlInvalidoDirective],
  templateUrl: './login.html',
  styleUrl: './login.css',
})
export class Login {

  protected isMostrarContrasena = signal(false);
  protected tipoInput = computed(() => this.isMostrarContrasena() ? 'text' : 'password');
  protected isEnviando = signal(false);

  private formBuilder = inject(FormBuilder);
  private loginService = inject(LoginService);
  private router = inject(Router);
  private modalDialogService = inject(ModalDialogService);
  private modoService = inject(ModoAutenticacionService);

  /** local: cuenta de SICE en el servidor del equipo; si no, usuario de red. */
  protected isLocal = computed(() => this.modoService.isLocal());
  protected isRegistroAbierto = computed(() => !!this.modoService.modo()?.registroAbierto);
  protected readonly rutaRegistro = ['/', RUTA.REGISTRO];

  protected formulario: FormGroup = this.formBuilder.group({
    usuario: [null, [Validators.required, Validators.maxLength(50)]],
    contrasena: [null, [Validators.required]],
  });

  constructor() {
    this.loginService.limpiarSesion();
    this.modoService.cargar().subscribe();
  }

  protected ingresar(): void {
    if (this.formulario.invalid || this.isEnviando()) {
      this.formulario.markAllAsTouched();
      return;
    }

    this.isEnviando.set(true);
    const { usuario, contrasena } = this.formulario.value;
    this.loginService.iniciarSesion(String(usuario).trim(), contrasena).subscribe(resultado => {
      this.isEnviando.set(false);
      if (resultado.exitoso) {
        // Con contraseña temporal el token no trae roles: primero la cambia.
        this.router.navigate([resultado.primerAcceso ? RUTA.CAMBIAR_CONTRASENA : RUTA.PRIVADO.RAIZ]);
        return;
      }
      // La contraseña no se conserva tras un intento fallido.
      this.formulario.get('contrasena')?.reset();
      if (resultado.mostrado) return;
      // El back explica el motivo: sin cuenta en SICE, cuenta pendiente, usuario bloqueado o contraseña vencida.
      this.modalDialogService.showDialog(resultado.mensaje
        ? new ModalDialogModel({ tipoModal: TIPO_MODAL.INFORMATIVO, titulo: 'Atención', mensajeModel: { mensaje: resultado.mensaje } })
        : MODAL_DIALOG_ERROR_LOGIN);
    });
  }
}
