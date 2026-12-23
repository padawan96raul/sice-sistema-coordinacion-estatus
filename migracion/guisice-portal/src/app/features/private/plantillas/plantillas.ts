import { Component, inject, OnInit, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { ModalDialogModel, TIPO_MODAL } from '../../../shared/components/modal-dialog/modal-dialog.model';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { SALUDOS } from '../proyectos/proyecto.model';
import { PlantillaApi, TEXTOS_POR_OMISION, VARIABLES_CORREO } from './plantilla.model';
import { PlantillasApiService } from './plantillas-api.service';

/** El jefe administra las plantillas que el equipo aplica a sus proyectos. El micro exige el rol otra vez. */
@Component({
    selector: 'app-plantillas',
    imports: [ReactiveFormsModule],
    templateUrl: './plantillas.html',
    styleUrl: './plantillas.css',
})
export class Plantillas implements OnInit {

    private readonly api = inject(PlantillasApiService);
    private readonly modal = inject(ModalDialogService);

    protected readonly saludos = SALUDOS;
    protected readonly variables = VARIABLES_CORREO;
    protected readonly plantillas = signal<PlantillaApi[]>([]);
    protected readonly cargando = signal(false);
    protected readonly guardando = signal(false);
    protected readonly aviso = signal<string | null>(null);
    protected readonly error = signal<string | null>(null);
    /** null: sin formulario; 0: nueva; otro: la que se edita. */
    protected readonly editando = signal<number | null>(null);
    protected readonly intento = signal(false);

    protected readonly formulario = new FormGroup({
        nombre: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(100)] }),
        asunto: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(300)] }),
        saludo: new FormControl('', { nonNullable: true }),
        intro: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(4000)] }),
        cierre: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(2000)] }),
    });

    ngOnInit(): void {
        this.cargar();
    }

    protected cargar(): void {
        this.cargando.set(true);
        this.api.listar().subscribe({
            next: l => { this.plantillas.set(l); this.cargando.set(false); },
            error: (e: ErrorApi) => { this.error.set(e.message); this.cargando.set(false); },
        });
    }

    protected nueva(): void {
        this.llenar({ nom_plantilla: '', des_asunto: TEXTOS_POR_OMISION.asunto, cve_saludo: null, des_intro: TEXTOS_POR_OMISION.intro, des_cierre: TEXTOS_POR_OMISION.cierre });
        this.editando.set(0);
    }

    protected editar(p: PlantillaApi): void {
        this.llenar(p);
        this.editando.set(p.id_plantilla_correo ?? null);
    }

    protected cancelar(): void {
        this.editando.set(null);
    }

    protected sinTextos(): boolean {
        const v = this.formulario.getRawValue();
        return !v.asunto.trim() && !v.intro.trim() && !v.cierre.trim();
    }

    protected guardar(): void {
        this.intento.set(true);
        this.formulario.markAllAsTouched();
        if (this.formulario.invalid || this.sinTextos()) return;
        const v = this.formulario.getRawValue();
        const id = this.editando();
        const nula = (t: string) => (t.trim() ? t.trim() : null);
        this.guardando.set(true);
        this.api.guardar({
            id_plantilla_correo: id || undefined, nom_plantilla: v.nombre.trim(), des_asunto: nula(v.asunto),
            cve_saludo: v.saludo || null, des_intro: nula(v.intro), des_cierre: nula(v.cierre),
        }).subscribe({
            next: () => {
                this.guardando.set(false);
                this.editando.set(null);
                this.aviso.set(`Se guardó la plantilla «${v.nombre.trim()}».`);
                this.cargar();
            },
            error: (e: ErrorApi) => {
                this.guardando.set(false);
                // 400, 403 y 500 los muestra el interceptor; el 409 de nombre repetido, aquí.
                if (![400, 403, 500, 503].includes(e.httpStatus ?? e.code)) this.error.set(e.message);
            },
        });
    }

    protected confirmarBaja(p: PlantillaApi): void {
        this.modal.showDialog(new ModalDialogModel({
            tipoModal: TIPO_MODAL.CONFIRMACION,
            titulo: 'Quitar la plantilla',
            mensajeModel: { mensaje: `«${p.nom_plantilla}» ya no se podrá aplicar. Los proyectos que la usaron conservan sus textos. ¿La quitas?` },
            textoAceptar: 'Quitar',
        }), (confirmado: boolean) => {
            if (!confirmado || !p.id_plantilla_correo) return;
            this.api.darDeBaja(p.id_plantilla_correo).subscribe({
                next: () => { this.aviso.set(`Se quitó «${p.nom_plantilla}».`); this.cargar(); },
                error: (e: ErrorApi) => this.error.set(e.message),
            });
        });
    }

    protected nombreSaludo(cve: string | null): string {
        return this.saludos.find(s => s.cve === cve)?.nombre ?? 'El del proyecto';
    }

    protected invalido(control: string): boolean {
        const c = this.formulario.get(control);
        return !!c && c.invalid && (c.touched || this.intento());
    }

    private llenar(p: PlantillaApi): void {
        this.intento.set(false);
        this.aviso.set(null);
        this.error.set(null);
        this.formulario.reset({
            nombre: p.nom_plantilla, asunto: p.des_asunto ?? '', saludo: p.cve_saludo ?? '', intro: p.des_intro ?? '', cierre: p.des_cierre ?? '',
        });
    }
}
