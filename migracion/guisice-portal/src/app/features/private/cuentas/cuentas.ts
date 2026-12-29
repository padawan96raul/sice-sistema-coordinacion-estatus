import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { ModalDialogModel, TIPO_MODAL } from '../../../shared/components/modal-dialog/modal-dialog.model';
import { ModoAutenticacionService } from '../../../core/auth/modo-autenticacion.service';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { Paginador } from '../../../shared/components/paginador/paginador';
import { CveRol, Cuenta, ROLES_CUENTA, SolicitudCuenta } from './cuenta.model';
import { CuentasApiService } from './cuentas-api.service';

const TAMANO_PAGINA = 20;
/** Igual que el micro: usuario de red sin dominio. */
const USUARIO_RED = /^[a-zA-Z0-9][a-zA-Z0-9._-]{0,49}$/;
const FECHA = new Intl.DateTimeFormat('es-MX', { dateStyle: 'short', timeStyle: 'short' });

/**
 * Cuentas de SICE: quién entra y con qué rol. Solo el jefe (la ruta tiene exigirRol y el micro, @PreAuthorize).
 * La contraseña no se administra aquí: es la de red. El jefe no puede cambiar su propio rol ni darse de baja;
 * la pantalla no lo ofrece y el micro lo rechaza con 409.
 */
@Component({
    selector: 'app-cuentas',
    imports: [ReactiveFormsModule, Paginador],
    templateUrl: './cuentas.html',
    styleUrl: './cuentas.css',
})
export class Cuentas implements OnInit {

    private readonly cuentasApi = inject(CuentasApiService);
    private readonly sesion = inject(SesionService);
    private readonly modal = inject(ModalDialogService);
    private readonly modoService = inject(ModoAutenticacionService);

    /** Servidor del equipo: las cuentas tienen contraseña de SICE y el jefe la entrega y la restablece. */
    protected readonly isLocal = computed(() => this.modoService.isLocal());
    /** La contraseña temporal recién generada: se muestra una vez y se olvida al cerrar el aviso. */
    protected readonly temporal = signal<{ nombre: string; usuario: string; contrasena: string } | null>(null);

    protected readonly roles = ROLES_CUENTA;
    protected readonly tamanoPagina = TAMANO_PAGINA;
    /** El `sub` del token: el usuario de red de quien está usando la pantalla. */
    protected readonly yo = (this.sesion.obtenerUsuarioSesion()?.matricula ?? '').toLowerCase();

    protected readonly cuentas = signal<Cuenta[]>([]);
    protected readonly totalElementos = signal(0);
    protected readonly pagina = signal(0);
    protected readonly busqueda = signal('');
    protected readonly cargando = signal(false);
    protected readonly error = signal<string | null>(null);
    protected readonly aviso = signal<string | null>(null);

    /** null: sin formulario; 'nueva': alta; Cuenta: edición de esa cuenta. */
    protected readonly editando = signal<Cuenta | 'nueva' | null>(null);
    protected readonly guardando = signal(false);
    protected readonly intentoGuardar = signal(false);

    protected readonly hayCuentas = computed(() => this.cuentas().length > 0);
    protected readonly pendientes = computed(() => this.cuentas().filter(c => c.isPendiente).length);
    protected readonly esAlta = computed(() => this.editando() === 'nueva');
    protected readonly editandoMiCuenta = computed(() => {
        const e = this.editando();
        return e !== null && e !== 'nueva' && this.esMia(e);
    });

    protected readonly formulario = new FormGroup({
        usuario: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.pattern(USUARIO_RED)] }),
        nombre: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(150)] }),
        correo: new FormControl('', { nonNullable: true, validators: [Validators.email, Validators.maxLength(254)] }),
        cveRol: new FormControl<CveRol>('operativo', { nonNullable: true }),
    });

    ngOnInit(): void {
        this.cargar();
    }

    protected cargar(): void {
        this.cargando.set(true);
        this.error.set(null);
        this.cuentasApi.listar(this.busqueda(), this.pagina(), TAMANO_PAGINA).subscribe({
            next: p => {
                this.cuentas.set(p.content);
                this.totalElementos.set(p.totalElements);
                this.cargando.set(false);
            },
            error: (e: ErrorApi) => {
                this.error.set(e.message);
                this.cuentas.set([]);
                this.totalElementos.set(0);
                this.cargando.set(false);
            },
        });
    }

    protected buscar(texto: string): void {
        this.busqueda.set(texto);
        this.pagina.set(0);
        this.cargar();
    }

    protected cambiarPagina(pagina: number): void {
        this.pagina.set(pagina);
        this.cargar();
    }

    protected nueva(): void {
        this.aviso.set(null);
        this.llenarFormulario(null);
        this.editando.set('nueva');
    }

    protected editar(cuenta: Cuenta): void {
        this.aviso.set(null);
        this.llenarFormulario(cuenta);
        this.editando.set(cuenta);
    }

    protected cancelar(): void {
        this.editando.set(null);
    }

    protected guardar(): void {
        this.intentoGuardar.set(true);
        this.formulario.markAllAsTouched();
        if (this.formulario.invalid) return;

        const objetivo = this.editando();
        const solicitud = this.formulario.getRawValue() as SolicitudCuenta;
        const peticion = objetivo === 'nueva' || objetivo === null
            ? this.cuentasApi.registrar(solicitud)
            : this.cuentasApi.actualizar(objetivo.idCuenta, solicitud);

        this.guardando.set(true);
        peticion.subscribe({
            next: c => {
                this.guardando.set(false);
                this.editando.set(null);
                const conTemporal = objetivo === 'nueva' && !!c.contrasenaTemporal;
                if (conTemporal) this.temporal.set({ nombre: c.nombre, usuario: c.usuario, contrasena: c.contrasenaTemporal! });
                this.aviso.set(objetivo !== 'nueva'
                    ? `Se guardaron los cambios de ${c.nombre}.`
                    : conTemporal ? `Se dio de alta a ${c.nombre} (${c.usuario}).`
                        : `Se dio de alta a ${c.nombre} (${c.usuario}). Entra con su usuario y contraseña de red.`);
                this.cargar();
            },
            error: (e: ErrorApi) => {
                this.guardando.set(false);
                this.mostrarSiNoLoMuestraElInterceptor(e);
            },
        });
    }

    protected aprobar(cuenta: Cuenta): void {
        const solicitud: SolicitudCuenta = { usuario: cuenta.usuario, nombre: cuenta.nombre, correo: cuenta.correo, cveRol: cuenta.cveRol };
        this.cuentasApi.actualizar(cuenta.idCuenta, solicitud, true).subscribe({
            next: c => {
                this.aviso.set(`${c.nombre} ya puede entrar a SICE.`);
                this.cargar();
            },
            error: (e: ErrorApi) => this.mostrarSiNoLoMuestraElInterceptor(e),
        });
    }

    protected confirmarBaja(cuenta: Cuenta): void {
        this.modal.showDialog(new ModalDialogModel({
            tipoModal: TIPO_MODAL.CONFIRMACION,
            titulo: 'Dar de baja la cuenta',
            mensajeModel: { mensaje: `${cuenta.nombre} (${cuenta.usuario}) ya no podrá entrar a SICE y, por seguridad, se borra su contraseña del Instituto guardada en «Mi conexión». Sus proyectos no se borran. ¿La das de baja?` },
            textoAceptar: 'Dar de baja',
        }), (confirmado: boolean) => {
            // showDialog reemplaza funcionConfirmar del modelo: la acción va en este callback.
            if (confirmado) this.darDeBaja(cuenta);
        });
    }

    protected confirmarRestablecer(cuenta: Cuenta): void {
        this.modal.showDialog(new ModalDialogModel({
            tipoModal: TIPO_MODAL.CONFIRMACION,
            titulo: 'Restablecer contraseña',
            mensajeModel: { mensaje: `Se generará una contraseña temporal para ${cuenta.nombre} (${cuenta.usuario}) y su contraseña actual dejará de servir. ¿Continúas?` },
            textoAceptar: 'Restablecer',
        }), (confirmado: boolean) => {
            if (!confirmado) return;
            this.cuentasApi.restablecerContrasena(cuenta.idCuenta).subscribe({
                next: c => {
                    if (c.contrasenaTemporal) this.temporal.set({ nombre: c.nombre, usuario: c.usuario, contrasena: c.contrasenaTemporal });
                    this.aviso.set(null);
                },
                error: (e: ErrorApi) => this.mostrarSiNoLoMuestraElInterceptor(e),
            });
        });
    }

    protected cerrarTemporal(): void {
        this.temporal.set(null);
    }

    protected esMia(cuenta: Cuenta): boolean {
        return !!this.yo && cuenta.usuario === this.yo;
    }

    protected fecha(iso: string | null): string {
        return iso ? FECHA.format(new Date(iso)) : 'Nunca';
    }

    protected invalido(control: string): boolean {
        const c = this.formulario.get(control);
        return !!c && c.invalid && (c.touched || this.intentoGuardar());
    }

    private darDeBaja(cuenta: Cuenta): void {
        this.cuentasApi.darDeBaja(cuenta.idCuenta).subscribe({
            next: () => {
                this.aviso.set(`${cuenta.nombre} se dio de baja.`);
                this.cargar();
            },
            error: (e: ErrorApi) => this.mostrarSiNoLoMuestraElInterceptor(e),
        });
    }

    private llenarFormulario(c: Cuenta | null): void {
        this.intentoGuardar.set(false);
        this.formulario.reset({ usuario: c?.usuario ?? '', nombre: c?.nombre ?? '', correo: c?.correo ?? '', cveRol: c?.cveRol ?? 'operativo' });
        // El usuario de red no cambia después del alta, y el jefe no cambia su propio rol.
        if (c) this.formulario.controls.usuario.disable(); else this.formulario.controls.usuario.enable();
        if (c && this.esMia(c)) this.formulario.controls.cveRol.disable(); else this.formulario.controls.cveRol.enable();
    }

    /** El interceptor ya muestra 400, 403, 500 y 503 con el mensaje del back; aquí van los demás (404, 409). */
    private mostrarSiNoLoMuestraElInterceptor(e: ErrorApi): void {
        if (![400, 403, 500, 503].includes(e.httpStatus ?? e.code))
            this.error.set(e.message);
    }
}
