import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormArray, FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { ModalDialogModel, TIPO_MODAL } from '../../../shared/components/modal-dialog/modal-dialog.model';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { Paginador } from '../../../shared/components/paginador/paginador';
import { ROL } from '../../../shared/constants/roles';
import { rutaAvance, rutaCorreo, rutaTfs } from '../../../shared/constants/rutas';
import { AGRUPACIONES, Destinatario, DIAS_SEMANA, diasLegibles, Integrante, Proyecto, SALUDOS, SolicitudProyecto, TipoDestinatario } from './proyecto.model';
import { ProyectosApiService } from './proyectos-api.service';
import { PlantillaApi, TEXTOS_POR_OMISION, VARIABLES_CORREO } from '../plantillas/plantilla.model';
import { PlantillasApiService } from '../plantillas/plantillas-api.service';

const TAMANO_PAGINA = 20;
const HORA = /^([01]\d|2[0-3]):[0-5]\d$/;

/**
 * Proyectos de SICE: el operativo ve y edita los suyos; el jefe ve los de todos sin editar (CodigoRol del micro).
 * Los errores 400, 403 y 500 los muestra el interceptor con el mensaje del back; aqui solo se pintan los que el no cubre.
 */
@Component({
    selector: 'app-proyectos',
    imports: [ReactiveFormsModule, RouterLink, Paginador],
    templateUrl: './proyectos.html',
    styleUrl: './proyectos.css',
})
export class Proyectos implements OnInit {

    private readonly proyectosApi = inject(ProyectosApiService);
    private readonly sesion = inject(SesionService);
    private readonly modal = inject(ModalDialogService);
    private readonly plantillasApi = inject(PlantillasApiService);

    protected readonly saludos = SALUDOS;
    protected readonly agrupaciones = AGRUPACIONES;
    protected readonly diasSemana = DIAS_SEMANA;
    protected readonly diasLegibles = diasLegibles;
    protected readonly variables = VARIABLES_CORREO;
    protected readonly plantillas = signal<PlantillaApi[]>([]);
    protected readonly tamanoPagina = TAMANO_PAGINA;
    protected readonly rutaTfs = rutaTfs;
    protected readonly rutaCorreo = rutaCorreo;
    protected readonly rutaAvance = rutaAvance;

    /** El rol no cambia durante la sesion; el back lo vuelve a validar en cada escritura. */
    protected readonly isOperativo = this.sesion.tieneRol(ROL.OPERATIVO);
    protected readonly isJefe = this.sesion.tieneRol(ROL.JEFE);

    protected readonly proyectos = signal<Proyecto[]>([]);
    protected readonly totalElementos = signal(0);
    protected readonly pagina = signal(0);
    protected readonly busqueda = signal('');
    protected readonly cargando = signal(false);
    protected readonly error = signal<string | null>(null);
    protected readonly aviso = signal<string | null>(null);

    /** null: sin formulario; 'nuevo': alta; numero: edicion de ese proyecto. */
    protected readonly editando = signal<number | 'nuevo' | null>(null);
    protected readonly guardando = signal(false);
    protected readonly intentoGuardar = signal(false);

    /** Días marcados en el formulario. Jueves por omisión, como la 4.13. */
    protected readonly diasElegidos = signal<string[]>(['3']);
    /** Equipo que se puede poner en copia y los correos marcados. */
    protected readonly equipo = signal<Integrante[]>([]);
    protected readonly copiaElegida = signal<string[]>([]);
    /** Equipo del servidor más los integrantes guardados que ya no tienen cuenta, para no perderlos al editar. */
    protected readonly opcionesCopia = computed(() => {
        const vistos = new Set(this.equipo().map(i => i.correo));
        return [...this.equipo(), ...this.integrantesGuardados().filter(i => !vistos.has(i.correo))];
    });
    private readonly integrantesGuardados = signal<Integrante[]>([]);
    protected readonly sinDias = computed(() => this.diasElegidos().length === 0);

    protected readonly hayProyectos = computed(() => this.proyectos().length > 0);
    protected readonly pausados = computed(() => this.proyectos().filter(p => p.isPausado).length);
    protected readonly tituloFormulario = computed(() => (this.editando() === 'nuevo' ? 'Nuevo proyecto' : 'Editar proyecto'));

    protected readonly formulario = new FormGroup({
        nombre: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(200)] }),
        nombreDestinatario: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(150)] }),
        asunto: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(300)] }),
        cveSaludo: new FormControl('auto', { nonNullable: true }),
        intro: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(4000)] }),
        cierre: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(2000)] }),
        horaEnvio: new FormControl('18:00', { nonNullable: true, validators: [Validators.required, Validators.pattern(HORA)] }),
        cveAgrupacionCaso: new FormControl('area', { nonNullable: true }),
        destinatarios: new FormArray<FormGroup>([]),
    });

    protected get destinatarios(): FormArray<FormGroup> {
        return this.formulario.controls.destinatarios;
    }

    ngOnInit(): void {
        this.cargar();
    }

    protected cargar(): void {
        this.cargando.set(true);
        this.error.set(null);
        this.proyectosApi.listar(this.busqueda(), this.pagina(), TAMANO_PAGINA).subscribe({
            next: p => {
                this.proyectos.set(p.content);
                this.totalElementos.set(p.totalElements);
                this.cargando.set(false);
            },
            error: (e: ErrorApi) => {
                this.error.set(e.message);
                this.proyectos.set([]);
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

    protected nuevo(): void {
        this.aviso.set(null);
        this.llenarFormulario(null);
        this.editando.set('nuevo');
        // Como la 4.13: el equipo va en copia de entrada; quien no deba recibirlo se desmarca.
        this.cargarEquipo(true);
        this.cargarPlantillas();
    }

    /** Copia asunto, saludo, introducción y cierre de la plantilla; lo vacío en la plantilla no borra lo del proyecto. */
    protected aplicarPlantilla(id: string): void {
        const p = this.plantillas().find(x => String(x.id_plantilla_correo) === id);
        if (!p) return;
        const f = this.formulario.controls;
        if (p.des_asunto) f.asunto.setValue(p.des_asunto);
        if (p.cve_saludo) f.cveSaludo.setValue(p.cve_saludo);
        if (p.des_intro) f.intro.setValue(p.des_intro);
        if (p.des_cierre) f.cierre.setValue(p.des_cierre);
        this.aviso.set(`Se llenaron los textos con la plantilla «${p.nom_plantilla}». Revísalos y guarda.`);
    }

    protected alternarDia(cve: string, marcado: boolean): void {
        this.diasElegidos.update(d => (marcado ? [...new Set([...d, cve])] : d.filter(x => x !== cve)));
    }

    protected alternarCopia(correo: string, marcado: boolean): void {
        this.copiaElegida.update(c => (marcado ? [...new Set([...c, correo])] : c.filter(x => x !== correo)));
    }

    protected todoElEquipo(marcar: boolean): void {
        this.copiaElegida.set(marcar ? this.opcionesCopia().map(i => i.correo) : []);
    }

    protected editar(proyecto: Proyecto): void {
        this.aviso.set(null);
        this.proyectosApi.obtener(proyecto.idProyecto).subscribe({
            next: detalle => {
                this.llenarFormulario(detalle);
                this.editando.set(detalle.idProyecto);
                this.cargarEquipo(false);
                this.cargarPlantillas();
            },
            error: (e: ErrorApi) => this.error.set(e.message),
        });
    }

    protected cancelar(): void {
        this.editando.set(null);
    }

    protected agregarDestinatario(tipo: TipoDestinatario = 'para', d?: Destinatario): void {
        this.destinatarios.push(new FormGroup({
            tipo: new FormControl<TipoDestinatario>(d?.tipo ?? tipo, { nonNullable: true }),
            nombre: new FormControl(d?.nombre ?? '', { nonNullable: true, validators: [Validators.maxLength(150)] }),
            correo: new FormControl(d?.correo ?? '', { nonNullable: true, validators: [Validators.required, Validators.email, Validators.maxLength(254)] }),
        }));
    }

    protected quitarDestinatario(indice: number): void {
        this.destinatarios.removeAt(indice);
    }

    protected guardar(): void {
        this.intentoGuardar.set(true);
        this.formulario.markAllAsTouched();
        if (this.formulario.invalid || this.destinatarios.length === 0 || this.sinDias())
            return;

        const objetivo = this.editando();
        const elegidos = new Set(this.copiaElegida());
        const solicitud: SolicitudProyecto = {
            ...(this.formulario.getRawValue() as Omit<SolicitudProyecto, 'diasEnvio' | 'integrantes'>),
            diasEnvio: [...this.diasElegidos()].sort(),
            integrantes: this.opcionesCopia().filter(i => elegidos.has(i.correo)),
        };
        const peticion = objetivo === 'nuevo' || objetivo === null
            ? this.proyectosApi.registrar(solicitud)
            : this.proyectosApi.actualizar(objetivo, solicitud);

        this.guardando.set(true);
        peticion.subscribe({
            next: p => {
                this.guardando.set(false);
                this.editando.set(null);
                this.aviso.set(objetivo === 'nuevo' ? `Se registró «${p.nombre}».` : `Se guardaron los cambios de «${p.nombre}».`);
                this.cargar();
            },
            error: (e: ErrorApi) => {
                this.guardando.set(false);
                this.mostrarSiNoLoMuestraElInterceptor(e);
            },
        });
    }

    protected cambiarPausa(proyecto: Proyecto): void {
        this.proyectosApi.cambiarPausa(proyecto.idProyecto, !proyecto.isPausado).subscribe({
            next: p => {
                this.aviso.set(p.isPausado ? `«${p.nombre}» quedó en pausa: no se enviará su correo.` : `«${p.nombre}» se reanudó.`);
                this.cargar();
            },
            error: (e: ErrorApi) => this.mostrarSiNoLoMuestraElInterceptor(e),
        });
    }

    protected confirmarBaja(proyecto: Proyecto): void {
        this.modal.showDialog(new ModalDialogModel({
            tipoModal: TIPO_MODAL.CONFIRMACION,
            titulo: 'Dar de baja el proyecto',
            mensajeModel: { mensaje: `«${proyecto.nombre}» dejará de aparecer y de enviarse. ¿Lo das de baja?` },
            textoAceptar: 'Dar de baja',
        }), (confirmado: boolean) => {
            // showDialog reemplaza funcionConfirmar del modelo: la acción va en este callback.
            if (confirmado) this.darDeBaja(proyecto);
        });
    }

    protected invalido(control: string): boolean {
        const c = this.formulario.get(control);
        return !!c && c.invalid && (c.touched || this.intentoGuardar());
    }

    private darDeBaja(proyecto: Proyecto): void {
        this.proyectosApi.darDeBaja(proyecto.idProyecto).subscribe({
            next: () => {
                this.aviso.set(`«${proyecto.nombre}» se dio de baja.`);
                this.cargar();
            },
            error: (e: ErrorApi) => this.mostrarSiNoLoMuestraElInterceptor(e),
        });
    }

    private llenarFormulario(p: Proyecto | null): void {
        this.intentoGuardar.set(false);
        this.formulario.reset({
            nombre: p?.nombre ?? '',
            nombreDestinatario: p?.nombreDestinatario ?? '',
            // Proyecto nuevo: los textos de la 4.13, con sus variables.
            asunto: p ? (p.asunto ?? '') : TEXTOS_POR_OMISION.asunto,
            cveSaludo: p?.cveSaludo ?? 'auto',
            intro: p ? (p.intro ?? '') : TEXTOS_POR_OMISION.intro,
            cierre: p ? (p.cierre ?? '') : TEXTOS_POR_OMISION.cierre,
            horaEnvio: p?.horaEnvio ?? '18:00',
            cveAgrupacionCaso: p?.cveAgrupacionCaso ?? 'area',
        });
        this.diasElegidos.set(p ? [...p.diasEnvio] : ['3']);
        this.integrantesGuardados.set(p ? [...p.integrantes] : []);
        this.copiaElegida.set(p ? p.integrantes.map(i => i.correo) : []);
        this.destinatarios.clear();
        if (p && p.destinatarios.length)
            p.destinatarios.forEach(d => this.agregarDestinatario(d.tipo, d));
        else
            this.agregarDestinatario('para');
    }

    private cargarPlantillas(): void {
        this.plantillasApi.listar().subscribe({ next: l => this.plantillas.set(l), error: () => this.plantillas.set([]) });
    }

    private cargarEquipo(marcarTodos: boolean): void {
        this.proyectosApi.equipo().subscribe({
            next: equipo => {
                this.equipo.set(equipo);
                if (marcarTodos) this.copiaElegida.set(equipo.map(i => i.correo));
            },
            // Sin el equipo el proyecto se puede guardar igual; los integrantes ya guardados se siguen viendo.
            error: () => this.equipo.set([]),
        });
    }

    /** El interceptor ya muestra 400, 403, 500 y 503 en un modal con el mensaje del back; no se duplica. */
    private mostrarSiNoLoMuestraElInterceptor(e: ErrorApi): void {
        if (![400, 403, 500, 503].includes(e.httpStatus ?? e.code))
            this.error.set(e.message);
    }
}
