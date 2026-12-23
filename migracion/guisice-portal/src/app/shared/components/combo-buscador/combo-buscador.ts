import { Component, computed, effect, input, model, signal, untracked } from '@angular/core';

export interface OpcionCombo {
  id: string;
  nombre: string;
}

/** Coincidencia sin distinguir mayúsculas ni acentos. */
function normalizar(texto: string): string {
  return texto.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
}

/**
 * Campo de texto con lista de sugerencias: se escribe para filtrar y se elige una opción.
 * `valor` es el id de la opción elegida ('' mientras no haya una elegida).
 */
@Component({
  selector: 'app-combo-buscador',
  imports: [],
  templateUrl: './combo-buscador.html',
  styleUrl: './combo-buscador.css',
})
export class ComboBuscador {

  public opciones = input.required<OpcionCombo[]>();
  public placeholder = input('');
  public deshabilitado = input(false);
  public valor = model('');

  protected texto = signal('');
  protected abierto = signal(false);

  protected filtradas = computed(() => {
    const busqueda = normalizar(this.texto().trim());
    const lista = busqueda ? this.opciones().filter(opcion => normalizar(opcion.nombre).includes(busqueda)) : this.opciones();

    // Con catálogos grandes (miles de unidades) solo se pintan las primeras coincidencias.
    return lista.slice(0, 100);
  });

  constructor() {
    // Si el valor cambia desde fuera (se elige otro, se limpia el formulario) el texto lo sigue.
    effect(() => {
      const valor = this.valor();
      const opciones = this.opciones();

      untracked(() => {
        if (valor)
          this.texto.set(opciones.find(opcion => opcion.id === valor)?.nombre ?? '');
        else if (!this.abierto())
          this.texto.set('');
      });
    });
  }

  protected escribir(texto: string): void {
    this.texto.set(texto);
    this.abierto.set(true);

    // Al teclear deja de haber una opción elegida.
    if (this.valor())
      this.valor.set('');
  }

  protected elegir(opcion: OpcionCombo): void {
    this.valor.set(opcion.id);
    this.texto.set(opcion.nombre);
    this.abierto.set(false);
  }

  protected cerrar(): void {
    this.abierto.set(false);

    // Un texto que no corresponde a ninguna opción no vale: se descarta.
    if (!this.valor())
      this.texto.set('');
  }

}
