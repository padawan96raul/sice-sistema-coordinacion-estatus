import { DatePipe } from '@angular/common';
import { Component, computed, DestroyRef, ElementRef, inject, input, OnInit, signal, viewChild } from '@angular/core';
import { ErrorApi } from '../../../../../core/api/api-tablero.service';
import { CapturasTfsApiService, ResultadoCapturas } from './capturas-tfs-api.service';
import { CapturasTfsApi, problemaImagen } from './capturas-tfs.model';

const URL_HTTP = /^https?:\/\/\S+$/i;
const MAX_BYTES_INICIAL = 5 * 1024 * 1024;

/**
 * Capturas que van en el anexo del correo: la imagen de la consulta de TFS y los dashboards con su título y liga
 * (tfs_imagen y tfs_dashboards de la 4.13). En la 4.13 Edge capturaba los dashboards con el usuario de Windows; en el pod no hay
 * sesión de Windows, así que la persona sube la captura. Escribe solo el operativo dueño; el jefe las ve.
 */
@Component({
    selector: 'app-capturas-tfs',
    imports: [DatePipe],
    templateUrl: './capturas-tfs.html',
    styleUrl: './capturas-tfs.css',
})
export class CapturasTfs implements OnInit {

    public readonly idProyecto = input.required<number>();
    public readonly isEditable = input(false);

    private readonly api = inject(CapturasTfsApiService);
    private readonly destroyRef = inject(DestroyRef);

    protected readonly vista = signal<CapturasTfsApi | null>(null);
    protected readonly error = signal<string | null>(null);
    protected readonly aviso = signal<string | null>(null);
    protected readonly ocupado = signal(false);
    /** URL local (blob:) de cada imagen ya descargada, por id de archivo. */
    protected readonly miniaturas = signal<Record<number, string>>({});

    protected readonly archivoImagen = signal<File | null>(null);
    protected readonly titulo = signal('');
    protected readonly liga = signal('');
    protected readonly archivoDashboard = signal<File | null>(null);
    protected readonly intentoDashboard = signal(false);
    private readonly entradaImagen = viewChild<ElementRef<HTMLInputElement>>('entradaImagen');
    private readonly entradaDashboard = viewChild<ElementRef<HTMLInputElement>>('entradaDashboard');

    private readonly maxBytes = computed(() => this.vista()?.num_max_bytes ?? MAX_BYTES_INICIAL);
    protected readonly problemaImagenConsulta = computed(() => problemaImagen(this.archivoImagen(), this.maxBytes()));
    protected readonly problemaTitulo = computed(() => (this.titulo().trim() ? null : 'Escribe el título del dashboard.'));
    protected readonly problemaLiga = computed(() => (!this.liga().trim() || URL_HTTP.test(this.liga().trim()) ? null : 'La liga debe empezar con http:// o https://.'));
    protected readonly problemaArchivoDashboard = computed(() => problemaImagen(this.archivoDashboard(), this.maxBytes()));
    protected readonly isLleno = computed(() => {
        const v = this.vista();
        return !!v && v.dashboards.length >= v.num_max_dashboards;
    });

    public ngOnInit(): void {
        this.destroyRef.onDestroy(() => Object.values(this.miniaturas()).forEach(u => URL.revokeObjectURL(u)));
        this.api.consultar(this.idProyecto()).subscribe({
            next: v => this.mostrar(v),
            error: (e: ErrorApi) => this.error.set(e.message),
        });
    }

    protected elegirImagen(evento: Event): void {
        this.archivoImagen.set((evento.target as HTMLInputElement).files?.[0] ?? null);
    }

    protected elegirDashboard(evento: Event): void {
        this.archivoDashboard.set((evento.target as HTMLInputElement).files?.[0] ?? null);
    }

    protected subirImagen(): void {
        const archivo = this.archivoImagen();
        if (!archivo || this.problemaImagenConsulta()) return;
        this.escribir(this.api.subirImagen(this.idProyecto(), archivo), () => {
            this.archivoImagen.set(null);
            const e = this.entradaImagen()?.nativeElement;
            if (e) e.value = '';
        });
    }

    protected quitarImagen(): void {
        this.escribir(this.api.quitarImagen(this.idProyecto()));
    }

    protected agregarDashboard(): void {
        this.intentoDashboard.set(true);
        const archivo = this.archivoDashboard();
        if (!archivo || this.problemaTitulo() || this.problemaLiga() || this.problemaArchivoDashboard()) return;
        this.escribir(this.api.agregarDashboard(this.idProyecto(), this.titulo(), this.liga(), archivo), () => {
            this.titulo.set('');
            this.liga.set('');
            this.archivoDashboard.set(null);
            this.intentoDashboard.set(false);
            const e = this.entradaDashboard()?.nativeElement;
            if (e) e.value = '';
        });
    }

    protected quitarDashboard(idArchivo: number): void {
        this.escribir(this.api.quitarDashboard(this.idProyecto(), idArchivo));
    }

    protected esHttp(url: string): boolean {
        return URL_HTTP.test(url);
    }

    private escribir(operacion: ReturnType<CapturasTfsApiService['quitarImagen']>, alTerminar?: () => void): void {
        this.ocupado.set(true);
        this.aviso.set(null);
        this.error.set(null);
        operacion.subscribe({
            next: (r: ResultadoCapturas) => {
                this.ocupado.set(false);
                this.aviso.set(r.mensaje);
                if (r.vista) this.mostrar(r.vista);
                alTerminar?.();
            },
            // 400, 403 y 500 los muestra el interceptor; aquí queda el texto junto a la sección.
            error: (e: ErrorApi) => {
                this.ocupado.set(false);
                this.error.set(e.message);
            },
        });
    }

    private mostrar(v: CapturasTfsApi): void {
        this.vista.set(v);
        const ids = [v.imagen?.id_archivo, ...v.dashboards.map(d => d.archivo?.id_archivo)].filter((id): id is number => typeof id === 'number');
        for (const id of ids) {
            if (this.miniaturas()[id]) continue;
            this.api.contenido(this.idProyecto(), id).subscribe({
                next: a => this.miniaturas.update(m => ({ ...m, [id]: URL.createObjectURL(a.datos) })),
                error: () => undefined,
            });
        }
    }
}
