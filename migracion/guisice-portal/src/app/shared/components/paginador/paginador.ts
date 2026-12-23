import { Component, computed, input, output } from '@angular/core';
import { PaginatorModule, PaginatorState } from 'primeng/paginator';

/**
 * Paginador de tablas (mismo comportamiento que guisail-web). Emite el índice de página en base cero.
 * Con `barra` se pinta como barra al pie de la tabla: "Mostrando 1–10 de N {etiqueta}" y botones numerados.
 */
@Component({
  selector: 'app-paginador',
  imports: [PaginatorModule],
  templateUrl: './paginador.html',
  styleUrl: './paginador.css',
})
export class Paginador {

  public totalElementos = input.required<number>();
  /** Página actual (base cero). El padre la regresa a 0 cuando cambian los filtros. */
  public pagina = input(0);
  public filas = input(25);
  /** Pie de tabla con el rango mostrado y botones numerados. */
  public barra = input(false);
  /** Qué se está contando en el texto de la barra: "remisiones", "artículos"... Vacío = sin texto. */
  public etiqueta = input('');

  public paginaCambiada = output<number>();

  protected primero = computed(() => this.pagina() * this.filas());

  protected totalPaginas = computed(() => Math.max(1, Math.ceil(this.totalElementos() / this.filas())));

  /** Texto del rango; vacío cuando no hay elementos. */
  protected rango = computed(() => {
    const total = this.totalElementos();
    if (!total || !this.etiqueta())
      return '';

    const desde = this.primero() + 1;
    const hasta = Math.min(total, desde + this.filas() - 1);
    return `Mostrando ${desde}–${hasta} de ${total.toLocaleString('es-MX')} ${this.etiqueta()}`;
  });

  /** Números de página (base uno) con `null` donde van los puntos suspensivos: 1 2 3 … 10. */
  protected numeros = computed<(number | null)[]>(() => {
    const total = this.totalPaginas();
    const actual = this.pagina() + 1;

    if (total <= 5)
      return Array.from({ length: total }, (_, indice) => indice + 1);
    if (actual <= 3)
      return [1, 2, 3, null, total];
    if (actual >= total - 2)
      return [1, null, total - 2, total - 1, total];

    return [1, null, actual - 1, actual, actual + 1, null, total];
  });

  protected cambiarPagina(evento: PaginatorState): void {
    this.paginaCambiada.emit(evento.page ?? 0);
  }

  /** Pagina en base uno de los botones de la barra. */
  protected irA(numero: number): void {
    if (numero >= 1 && numero <= this.totalPaginas() && numero - 1 !== this.pagina())
      this.paginaCambiada.emit(numero - 1);
  }

}
