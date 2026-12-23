import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { CopiaJefeApiService } from './copia-jefe-api.service';
import { CopiaJefeApi, problemaCopia } from './copia-jefe.model';

/**
 * Copia de cada correo de estatus al jefe de área («Correo de mi jefe de área» de la 4.13). En SICE es una configuración del equipo
 * que guarda el jefe (decisión del 22/12/2026). Solo la pinta el jefe: el micro le responde 403 al operativo.
 */
@Component({
    selector: 'app-copia-jefe',
    templateUrl: './copia-jefe.html',
    styleUrl: './copia-jefe.css',
})
export class CopiaJefeTarjeta implements OnInit {

    private readonly api = inject(CopiaJefeApiService);

    protected readonly vista = signal<CopiaJefeApi | null>(null);
    protected readonly editando = signal(false);
    protected readonly guardando = signal(false);
    protected readonly aviso = signal<string | null>(null);
    protected readonly activa = signal(true);
    protected readonly para = signal('');

    protected readonly problema = computed(() => problemaCopia(this.para()));

    ngOnInit(): void {
        this.cargar();
    }

    protected cargar(): void {
        this.api.consultar().subscribe({ next: v => this.vista.set(v), error: () => this.vista.set(null) });
    }

    protected editar(): void {
        const v = this.vista();
        if (!v) return;
        this.activa.set(v.ind_activa);
        this.para.set(v.ref_para ?? '');
        this.aviso.set(null);
        this.editando.set(true);
    }

    protected guardar(): void {
        if (this.problema() || this.guardando()) return;
        this.guardando.set(true);
        this.api.guardar(this.activa(), this.para().trim()).subscribe({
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
