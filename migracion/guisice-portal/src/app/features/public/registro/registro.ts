import { Component, inject, signal } from '@angular/core';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AutenticacionService } from '../../../core/auth/autenticacion.service';
import { FormErrorManagerComponent } from '../../../shared/components/form-error-manager/form-error-manager.component';
import { ModalDialogModel, TIPO_MODAL } from '../../../shared/components/modal-dialog/modal-dialog.model';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { RUTA } from '../../../shared/constants/rutas';
import { EstiloControlInvalidoDirective } from '../../../shared/directives/estilo-control-invalido.directive';

/** La misma política que valida mssice-cuentas (ContrasenasLocales.POLITICA). */
export const POLITICA_CONTRASENA = /^(?=.*[A-Za-zÁÉÍÓÚÜÑáéíóúüñ])(?=.*\d).{8,72}$/;
export const TEXTO_POLITICA = 'De 8 a 72 caracteres, con al menos una letra y un número.';

/** Que la confirmación sea igual a la contraseña nueva. */
export function confirmacionIgual(campo: string, confirmacion: string) {
    return (grupo: AbstractControl): ValidationErrors | null => {
        const c = grupo.get(confirmacion);
        if (!c) return null;
        const distinta = !!c.value && c.value !== grupo.get(campo)?.value;
        const errores = { ...(c.errors ?? {}) };
        if (distinta) errores['noCoincide'] = true; else delete errores['noCoincide'];
        c.setErrors(Object.keys(errores).length ? errores : null);
        return null;
    };
}

/**
 * Solicitud de cuenta (solo en el servidor del equipo). La cuenta queda pendiente hasta que el jefe la aprueba en
 * Cuentas; la contraseña que elige la persona es la definitiva.
 */
@Component({
    selector: 'app-registro',
    imports: [ReactiveFormsModule, RouterLink, FormErrorManagerComponent, EstiloControlInvalidoDirective],
    templateUrl: './registro.html',
    styleUrl: '../login/login.css',
})
export class Registro {

    private readonly fb = inject(FormBuilder);
    private readonly autenticacion = inject(AutenticacionService);
    private readonly router = inject(Router);
    private readonly modal = inject(ModalDialogService);

    protected readonly rutaLogin = ['/', RUTA.LOGIN];
    protected readonly textoPolitica = TEXTO_POLITICA;
    protected isEnviando = signal(false);

    protected formulario = this.fb.group({
        usuario: ['', [Validators.required, Validators.maxLength(50), Validators.pattern(/^[A-Za-z0-9][A-Za-z0-9._-]*$/)]],
        nombreCompleto: ['', [Validators.required, Validators.maxLength(150)]],
        correo: ['', [Validators.email, Validators.maxLength(254)]],
        password: ['', [Validators.required, Validators.pattern(POLITICA_CONTRASENA)]],
        confirmacion: ['', [Validators.required]],
    }, { validators: confirmacionIgual('password', 'confirmacion') });

    protected enviar(): void {
        if (this.formulario.invalid || this.isEnviando()) {
            this.formulario.markAllAsTouched();
            return;
        }
        const v = this.formulario.getRawValue();
        this.isEnviando.set(true);
        this.autenticacion.registrar({
            usuario: String(v.usuario).trim().toLowerCase(),
            nombreCompleto: String(v.nombreCompleto).trim(),
            correo: v.correo?.trim() || null,
            password: String(v.password),
        }).subscribe({
            next: r => {
                this.isEnviando.set(false);
                this.modal.showDialog(new ModalDialogModel({ tipoModal: TIPO_MODAL.INFORMATIVO, titulo: 'Solicitud enviada', mensajeModel: { mensaje: r.mensaje } }));
                void this.router.navigate(this.rutaLogin);
            },
            error: e => {
                this.isEnviando.set(false);
                this.formulario.controls.password.reset();
                this.formulario.controls.confirmacion.reset();
                // 500 y 503 ya los avisa el interceptor.
                if (e?.status === 500 || e?.status === 503) return;
                this.modal.showDialog(new ModalDialogModel({ tipoModal: TIPO_MODAL.INFORMATIVO, titulo: 'Atención',
                    mensajeModel: { mensaje: e?.error?.mensaje ?? 'No fue posible registrar tu solicitud.' } }));
            },
        });
    }
}
