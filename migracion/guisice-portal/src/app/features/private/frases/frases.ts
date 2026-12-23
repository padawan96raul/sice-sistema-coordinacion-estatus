import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { FrasesApiService } from './frases-api.service';
import { aLista, FrasesApi, problema, TipoFrase, TIPOS_FRASE } from './frases.model';

type Textos = Record<TipoFrase, string>;

/**
 * Frases sugeridas (frases de la 4.13). En la 4.13 cada PC tenía las suyas; en SICE es una lista para todo el equipo y la
 * administra el jefe (la ruta exige el rol y el micro responde 403 a otro). Se editan como en la 4.13: una frase por renglón.
 */
@Component({
    selector: 'app-frases',
    templateUrl: './frases.html',
    styleUrl: './frases.css',
})
export class Frases implements OnInit {
    private readonly frasesApi = inject(FrasesApiService);

    protected readonly tipos = TIPOS_FRASE;
    protected readonly guardadas = signal<FrasesApi | null>(null);
    protected readonly textos = signal<Textos>({ tarea: '', observacion: '', nota: '' });
    protected readonly cargando = signal(true);
    protected readonly guardando = signal(false);
    protected readonly aviso = signal<string | null>(null);
    protected readonly error = signal<string | null>(null);

    protected readonly problemas = computed(() =>
        this.tipos.map(t => problema(t.titulo, this.textos()[t.tipo])).filter((p): p is string => p !== null));
    protected readonly isSucio = computed(() => {
        const g = this.guardadas();
        return !!g && this.tipos.some(t => aLista(this.textos()[t.tipo]).join('\n') !== g[t.tipo].join('\n'));
    });

    ngOnInit(): void {
        this.frasesApi.consultar().subscribe({
            next: f => {
                this.aplicar(f);
                this.cargando.set(false);
            },
            error: (e: ErrorApi) => {
                this.cargando.set(false);
                this.error.set(e.message);
            },
        });
    }

    protected cuantas(tipo: TipoFrase): number {
        return aLista(this.textos()[tipo]).length;
    }

    protected cambiar(tipo: TipoFrase, valor: string): void {
        this.textos.update(t => ({ ...t, [tipo]: valor }));
        this.aviso.set(null);
    }

    protected guardar(): void {
        if (this.guardando() || this.problemas().length || !this.isSucio()) return;
        const t = this.textos();
        this.guardando.set(true);
        this.frasesApi.guardar({ tarea: aLista(t.tarea), observacion: aLista(t.observacion), nota: aLista(t.nota) }).subscribe({
            next: r => {
                this.guardando.set(false);
                if (r.frases) this.aplicar(r.frases);
                this.aviso.set(r.mensaje);
            },
            // 400, 403 y 500 los muestra el interceptor con el mensaje del micro.
            error: () => this.guardando.set(false),
        });
    }

    protected descartar(): void {
        const g = this.guardadas();
        if (g) this.aplicar(g);
    }

    private aplicar(f: FrasesApi): void {
        this.guardadas.set(f);
        this.textos.set({ tarea: f.tarea.join('\n'), observacion: f.observacion.join('\n'), nota: f.nota.join('\n') });
    }
}
