import { DatePipe } from '@angular/common';
import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DomSanitizer, SafeHtml } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { ModalDialogModel, TIPO_MODAL } from '../../../shared/components/modal-dialog/modal-dialog.model';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { Paginador } from '../../../shared/components/paginador/paginador';
import { ROL } from '../../../shared/constants/roles';
import { RUTA, rutaCorreo } from '../../../shared/constants/rutas';
import { CopiaJefeTarjeta } from './componentes/copia-jefe/copia-jefe';
import { SincronizacionTfsTarjeta } from './componentes/sincronizacion-tfs/sincronizacion-tfs';
import { EquipoApiService } from './equipo-api.service';
import { ALERTA, Evaluacion, FiltroIncidencias, FiltrosIncidencia, Incidencia, Opinion, ProyectoEquipo, ResumenEquipo, Semana, VistaResumenJefe } from './equipo.model';

/** 0 = lunes, como sicet_dia_envio y resumen_dias. */
export const DIAS_SEMANA = ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo'];

const TAMANO_INCIDENCIAS = 20;
const TAMANO_EVALUACIONES = 10;
/** Clave con la que esta pantalla se identifica en sicet_evaluacion (patrón ^[a-z0-9_-]+$ del micro). */
export const PANTALLA_EQUIPO = 'equipo';

const FUENTE: Record<string, string> = { hu: 'HU cerradas', cp: 'Casos diseñados', tareas: 'Tareas concluidas' };

/**
 * Tablero del equipo (mssice-equipo). El jefe ve a todo el equipo; el operativo ve lo suyo con los mismos cálculos,
 * porque el micro filtra por el token. Los errores 400, 403, 500 y 503 los muestra el interceptor; aquí solo los demás.
 */
@Component({
    selector: 'app-equipo',
    imports: [DatePipe, RouterLink, Paginador, CopiaJefeTarjeta, SincronizacionTfsTarjeta],
    templateUrl: './equipo.html',
    styleUrl: './equipo.css',
})
export class Equipo implements OnInit {

    private readonly equipoApi = inject(EquipoApiService);
    private readonly sesion = inject(SesionService);
    private readonly modal = inject(ModalDialogService);
    private readonly sanitizer = inject(DomSanitizer);

    protected readonly isJefe = this.sesion.tieneRol(ROL.JEFE);
    protected readonly ALERTA = ALERTA;
    protected readonly tamanoIncidencias = TAMANO_INCIDENCIAS;
    protected readonly tamanoEvaluaciones = TAMANO_EVALUACIONES;
    protected readonly rutaCorreo = rutaCorreo;
    protected readonly rutaConexion = ['/', RUTA.PRIVADO.RAIZ, RUTA.PRIVADO.MI_CONEXION];
    protected readonly estadoConexion: Record<string, string> = { rechazada: 'rechazada', sin_capturar: 'sin capturar', vencida: 'por actualizar' };

    protected readonly resumen = signal<ResumenEquipo | null>(null);
    protected readonly error = signal<string | null>(null);
    protected readonly cargando = signal(false);

    protected readonly incidencias = signal<Incidencia[]>([]);
    protected readonly totalIncidencias = signal(0);
    protected readonly paginaIncidencias = signal(0);
    protected readonly filtros = signal<FiltrosIncidencia>({ severidades: [], estados: [], asignados: [] });
    protected readonly filtro = signal<FiltroIncidencias>({});

    protected readonly proyectoTendencia = signal<ProyectoEquipo | null>(null);
    protected readonly semanas = signal<Semana[]>([]);
    protected readonly errorTendencia = signal<string | null>(null);

    protected readonly opinion = signal<Opinion | null>(null);
    protected readonly comentario = signal('');
    protected readonly avisoOpinion = signal<string | null>(null);
    protected readonly enviandoOpinion = signal(false);
    protected readonly evaluaciones = signal<Evaluacion[]>([]);
    protected readonly totalEvaluaciones = signal(0);
    protected readonly paginaEvaluaciones = signal(0);

    protected readonly resumenJefe = signal<VistaResumenJefe | null>(null);
    protected readonly avisoResumen = signal<string | null>(null);
    protected readonly enviandoResumen = signal(false);
    protected readonly DIAS_SEMANA = DIAS_SEMANA;
    protected readonly configurando = signal(false);
    protected readonly guardandoConfiguracion = signal(false);
    protected readonly cfgActivo = signal(false);
    protected readonly cfgDias = signal<number[]>([]);
    protected readonly cfgHora = signal('19:00');
    protected readonly cfgPara = signal('');
    protected readonly configuracionValida = computed(() => this.cfgDias().length > 0 && /^([01]\d|2[0-3]):[0-5]\d$/.test(this.cfgHora()));
    protected readonly puedeEnviarResumen = computed(() => {
        const v = this.resumenJefe();
        return !!v && v.ind_smtp_habilitado && v.ref_para.length > 0 && v.num_proyectos_activos > 0 && !this.enviandoResumen();
    });
    /**
     * El resumen trae estilos en línea (RN-23) y el sanitizador de Angular los quitaría. Se confía en él solo dentro de un
     * iframe con `sandbox` vacío, como la vista previa del correo de estatus: sin scripts y con origen opaco.
     */
    protected readonly htmlResumen = computed<SafeHtml | null>(() => {
        const v = this.resumenJefe();
        return v ? this.sanitizer.bypassSecurityTrustHtml(v.des_html) : null;
    });

    protected readonly totalAlertas = computed(() => {
        const r = this.resumen();
        return r ? r.alertas.por_enviar.length + r.alertas.sin_cambios.length + (r.alertas.conexion?.length ?? 0) + (r.alertas.no_salieron?.length ?? 0) : 0;
    });
    protected readonly hayFiltro = computed(() => Object.values(this.filtro()).some(v => v !== undefined && v !== ''));

    ngOnInit(): void {
        this.cargarResumen();
        this.cargarIncidencias();
        this.equipoApi.filtrosIncidencias().subscribe({
            next: f => this.filtros.set(f),
            error: (e: ErrorApi) => this.mostrarSiNoLoMuestraElInterceptor(e),
        });
        if (this.isJefe) {
            this.cargarEvaluaciones();
            this.cargarResumenJefe();
        }
    }

    protected cargarResumen(): void {
        this.cargando.set(true);
        this.equipoApi.resumen().subscribe({
            next: r => {
                this.resumen.set(r);
                this.cargando.set(false);
            },
            error: (e: ErrorApi) => {
                this.cargando.set(false);
                this.mostrarSiNoLoMuestraElInterceptor(e);
            },
        });
    }

    protected fuente(cve: string): string {
        return FUENTE[cve] ?? cve;
    }

    protected etiquetaAlerta(cve: string | null): string {
        return cve === ALERTA.POR_ENVIAR ? 'Por enviar sin cambios' : cve === ALERTA.SIN_CAMBIOS ? 'Enviado sin cambios' : '';
    }

    /** Un `<select>` vacío quita el filtro; el número de proyecto llega como texto. */
    protected filtrar(campo: keyof FiltroIncidencias, valor: string): void {
        const limpio = valor === '' ? undefined : campo === 'idProyecto' ? Number(valor) : valor;
        this.filtro.update(f => ({ ...f, [campo]: limpio }));
        this.paginaIncidencias.set(0);
        this.cargarIncidencias();
    }

    protected limpiarFiltros(): void {
        this.filtro.set({});
        this.paginaIncidencias.set(0);
        this.cargarIncidencias();
    }

    protected cambiarPaginaIncidencias(pagina: number): void {
        this.paginaIncidencias.set(pagina);
        this.cargarIncidencias();
    }

    protected verTendencia(p: ProyectoEquipo): void {
        this.proyectoTendencia.set(p);
        this.semanas.set([]);
        this.errorTendencia.set(null);
        this.equipoApi.semanas(p.id_proyecto).subscribe({
            next: s => this.semanas.set(s),
            error: (e: ErrorApi) => {
                if (![400, 403, 500, 503].includes(e.httpStatus ?? e.code)) this.errorTendencia.set(e.message);
            },
        });
    }

    /** Ancho de la barra de avance, de 0 a 100. */
    protected ancho(porcentaje: number | null | undefined): number {
        return Math.max(0, Math.min(100, Number(porcentaje ?? 0)));
    }

    protected opinar(): void {
        const o = this.opinion();
        if (!o) return;
        this.enviandoOpinion.set(true);
        this.avisoOpinion.set(null);
        this.equipoApi.opinar(PANTALLA_EQUIPO, o, this.comentario()).subscribe({
            next: mensaje => {
                this.enviandoOpinion.set(false);
                this.avisoOpinion.set(mensaje);
                this.opinion.set(null);
                this.comentario.set('');
                if (this.isJefe) {
                    this.paginaEvaluaciones.set(0);
                    this.cargarEvaluaciones();
                }
            },
            error: (e: ErrorApi) => {
                this.enviandoOpinion.set(false);
                this.mostrarSiNoLoMuestraElInterceptor(e);
            },
        });
    }

    protected cambiarPaginaEvaluaciones(pagina: number): void {
        this.paginaEvaluaciones.set(pagina);
        this.cargarEvaluaciones();
    }

    /** Abre el formulario con lo que está guardado. */
    protected abrirConfiguracion(): void {
        const v = this.resumenJefe();
        if (!v) return;
        this.cfgActivo.set(v.ind_resumen_activo);
        this.cfgDias.set([...v.num_dias]);
        this.cfgHora.set(v.ref_hora);
        this.cfgPara.set(v.ref_para_configurado ?? '');
        this.avisoResumen.set(null);
        this.configurando.set(true);
    }

    protected alternarDia(dia: number, marcado: boolean): void {
        this.cfgDias.update(d => (marcado ? [...d.filter(x => x !== dia), dia].sort((a, b) => a - b) : d.filter(x => x !== dia)));
    }

    protected guardarConfiguracion(): void {
        if (!this.configuracionValida()) return;
        this.guardandoConfiguracion.set(true);
        this.equipoApi.configurarResumenJefe({
            ind_activo: this.cfgActivo(), num_dias: this.cfgDias(), ref_hora: this.cfgHora(), ref_para: this.cfgPara().trim() || null,
        }).subscribe({
            next: mensaje => {
                this.guardandoConfiguracion.set(false);
                this.configurando.set(false);
                this.avisoResumen.set(mensaje);
                this.cargarResumenJefe();
            },
            error: (e: ErrorApi) => {
                this.guardandoConfiguracion.set(false);
                this.mostrarSiNoLoMuestraElInterceptor(e);
            },
        });
    }

    /** Una aprobación vale para un envío (regla 14): la confirmación nombra el asunto y a quién va. */
    protected confirmarResumen(): void {
        const v = this.resumenJefe();
        if (!v || !this.puedeEnviarResumen()) return;
        this.modal.showDialog(new ModalDialogModel({
            tipoModal: TIPO_MODAL.CONFIRMACION,
            titulo: 'Enviar el resumen del equipo',
            mensajeModel: { mensaje: `Se enviará «${v.des_asunto}» a ${v.ref_para.join(', ')}. ¿Lo envío?` },
            textoAceptar: 'Enviar',
        }), (confirmado: boolean) => {
            // showDialog reemplaza funcionConfirmar del modelo: la acción va en este callback.
            if (confirmado) this.enviarResumen();
        });
    }

    private enviarResumen(): void {
        this.avisoResumen.set(null);
        this.enviandoResumen.set(true);
        this.equipoApi.enviarResumenJefe().subscribe({
            next: mensaje => {
                this.enviandoResumen.set(false);
                this.avisoResumen.set(mensaje);
                this.cargarResumenJefe();
            },
            error: (e: ErrorApi) => {
                this.enviandoResumen.set(false);
                this.mostrarSiNoLoMuestraElInterceptor(e);
            },
        });
    }

    protected cargarResumenJefe(): void {
        this.equipoApi.resumenJefe().subscribe({
            next: v => this.resumenJefe.set(v),
            error: (e: ErrorApi) => this.mostrarSiNoLoMuestraElInterceptor(e),
        });
    }

    private cargarIncidencias(): void {
        this.equipoApi.incidencias(this.filtro(), this.paginaIncidencias(), TAMANO_INCIDENCIAS).subscribe({
            next: p => {
                this.incidencias.set(p.content);
                this.totalIncidencias.set(p.totalElements);
            },
            error: (e: ErrorApi) => {
                this.incidencias.set([]);
                this.totalIncidencias.set(0);
                this.mostrarSiNoLoMuestraElInterceptor(e);
            },
        });
    }

    private cargarEvaluaciones(): void {
        this.equipoApi.evaluaciones(PANTALLA_EQUIPO, this.paginaEvaluaciones(), TAMANO_EVALUACIONES).subscribe({
            next: p => {
                this.evaluaciones.set(p.content);
                this.totalEvaluaciones.set(p.totalElements);
            },
            error: (e: ErrorApi) => this.mostrarSiNoLoMuestraElInterceptor(e),
        });
    }

    /** El interceptor ya muestra 400, 403, 500 y 503 en un modal con el mensaje del back; no se duplica. */
    private mostrarSiNoLoMuestraElInterceptor(e: ErrorApi): void {
        if (![400, 403, 500, 503].includes(e.httpStatus ?? e.code))
            this.error.set(e.message);
    }
}
