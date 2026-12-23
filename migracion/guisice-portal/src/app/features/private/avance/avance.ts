import { DecimalPipe, DOCUMENT } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { ModalDialogModel, TIPO_MODAL } from '../../../shared/components/modal-dialog/modal-dialog.model';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { ROL } from '../../../shared/constants/roles';
import { RUTA, rutaCorreo } from '../../../shared/constants/rutas';
import { guardarArchivo } from '../../../shared/utils/descarga.utils';
import { AvanceApiService } from './avance-api.service';
import {
    aCuerpo, aFormulario, agregarFrase, ActividadForm, actividadVacia, AvanceApi, AvanceForm, CalculoApi, CasoApi, CasoForm, casosTfs, casoVacio, EnlaceForm,
    enlaceVacio, EstadoTareaApi, FilaForm, filaVacia, FUENTES, ModoTotal, TareaApi, TareaForm, tareasTfs, tareaVacia,
} from './avance.model';

type Lista = 'filas' | 'actividades' | 'enlaces' | 'tareas' | 'casos';

const VACIOS: Record<Lista, () => unknown> = {
    filas: filaVacia, actividades: actividadVacia, enlaces: enlaceVacio, tareas: tareaVacia, casos: casoVacio,
};

/**
 * Captura del avance que lleva el correo (proyecto_avance de la 4.13): tabla de ejecución, resumen de actividades, enlaces y
 * nota. Los porcentajes los calcula mssice-envios al guardar, con las reglas de la 4.13; la pantalla no las repite.
 * Edita solo el operativo dueño; el jefe la ve en lectura. Los 400 los muestra el interceptor con el mensaje del micro.
 * La tabla de ejecución también se llena con el formato de Excel (avance_formato y avance_cargar_excel de la 4.13).
 * Las actividades de la semana y los casos manuales se guardan con el mismo botón; los que vienen de TFS solo se ven.
 */
@Component({
    selector: 'app-avance',
    imports: [RouterLink, DecimalPipe],
    templateUrl: './avance.html',
    styleUrl: './avance.css',
})
export class AvanceCaptura implements OnInit {

    private readonly avanceApi = inject(AvanceApiService);
    private readonly sesion = inject(SesionService);
    private readonly ruta = inject(ActivatedRoute);
    private readonly router = inject(Router);
    private readonly modal = inject(ModalDialogService);
    private readonly documento = inject(DOCUMENT);

    protected readonly fuentes = FUENTES;
    protected readonly rutaProyectos = ['/', RUTA.PRIVADO.RAIZ, RUTA.PRIVADO.PROYECTOS];
    protected readonly idProyecto = Number(this.ruta.snapshot.paramMap.get('idProyecto'));
    protected readonly rutaCorreo = rutaCorreo(this.idProyecto);
    protected readonly isOperativo = this.sesion.tieneRol(ROL.OPERATIVO);

    protected readonly form = signal<AvanceForm | null>(null);
    protected readonly calculo = signal<CalculoApi | null>(null);
    protected readonly isEditable = signal(false);
    protected readonly isCapturado = signal(false);
    /** Hubo cambios después de cargar o guardar: los porcentajes de la pantalla son los de lo guardado. */
    protected readonly isSucio = signal(false);
    protected readonly cargando = signal(false);
    protected readonly ocupado = signal(false);
    protected readonly error = signal<string | null>(null);
    protected readonly aviso = signal<string | null>(null);
    /** Lo que trajo TFS: se ve, pero lo vuelve a escribir mssice-tfs en cada sincronización. */
    protected readonly tfsTareas = signal<TareaApi[]>([]);
    protected readonly tfsCasos = signal<CasoApi[]>([]);
    protected readonly estados = signal<EstadoTareaApi[]>([]);
    protected readonly sugerencias = signal<string[]>([]);
    protected readonly frasesObservacion = signal<string[]>([]);
    protected readonly frasesNota = signal<string[]>([]);
    /** La actividad cuyas observaciones se enfocaron al último: ahí van las frases de observación. */
    protected readonly obsActiva = signal<number | null>(null);

    protected readonly sumaPesos = computed(() =>
        (this.form()?.actividades ?? []).reduce((s, a) => s + (Number(a.peso.replace(',', '.')) || 0), 0));

    ngOnInit(): void {
        if (!Number.isInteger(this.idProyecto) || this.idProyecto <= 0) {
            this.error.set('El proyecto no es válido.');
            return;
        }
        this.cargando.set(true);
        this.avanceApi.consultar(this.idProyecto).subscribe({
            next: a => {
                this.cargando.set(false);
                this.aplicar(a);
            },
            error: (e: ErrorApi) => {
                this.cargando.set(false);
                this.error.set(e.message);
            },
        });
    }

    protected cambiar<K extends keyof AvanceForm>(campo: K, valor: AvanceForm[K]): void {
        this.form.update(f => (f ? { ...f, [campo]: valor } : f));
        this.isSucio.set(true);
    }

    protected cambiarModo(valor: string): void {
        this.cambiar('modoTotal', (valor === 'cp' ? 'cp' : 'promedio') as ModoTotal);
    }

    protected cambiarFila(i: number, campo: keyof FilaForm, valor: string): void {
        this.cambiarEn('filas', i, { [campo]: valor } as Partial<FilaForm>);
    }

    protected cambiarActividad(i: number, campo: keyof ActividadForm, valor: string): void {
        this.cambiarEn('actividades', i, { [campo]: valor } as Partial<ActividadForm>);
    }

    protected cambiarEnlace(i: number, campo: keyof EnlaceForm, valor: string): void {
        this.cambiarEn('enlaces', i, { [campo]: valor } as Partial<EnlaceForm>);
    }

    protected cambiarTarea(i: number, campo: keyof TareaForm, valor: string | boolean): void {
        this.cambiarEn('tareas', i, { [campo]: valor } as Partial<TareaForm>);
    }

    protected cambiarCaso(i: number, campo: keyof CasoForm, valor: string): void {
        this.cambiarEn('casos', i, { [campo]: valor } as Partial<CasoForm>);
    }

    /** Muestra la frase como un renglón: el «\\n» se ve como «↵». */
    protected verFrase(frase: string): string {
        return frase.replace(/\\n/g, ' ↵ ');
    }

    protected insertarObservacion(frase: string): void {
        const i = this.obsActiva();
        const f = this.form();
        if (i === null || !f || !f.tareas[i]) return;
        this.cambiarTarea(i, 'obs', agregarFrase(f.tareas[i].obs, frase));
    }

    protected insertarNota(frase: string): void {
        const f = this.form();
        if (f) this.cambiar('nota', agregarFrase(f.nota, frase));
    }

    protected desEstado(cve: string): string {
        return this.estados().find(e => e.cve_estado_tarea === cve)?.des_estado_tarea ?? cve;
    }

    protected agregar(lista: Lista): void {
        const nuevo = VACIOS[lista]();
        this.form.update(f => (f ? { ...f, [lista]: [...f[lista], nuevo] } : f));
        this.isSucio.set(true);
    }

    protected quitar(lista: Lista, i: number): void {
        this.form.update(f => (f ? { ...f, [lista]: f[lista].filter((_, j) => j !== i) } : f));
        if (lista === 'tareas') this.obsActiva.set(null);
        this.isSucio.set(true);
    }

    /** Con «después» = correo, al guardar abre la vista previa (el «Guardar y ver el correo» de la 4.13). */
    protected guardar(despues: 'quedarse' | 'correo' = 'quedarse'): void {
        const f = this.form();
        if (!f || !this.isEditable()) return;
        this.aviso.set(null);
        this.error.set(null);
        let cuerpo: AvanceApi;
        try {
            cuerpo = aCuerpo(f);
        } catch (e) {
            this.error.set((e as Error).message);
            return;
        }
        this.ocupado.set(true);
        this.avanceApi.guardar(this.idProyecto, cuerpo).subscribe({
            next: r => {
                this.ocupado.set(false);
                this.aplicar(r.avance);
                if (despues === 'correo') this.router.navigate(this.rutaCorreo);
                else this.aviso.set(r.mensaje);
            },
            error: (e: ErrorApi) => {
                this.ocupado.set(false);
                this.mostrarSiNoLoMuestraElInterceptor(e);
            },
        });
    }

    /** El formato lleva la tabla guardada, no lo que esté sin guardar en pantalla. */
    protected descargarFormato(): void {
        this.aviso.set(null);
        this.error.set(null);
        this.ocupado.set(true);
        this.avanceApi.descargarFormato(this.idProyecto).subscribe({
            next: archivo => {
                this.ocupado.set(false);
                guardarArchivo(this.documento, archivo.nombre, archivo.datos);
                this.aviso.set(`Se descargó «${archivo.nombre}». Llénalo en Excel y cárgalo aquí.`);
            },
            error: (e: ErrorApi) => {
                this.ocupado.set(false);
                this.mostrarSiNoLoMuestraElInterceptor(e);
            },
        });
    }

    /** Con cambios sin guardar pide confirmación: la carga reemplaza la tabla y la pantalla se recarga con lo guardado. */
    protected elegirExcel(entrada: HTMLInputElement): void {
        const archivo = entrada.files?.[0];
        entrada.value = ''; // elegir otra vez el mismo archivo (ya corregido) vuelve a disparar el cambio
        if (!archivo || !this.isEditable()) return;
        if (!this.isSucio()) {
            this.cargarExcel(archivo);
            return;
        }
        this.modal.showDialog(new ModalDialogModel({
            tipoModal: TIPO_MODAL.CONFIRMACION,
            titulo: 'Cargar el Excel',
            mensajeModel: { mensaje: `Tienes cambios sin guardar. Al cargar «${archivo.name}» se reemplaza la tabla de ejecución y esos cambios se pierden. ¿Lo cargas?` },
            textoAceptar: 'Cargar',
        }), (confirmado: boolean) => {
            // showDialog reemplaza funcionConfirmar del modelo: la acción va en este callback.
            if (confirmado) this.cargarExcel(archivo);
        });
    }

    private cargarExcel(archivo: File): void {
        this.aviso.set(null);
        this.error.set(null);
        this.ocupado.set(true);
        this.avanceApi.cargarFormato(this.idProyecto, archivo).subscribe({
            next: r => {
                this.ocupado.set(false);
                this.aplicar(r.avance);
                this.aviso.set(r.mensaje);
            },
            error: (e: ErrorApi) => {
                this.ocupado.set(false);
                this.mostrarSiNoLoMuestraElInterceptor(e);
            },
        });
    }

    /** % de un renglón ya guardado (lo calcula el micro); un renglón nuevo o cambiado espera a guardar. */
    protected pctFila(i: number): string {
        const c = this.calculo();
        return !this.isSucio() && c && c.filas[i] ? `${c.filas[i].por_ejecucion}%` : '—';
    }

    protected pendientesFila(i: number): string {
        const c = this.calculo();
        return !this.isSucio() && c && c.filas[i] ? String(c.filas[i].num_pendientes) : '—';
    }

    protected avanceActividad(i: number): number | null {
        const c = this.calculo();
        return !this.isSucio() && c && c.actividades[i] !== undefined ? c.actividades[i] : null;
    }

    private cambiarEn<T extends Lista>(lista: T, i: number, cambio: Partial<AvanceForm[T][number]>): void {
        this.form.update(f => {
            if (!f) return f;
            const copia = [...f[lista]] as AvanceForm[T][number][];
            copia[i] = { ...copia[i], ...cambio };
            return { ...f, [lista]: copia };
        });
        this.isSucio.set(true);
    }

    /** 400, 403, 500 y 503 ya los muestra el interceptor en un modal con el mensaje del micro. */
    private mostrarSiNoLoMuestraElInterceptor(e: ErrorApi): void {
        if (![400, 403, 500, 503].includes(e.httpStatus ?? e.code)) this.error.set(e.message);
    }

    private aplicar(a: AvanceApi): void {
        this.form.set(aFormulario(a));
        this.calculo.set(a.calculo ?? null);
        this.isEditable.set(!!a.ind_editable && this.isOperativo);
        this.isCapturado.set(!!a.ind_capturado);
        this.tfsTareas.set(tareasTfs(a));
        this.tfsCasos.set(casosTfs(a));
        this.estados.set(a.estados_tarea ?? []);
        this.sugerencias.set(a.sugerencias_tareas ?? []);
        this.frasesObservacion.set(a.frases?.observacion ?? []);
        this.frasesNota.set(a.frases?.nota ?? []);
        this.obsActiva.set(null);
        this.isSucio.set(false);
    }
}
