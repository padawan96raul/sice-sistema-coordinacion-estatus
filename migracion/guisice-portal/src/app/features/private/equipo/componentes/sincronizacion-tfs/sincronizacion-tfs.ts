import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { TfsApiService } from '../../../tfs/tfs-api.service';
import { SincronizacionTfs } from '../../../tfs/tfs.model';

/**
 * Cada cuántos minutos se sincronizan los proyectos con TFS (tfs_sync_minutos de mssice-tfs). Solo la pinta el jefe: el micro
 * le responde 403 al operativo. Los errores (400 fuera de rango, 403, 500) los muestra el interceptor con el mensaje del micro.
 */
@Component({
    selector: 'app-sincronizacion-tfs',
    templateUrl: './sincronizacion-tfs.html',
    styleUrl: './sincronizacion-tfs.css',
})
export class SincronizacionTfsTarjeta implements OnInit {

    private readonly tfsApi = inject(TfsApiService);

    protected readonly vista = signal<SincronizacionTfs | null>(null);
    protected readonly editando = signal(false);
    protected readonly guardando = signal(false);
    protected readonly aviso = signal<string | null>(null);
    /** Texto del campo: se valida aquí para deshabilitar Guardar y el micro valida otra vez. */
    protected readonly minutos = signal('');

    protected readonly maximo = computed(() => this.vista()?.num_minutos_maximo ?? 1440);
    protected readonly minutosValidos = computed(() => {
        const t = this.minutos().trim();
        return /^\d+$/.test(t) && Number(t) <= this.maximo();
    });

    ngOnInit(): void {
        this.cargar();
    }

    protected cargar(): void {
        this.tfsApi.sincronizacionAutomatica().subscribe({ next: v => this.vista.set(v), error: () => this.vista.set(null) });
    }

    protected editar(): void {
        const v = this.vista();
        if (!v) return;
        this.minutos.set(String(v.num_minutos));
        this.aviso.set(null);
        this.editando.set(true);
    }

    protected guardar(): void {
        if (!this.minutosValidos() || this.guardando()) return;
        this.guardando.set(true);
        this.tfsApi.guardarSincronizacionAutomatica(Number(this.minutos().trim())).subscribe({
            next: r => {
                this.guardando.set(false);
                this.editando.set(false);
                this.aviso.set(r.mensaje);
                if (r.vista) this.vista.set(r.vista);
                else this.cargar();
            },
            error: () => this.guardando.set(false),
        });
    }
}
