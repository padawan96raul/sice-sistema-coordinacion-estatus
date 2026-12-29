import { Component, inject, OnInit, signal } from '@angular/core';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { ModalDialogModel, TIPO_MODAL } from '../../../shared/components/modal-dialog/modal-dialog.model';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { MiConexionService } from './mi-conexion.service';

/**
 * Captura de la contraseña del Instituto (la misma con que se entra a la red, a TFS y al correo). En el Instituto cambia cada
 * mes: cuando TFS o el correo la rechazan, o a los 30 días, SICE avisa en todas las pantallas y aquí se escribe la nueva.
 * La contraseña nunca se vuelve a mostrar: el campo siempre empieza vacío.
 */
@Component({
    selector: 'app-mi-conexion',
    templateUrl: './mi-conexion.html',
    styleUrl: './mi-conexion.css',
})
export class MiConexion implements OnInit {
    protected readonly conexion = inject(MiConexionService);
    private readonly modal = inject(ModalDialogService);

    protected readonly usuario = signal('');
    protected readonly password = signal('');
    protected readonly cargando = signal(true);
    protected readonly guardando = signal(false);
    protected readonly aviso = signal<string | null>(null);
    protected readonly error = signal<string | null>(null);

    ngOnInit(): void {
        this.conexion.consultar().subscribe({
            next: e => {
                this.usuario.set(e.ref_usuario ?? '');
                this.cargando.set(false);
            },
            error: (e: ErrorApi) => {
                this.cargando.set(false);
                this.error.set(e.message);
            },
        });
    }

    protected guardar(): void {
        if (this.guardando() || !this.password()) return;
        this.guardando.set(true);
        this.aviso.set(null);
        this.conexion.guardar(this.usuario().trim(), this.password()).subscribe({
            next: mensaje => {
                this.guardando.set(false);
                this.password.set('');
                this.aviso.set(mensaje);
            },
            // El interceptor muestra el mensaje del micro (400 sin contraseña o usuario inválido).
            error: () => this.guardando.set(false),
        });
    }

    protected confirmarQuitar(): void {
        this.modal.showDialog(new ModalDialogModel({
            tipoModal: TIPO_MODAL.CONFIRMACION,
            titulo: 'Quitar mi contraseña',
            mensajeModel: { mensaje: 'SICE borrará tu contraseña del Instituto. Mientras no la vuelvas a capturar no consultará TFS ni enviará tu correo, tampoco el envío semanal automático. ¿La quitas?' },
            textoAceptar: 'Quitar',
        }), (confirmado: boolean) => {
            // showDialog reemplaza funcionConfirmar del modelo: la acción va en este callback.
            if (confirmado) this.quitar();
        });
    }

    private quitar(): void {
        this.aviso.set(null);
        this.conexion.quitar().subscribe({
            next: mensaje => {
                this.password.set('');
                this.aviso.set(mensaje);
            },
            error: () => undefined, // El interceptor muestra el mensaje del micro.
        });
    }

    protected fecha(iso: string | null): string {
        if (!iso) return '';
        const d = new Date(iso);
        const dos = (n: number) => String(n).padStart(2, '0');
        return `${dos(d.getDate())}/${dos(d.getMonth() + 1)}/${d.getFullYear()} ${dos(d.getHours())}:${dos(d.getMinutes())}`;
    }
}
