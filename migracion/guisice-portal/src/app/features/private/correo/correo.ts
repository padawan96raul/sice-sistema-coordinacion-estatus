import { DatePipe, DOCUMENT } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DomSanitizer, SafeHtml } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { ModalDialogModel, TIPO_MODAL } from '../../../shared/components/modal-dialog/modal-dialog.model';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { Paginador } from '../../../shared/components/paginador/paginador';
import { ROL } from '../../../shared/constants/roles';
import { RUTA, rutaAvance } from '../../../shared/constants/rutas';
import { CorreoApiService } from './correo-api.service';
import { Envio, VistaCorreo } from './correo.model';
import { guardarArchivo } from '../../../shared/utils/descarga.utils';

const TAMANO_PAGINA = 20;

/**
 * Correo de estatus de un proyecto: vista previa, descarga del .eml para Outlook, envío por el relay (si el ambiente lo
 * tiene) e historial. Descarga y envía solo el operativo dueño; el jefe lo ve en lectura (CodigoRol de mssice-envios).
 * Los errores 400, 403, 500 y 503 los muestra el interceptor con el mensaje del back; aquí solo se pintan los demás.
 */
import { CONTRASENA_RECHAZADA } from '../mi-conexion/mi-conexion.model';
import { MiConexionService } from '../mi-conexion/mi-conexion.service';

@Component({
    selector: 'app-correo',
    imports: [RouterLink, DatePipe, Paginador],
    templateUrl: './correo.html',
    styleUrl: './correo.css',
})
export class Correo implements OnInit {
    private readonly conexion = inject(MiConexionService);

    private readonly correoApi = inject(CorreoApiService);
    private readonly sesion = inject(SesionService);
    private readonly ruta = inject(ActivatedRoute);
    private readonly modal = inject(ModalDialogService);
    private readonly sanitizer = inject(DomSanitizer);
    private readonly documento = inject(DOCUMENT);

    protected readonly tamanoPagina = TAMANO_PAGINA;
    protected readonly rutaProyectos = ['/', RUTA.PRIVADO.RAIZ, RUTA.PRIVADO.PROYECTOS];

    /** El jefe solo lee. Un operativo que llega aquí es el dueño: con otro proyecto el micro responde 404. */
    protected readonly isOperativo = this.sesion.tieneRol(ROL.OPERATIVO);
    protected readonly idProyecto = Number(this.ruta.snapshot.paramMap.get('idProyecto'));
    protected readonly rutaAvance = rutaAvance(this.idProyecto);

    protected readonly correo = signal<VistaCorreo | null>(null);
    protected readonly cargando = signal(false);
    protected readonly error = signal<string | null>(null);
    protected readonly aviso = signal<string | null>(null);
    protected readonly ocupado = signal(false);
    protected readonly verTexto = signal(false);

    protected readonly envios = signal<Envio[]>([]);
    protected readonly totalEnvios = signal(0);
    protected readonly pagina = signal(0);

    protected readonly tieneDestinatarios = computed(() => (this.correo()?.para.length ?? 0) > 0);
    protected readonly puedeEnviar = computed(() => !!this.correo()?.isSmtpHabilitado && this.tieneDestinatarios() && !this.ocupado());

    /**
     * El HTML lo arma mssice-envios con estilos en línea (Outlook ignora las hojas de estilo, RN-23) y el sanitizador de
     * Angular quitaría los `style`. Se confía en él solo dentro de un iframe con `sandbox` vacío: sin scripts, sin
     * formularios y con origen opaco, así que no puede tocar la sesión ni el portal.
     */
    protected readonly htmlSeguro = computed<SafeHtml | null>(() => {
        const c = this.correo();
        return c ? this.sanitizer.bypassSecurityTrustHtml(c.html) : null;
    });

    ngOnInit(): void {
        if (!Number.isInteger(this.idProyecto) || this.idProyecto <= 0) {
            this.error.set('El proyecto no es válido.');
            return;
        }
        this.cargarVistaPrevia();
        this.cargarHistorial();
    }

    protected cargarVistaPrevia(): void {
        this.cargando.set(true);
        this.correoApi.vistaPrevia(this.idProyecto).subscribe({
            next: c => {
                this.correo.set(c);
                this.cargando.set(false);
            },
            error: (e: ErrorApi) => {
                this.cargando.set(false);
                this.error.set(e.message);
            },
        });
    }

    protected cambiarPagina(pagina: number): void {
        this.pagina.set(pagina);
        this.cargarHistorial();
    }

    protected descargarEml(): void {
        this.limpiarMensajes();
        this.ocupado.set(true);
        this.correoApi.descargarEml(this.idProyecto).subscribe({
            next: archivo => {
                this.ocupado.set(false);
                guardarArchivo(this.documento, archivo.nombre, archivo.datos);
                this.aviso.set(`Se descargó «${archivo.nombre}». Ábrelo con Outlook, revísalo y envíalo desde tu buzón.`);
                this.despuesDeRegistrar();
            },
            error: (e: ErrorApi) => {
                this.ocupado.set(false);
                this.mostrarSiNoLoMuestraElInterceptor(e);
                // TFS o el correo rechazaron la contraseña del Instituto: el aviso del layout se pinta sin esperar a navegar.
                if (e.errorCode === CONTRASENA_RECHAZADA) this.conexion.consultar().subscribe({ error: () => undefined });
            },
        });
    }

    /** Una confirmación vale para un envío (regla 14): el diálogo nombra a quién va. */
    protected confirmarEnvio(soloAMi: boolean): void {
        const c = this.correo();
        if (!c || (!soloAMi && !this.puedeEnviar())) return;
        const mensaje = soloAMi
            ? 'Se te enviará una prueba solo a ti. No cuenta como el estatus de la semana. ¿La envío?'
            : `Se enviará «${c.asunto}» a ${c.para.join(', ')}${c.cc.length ? ` con copia a ${c.cc.join(', ')}` : ''}. ¿Lo envío?`;
        this.modal.showDialog(new ModalDialogModel({
            tipoModal: TIPO_MODAL.CONFIRMACION,
            titulo: soloAMi ? 'Enviarme una prueba' : 'Enviar el correo de estatus',
            mensajeModel: { mensaje },
            textoAceptar: 'Enviar',
        }), (confirmado: boolean) => {
            // showDialog reemplaza funcionConfirmar del modelo: la acción va en este callback.
            if (confirmado) this.enviar(soloAMi);
        });
    }

    protected claseEstado(cve: string): string {
        return cve === 'enviado' ? 'estado estado-enviado' : cve === 'error' ? 'estado estado-error' : 'estado estado-borrador';
    }

    private enviar(soloAMi: boolean): void {
        this.limpiarMensajes();
        this.ocupado.set(true);
        this.correoApi.enviar(this.idProyecto, soloAMi).subscribe({
            next: mensaje => {
                this.ocupado.set(false);
                this.aviso.set(mensaje);
                this.despuesDeRegistrar();
            },
            error: (e: ErrorApi) => {
                this.ocupado.set(false);
                this.mostrarSiNoLoMuestraElInterceptor(e);
                // TFS o el correo rechazaron la contraseña del Instituto: el aviso del layout se pinta sin esperar a navegar.
                if (e.errorCode === CONTRASENA_RECHAZADA) this.conexion.consultar().subscribe({ error: () => undefined });
                // Una falla del relay queda en el historial con estado «error».
                this.cargarHistorial();
            },
        });
    }

    private cargarHistorial(): void {
        this.correoApi.historial(this.idProyecto, this.pagina(), TAMANO_PAGINA).subscribe({
            next: p => {
                this.envios.set(p.content);
                this.totalEnvios.set(p.totalElements);
            },
            error: (e: ErrorApi) => {
                this.envios.set([]);
                this.totalEnvios.set(0);
                this.mostrarSiNoLoMuestraElInterceptor(e);
            },
        });
    }

    /** Tras registrar un envío cambia el historial y la marca de «sin cambios» de la vista previa. */
    private despuesDeRegistrar(): void {
        this.pagina.set(0);
        this.cargarHistorial();
        this.cargarVistaPrevia();
    }

    private limpiarMensajes(): void {
        this.aviso.set(null);
        this.error.set(null);
    }

    /** El interceptor ya muestra 400, 403, 500 y 503 en un modal con el mensaje del back; no se duplica. */
    private mostrarSiNoLoMuestraElInterceptor(e: ErrorApi): void {
        if (![400, 403, 500, 503].includes(e.httpStatus ?? e.code))
            this.error.set(e.message);
    }
}
