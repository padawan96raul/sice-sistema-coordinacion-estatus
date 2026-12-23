import { Component, computed, effect, ElementRef, HostListener, inject, input, output, signal, untracked } from '@angular/core';

export interface OpcionAutocomplete {
  id: string;
  nombre: string;
}

export interface SeleccionAutocomplete {
  ids: string[];
  /** Se marcaron todas las opciones. */
  todas: boolean;
}

/** Cuántas opciones se pintan a la vez; con catálogos de miles se invita a escribir para acotar. */
const MAXIMO_VISIBLES = 300;

/** Coincidencia sin distinguir mayúsculas ni acentos. */
function normalizar(texto: string): string {
  return texto.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
}

/**
 * Autocomplete de selección múltiple: se escribe en el propio campo para filtrar la lista y se marcan casillas.
 * Cerrar el panel (botón Aplicar, clic afuera o Escape) aplica lo marcado. Cerrado, el campo muestra los nombres
 * seleccionados separados por coma; los que no caben se cortan con "…".
 */
@Component({
  selector: 'app-autocomplete-multiple',
  imports: [],
  templateUrl: './autocomplete-multiple.html',
  styleUrl: './autocomplete-multiple.css',
})
export class AutocompleteMultiple {

  private readonly elementRef = inject(ElementRef<HTMLElement>);

  public opciones = input.required<OpcionAutocomplete[]>();
  public placeholder = input('');
  public deshabilitado = input(false);
  /** Nombre en plural para el contador y el encabezado, por ejemplo "unidades". */
  public sustantivo = input('opciones');
  public etiquetaTodas = input('Todas');
  public ayuda = input('');

  /** Lo que el padre tiene aplicado; el campo se sincroniza con esto. */
  public aplicadas = input<string[]>([]);
  public todasAplicadas = input(false);

  public aplicar = output<SeleccionAutocomplete>();

  protected seleccion = signal<string[]>([]);
  protected texto = signal('');
  protected abierto = signal(false);

  protected todasSeleccionadas = computed(() => this.opciones().length > 0 && this.seleccion().length === this.opciones().length);

  /** Nombres de lo marcado; sin nada marcado queda vacío y se ve el placeholder. */
  protected resumen = computed(() =>
    this.seleccion().map(id => this.opciones().find(opcion => opcion.id === id)?.nombre ?? id).join(', '));

  protected coincidencias = computed(() => {
    const busqueda = normalizar(this.texto().trim());
    return busqueda ? this.opciones().filter(opcion => normalizar(opcion.nombre).includes(busqueda)) : this.opciones();
  });

  protected visibles = computed(() => this.coincidencias().slice(0, MAXIMO_VISIBLES));

  constructor() {
    // Con el panel cerrado, el campo refleja lo aplicado (también cuando el padre limpia los filtros).
    effect(() => {
      const aplicadas = this.aplicadas();
      const todas = this.todasAplicadas();
      const opciones = this.opciones();

      untracked(() => {
        if (!this.abierto())
          this.seleccion.set(todas ? opciones.map(opcion => opcion.id) : aplicadas);
      });
    });
  }

  protected abrir(): void {
    if (!this.deshabilitado())
      this.abierto.set(true);
  }

  protected alternarPanel(): void {
    if (this.abierto())
      this.cerrar();
    else
      this.abrir();
  }

  protected escribir(texto: string): void {
    this.texto.set(texto);
    this.abierto.set(true);
  }

  protected estaMarcada(id: string): boolean {
    return this.seleccion().includes(id);
  }

  protected alternar(id: string): void {
    this.seleccion.update(seleccion => (seleccion.includes(id) ? seleccion.filter(elemento => elemento !== id) : [...seleccion, id]));
  }

  protected alternarTodas(): void {
    this.seleccion.set(this.todasSeleccionadas() ? [] : this.opciones().map(opcion => opcion.id));
  }

  /** Cierra el panel y aplica lo marcado si cambió. */
  protected cerrar(): void {
    if (!this.abierto())
      return;

    this.abierto.set(false);
    this.texto.set('');

    const aplicadas = this.todasAplicadas() ? this.opciones().map(opcion => opcion.id) : this.aplicadas();
    const cambio = aplicadas.length !== this.seleccion().length || !aplicadas.every(id => this.seleccion().includes(id));

    if (cambio)
      this.aplicar.emit({ ids: this.seleccion(), todas: this.todasSeleccionadas() });
  }

  @HostListener('document:click', ['$event'])
  protected clicFuera(evento: MouseEvent): void {
    if (this.abierto() && !this.elementRef.nativeElement.contains(evento.target))
      this.cerrar();
  }

}
