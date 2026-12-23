import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { FormErrorManagerComponent } from '../../../shared/components/form-error-manager/form-error-manager.component';
import { ModalDialogModel, TIPO_MODAL } from '../../../shared/components/modal-dialog/modal-dialog.model';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { RUTA } from '../../../shared/constants/rutas';
import { EstiloControlInvalidoDirective } from '../../../shared/directives/estilo-control-invalido.directive';
import { LoginService } from '../login/login.service';
import { confirmacionIgual, POLITICA_CONTRASENA, TEXTO_POLITICA } from '../registro/registro';

/**
 * Cambio de la contraseña propia (modo local). Con una contraseña temporal (alta o restablecimiento) es obligatorio:
 * el token no trae roles y ninguna otra pantalla responde hasta cambiarla.
 */
@Component({
    selector: 'app-cambiar-contrasena',
    imports: [ReactiveFormsModule, FormErrorManagerComponent, EstiloControlInvalidoDirective],
    templateUrl: './cambiar-contrasena.html',
    styleUrl: '../login/login.css',
})
export class CambiarContrasena {

    private readonly fb = inject(FormBuilder);
    private readonly loginService = inject(LoginService);
    private readonly sesion = inject(SesionService);
    private readonly router = inject(Router);
    private readonly modal = inject(ModalDialogService);

    protected readonly isTemporal = signal(!!this.sesion.obtenerSesionProps()?.primerAcceso);
    protected readonly textoPolitica = TEXTO_POLITICA;
    protected isEnviando = signal(false);

    protected formulario = this.fb.group({
        actual: ['', [Validators.required]],
        nueva: ['', [Validators.required, Validators.pattern(POLITICA_CONTRASENA)]],
        confirmacion: ['', [Validators.required]],
    }, { validators: confirmacionIgual('nueva', 'confirmacion') });

    protected cambiar(): void {
        if (this.formulario.invalid || this.isEnviando()) {
            this.formulario.markAllAsTouched();
            return;
        }
        const v = this.formulario.getRawValue();
        this.isEnviando.set(true);
        this.loginService.cambiarContrasena(String(v.actual), String(v.nueva)).subscribe(r => {
            this.isEnviando.set(false);
            if (r.exitoso) {
                this.modal.showDialog(new ModalDialogModel({ tipoModal: TIPO_MODAL.INFORMATIVO, titulo: 'Listo', mensajeModel: { mensaje: r.mensaje ?? 'Tu contraseña se cambió.' } }));
                void this.router.navigate(['/', RUTA.PRIVADO.RAIZ]);
                return;
            }
            this.formulario.reset();
            if (r.mostrado) return;
            this.modal.showDialog(new ModalDialogModel({ tipoModal: TIPO_MODAL.INFORMATIVO, titulo: 'Atención',
                mensajeModel: { mensaje: r.mensaje ?? 'No fue posible cambiar tu contraseña.' } }));
        });
    }

    /** Con contraseña temporal no hay a dónde regresar: se cierra la sesión. */
    protected cancelar(): void {
        if (!this.isTemporal()) {
            void this.router.navigate(['/', RUTA.PRIVADO.RAIZ]);
            return;
        }
        this.loginService.cerrarSesion().subscribe(() => void this.router.navigate(['/', RUTA.LOGIN]));
    }
}
