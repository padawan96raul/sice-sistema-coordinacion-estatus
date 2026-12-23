import { DatePipe } from '@angular/common';
import { Component, computed, ElementRef, inject, OnInit, signal, viewChild } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { Paginador } from '../../../shared/components/paginador/paginador';
import { CapturasTfs } from './componentes/capturas-tfs/capturas-tfs';
import { ROL } from '../../../shared/constants/roles';
import { RUTA } from '../../../shared/constants/rutas';
import { FuenteImportacion, TfsApiService } from './tfs-api.service';
import { ItemTfs, ResultadoCarga, ResumenTfs, TipoItemTfs, TIPOS_TFS } from './tfs.model';

const TAMANO_PAGINA = 50;
/** Solo se valida la forma; el micro decide si el host esta permitido (TFS_HOSTS_PERMITIDOS). */
const URL_HTTP = /^https?:\/\/\S+$/i;

/** Nombre de cada campo de SICE en el resultado de una importacion. */
const CAMPOS: Record<string, string> = {
    tfs_id: 'ID', titulo: 'Título', tipo: 'Tipo', estado: 'Estado', asignado: 'Asignado a', severidad: 'Severidad',
    prioridad: 'Prioridad', area: 'Área', etiquetas: 'Etiquetas', iteracion: 'Iteración', creado: 'Creado', modificado: 'Modificado', url: 'Enlace',
};

/**
 * Datos de TFS de un proyecto: resumen por tipo, configuracion de la consulta, sincronizacion, importacion de archivos
 * y los elementos cargados. Escribe solo el operativo dueño; el jefe lo ve en lectura (CodigoRol de mssice-tfs).
 * Los errores 400, 403, 500 y 503 los muestra el interceptor con el mensaje del back; aqui solo se pintan los demas.
 */
import { CONTRASENA_RECHAZADA } from '../mi-conexion/mi-conexion.model';
import { MiConexionService } from '../mi-conexion/mi-conexion.service';

@Component({
    selector: 'app-tfs',
    imports: [ReactiveFormsModule, RouterLink, DatePipe, Paginador, CapturasTfs],
    templateUrl: './tfs.html',
    styleUrl: './tfs.css',
})
export class Tfs implements OnInit {
    private readonly conexion = inject(MiConexionService);

    private readonly tfsApi = inject(TfsApiService);
    private readonly sesion = inject(SesionService);
    private readonly ruta = inject(ActivatedRoute);

    protected readonly tipos = TIPOS_TFS;
    protected readonly tamanoPagina = TAMANO_PAGINA;
    protected readonly rutaProyectos = ['/', RUTA.PRIVADO.RAIZ, RUTA.PRIVADO.PROYECTOS];

    /** El jefe solo lee. Un operativo que llega aqui es el dueño: con otro proyecto el micro responde 404. */
    protected readonly isOperativo = this.sesion.tieneRol(ROL.OPERATIVO);

    protected readonly idProyecto = Number(this.ruta.snapshot.paramMap.get('idProyecto'));

    protected readonly resumen = signal<ResumenTfs | null>(null);
    protected readonly cargando = signal(false);
    protected readonly error = signal<string | null>(null);
    protected readonly aviso = signal<string | null>(null);

    protected readonly tipoElementos = signal<TipoItemTfs>('hallazgo');
    protected readonly elementos = signal<ItemTfs[]>([]);
    protected readonly totalElementos = signal(0);
    protected readonly pagina = signal(0);
    protected readonly cargandoElementos = signal(false);

    protected readonly editandoConfiguracion = signal(false);
    protected readonly guardandoConfiguracion = signal(false);
    protected readonly sincronizando = signal(false);

    protected readonly modoImportacion = signal<'archivo' | 'texto'>('archivo');
    protected readonly archivo = signal<File | null>(null);
    protected readonly importando = signal(false);
    protected readonly intentoImportar = signal(false);
    protected readonly resultado = signal<ResultadoCarga | null>(null);
    private readonly entradaArchivo = viewChild<ElementRef<HTMLInputElement>>('entradaArchivo');

    protected readonly puedeSincronizar = computed(() => {
        const r = this.resumen();
        return !!r && r.isTfsHabilitado && !!r.consultaUrl && !this.sincronizando();
    });
    protected readonly nombreTipoElementos = computed(() => TIPOS_TFS.find(t => t.cve === this.tipoElementos())?.nombre ?? '');
    protected readonly totalCargados = computed(() => (this.resumen()?.conteos ?? []).reduce((suma, c) => suma + c.numElementos, 0));

    protected readonly configuracion = new FormGroup({
        consultaUrl: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(1000), Validators.pattern(URL_HTTP)] }),
        enlaceTfs: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(1000), Validators.pattern(URL_HTTP)] }),
    });

    protected readonly importacion = new FormGroup({
        tipo: new FormControl<TipoItemTfs>('hallazgo', { nonNullable: true }),
        texto: new FormControl('', { nonNullable: true }),
    });

    ngOnInit(): void {
        if (!Number.isInteger(this.idProyecto) || this.idProyecto <= 0) {
            this.error.set('El proyecto no es válido.');
            return;
        }
        this.cargarResumen();
        this.cargarElementos();
    }

    protected cargarResumen(): void {
        this.cargando.set(true);
        this.tfsApi.resumen(this.idProyecto).subscribe({
            next: r => {
                this.resumen.set(r);
                this.cargando.set(false);
            },
            error: (e: ErrorApi) => {
                this.cargando.set(false);
                this.error.set(e.message);
            },
        });
    }

    protected cambiarTipo(tipo: string): void {
        this.tipoElementos.set(tipo as TipoItemTfs);
        this.pagina.set(0);
        this.cargarElementos();
    }

    protected cambiarPagina(pagina: number): void {
        this.pagina.set(pagina);
        this.cargarElementos();
    }

    protected editarConfiguracion(): void {
        const r = this.resumen();
        this.configuracion.reset({ consultaUrl: r?.consultaUrl ?? '', enlaceTfs: r?.enlaceTfs ?? '' });
        this.aviso.set(null);
        this.editandoConfiguracion.set(true);
    }

    protected cancelarConfiguracion(): void {
        this.editandoConfiguracion.set(false);
    }

    protected guardarConfiguracion(): void {
        this.configuracion.markAllAsTouched();
        if (this.configuracion.invalid) return;
        const { consultaUrl, enlaceTfs } = this.configuracion.getRawValue();
        this.guardandoConfiguracion.set(true);
        this.tfsApi.configurar(this.idProyecto, consultaUrl, enlaceTfs).subscribe({
            next: r => {
                this.resumen.set(r);
                this.guardandoConfiguracion.set(false);
                this.editandoConfiguracion.set(false);
                this.aviso.set('Se guardó la configuración de TFS.');
            },
            error: (e: ErrorApi) => {
                this.guardandoConfiguracion.set(false);
                this.mostrarSiNoLoMuestraElInterceptor(e);
            },
        });
    }

    protected sincronizar(): void {
        if (!this.puedeSincronizar()) return;
        this.limpiarMensajes();
        this.sincronizando.set(true);
        this.tfsApi.sincronizar(this.idProyecto).subscribe({
            next: carga => {
                this.sincronizando.set(false);
                this.aviso.set(carga.mensaje);
                this.resultado.set(carga.resultado);
                this.despuesDeCargar(carga.resultado?.cveTipo ?? 'hallazgo');
            },
            error: (e: ErrorApi) => {
                this.sincronizando.set(false);
                this.mostrarSiNoLoMuestraElInterceptor(e);
                // TFS o el correo rechazaron la contraseña del Instituto: el aviso del layout se pinta sin esperar a navegar.
                if (e.errorCode === CONTRASENA_RECHAZADA) this.conexion.consultar().subscribe({ error: () => undefined });
                // El micro guarda el error de la sincronizacion: el resumen lo muestra con su fecha.
                this.cargarResumen();
            },
        });
    }

    protected cambiarModo(modo: 'archivo' | 'texto'): void {
        this.modoImportacion.set(modo);
        this.intentoImportar.set(false);
    }

    protected elegirArchivo(evento: Event): void {
        const entrada = evento.target as HTMLInputElement;
        this.archivo.set(entrada.files?.item(0) ?? null);
    }

    protected faltaFuente(): boolean {
        return this.modoImportacion() === 'archivo' ? !this.archivo() : !this.importacion.controls.texto.value.trim();
    }

    protected importar(): void {
        this.intentoImportar.set(true);
        if (this.faltaFuente()) return;
        const { tipo, texto } = this.importacion.getRawValue();
        const archivo = this.archivo();
        const fuente: FuenteImportacion = this.modoImportacion() === 'archivo' && archivo ? { archivo } : { texto };

        this.limpiarMensajes();
        this.importando.set(true);
        this.tfsApi.importar(this.idProyecto, tipo, fuente).subscribe({
            next: carga => {
                this.importando.set(false);
                this.intentoImportar.set(false);
                this.aviso.set(carga.mensaje);
                this.resultado.set(carga.resultado);
                this.importacion.controls.texto.reset('');
                this.archivo.set(null);
                // El input de archivo no se enlaza a una señal: se limpia a mano para no aparentar un archivo pendiente.
                const entrada = this.entradaArchivo()?.nativeElement;
                if (entrada) entrada.value = '';
                this.despuesDeCargar(tipo);
            },
            error: (e: ErrorApi) => {
                this.importando.set(false);
                this.mostrarSiNoLoMuestraElInterceptor(e);
            },
        });
    }

    protected nombreCampo(campo: string): string {
        return CAMPOS[campo] ?? campo;
    }

    protected invalido(control: 'consultaUrl' | 'enlaceTfs'): boolean {
        const c = this.configuracion.controls[control];
        return c.invalid && c.touched;
    }

    private cargarElementos(): void {
        this.cargandoElementos.set(true);
        this.tfsApi.elementos(this.idProyecto, this.tipoElementos(), this.pagina(), TAMANO_PAGINA).subscribe({
            next: p => {
                this.elementos.set(p.content);
                this.totalElementos.set(p.totalElements);
                this.cargandoElementos.set(false);
            },
            error: (e: ErrorApi) => {
                this.elementos.set([]);
                this.totalElementos.set(0);
                this.cargandoElementos.set(false);
                this.mostrarSiNoLoMuestraElInterceptor(e);
            },
        });
    }

    /** Tras una carga se ven los conteos nuevos y la lista del tipo que se cargo. */
    private despuesDeCargar(tipo: TipoItemTfs): void {
        this.cargarResumen();
        this.tipoElementos.set(tipo);
        this.pagina.set(0);
        this.cargarElementos();
    }

    private limpiarMensajes(): void {
        this.aviso.set(null);
        this.error.set(null);
        this.resultado.set(null);
    }

    /** El interceptor ya muestra 400, 403, 500 y 503 en un modal con el mensaje del back; no se duplica. */
    private mostrarSiNoLoMuestraElInterceptor(e: ErrorApi): void {
        if (![400, 403, 500, 503].includes(e.httpStatus ?? e.code))
            this.error.set(e.message);
    }
}
