import { TestBed } from '@angular/core/testing';
import { Paginador } from './paginador';

describe('Paginador (barra)', () => {
  const crear = (total: number, pagina: number, etiqueta = 'remisiones') => {
    const fixture = TestBed.createComponent(Paginador);
    fixture.componentRef.setInput('totalElementos', total);
    fixture.componentRef.setInput('pagina', pagina);
    fixture.componentRef.setInput('filas', 10);
    fixture.componentRef.setInput('barra', true);
    fixture.componentRef.setInput('etiqueta', etiqueta);
    fixture.detectChanges();
    return fixture;
  };

  it('muestra el rango y la etiqueta', () => {
    expect(crear(65, 0).nativeElement.querySelector('.barra-texto').textContent).toBe('Mostrando 1–10 de 65 remisiones');
    expect(crear(65, 6).nativeElement.querySelector('.barra-texto').textContent).toBe('Mostrando 61–65 de 65 remisiones');
  });

  it('sin elementos no muestra texto', () => {
    expect(crear(0, 0).nativeElement.querySelector('.barra-texto').textContent).toBe('');
  });

  it('con muchas páginas abrevia con puntos suspensivos: 1 2 3 … 10', () => {
    const numeros = (pagina: number) => (crear(100, pagina).componentInstance as any).numeros();

    expect(numeros(0)).toEqual([1, 2, 3, null, 10]);
    expect(numeros(4)).toEqual([1, null, 4, 5, 6, null, 10]);
    expect(numeros(9)).toEqual([1, null, 8, 9, 10]);
  });

  it('con pocas páginas las muestra todas', () => {
    expect((crear(30, 0).componentInstance as any).numeros()).toEqual([1, 2, 3]);
  });

  it('emite la página en base cero al elegir un número, Anterior o Siguiente', () => {
    const fixture = crear(100, 4);
    const emitidas: number[] = [];
    fixture.componentInstance.paginaCambiada.subscribe(pagina => emitidas.push(pagina));
    const botones: HTMLButtonElement[] = Array.from(fixture.nativeElement.querySelectorAll('.barra-boton'));

    botones[0].click();
    botones[botones.length - 1].click();
    botones.find(boton => boton.textContent?.trim() === '10')!.click();

    expect(emitidas).toEqual([3, 5, 9]);
  });

  it('deshabilita Anterior en la primera página y Siguiente en la última', () => {
    const primera: HTMLButtonElement[] = Array.from(crear(100, 0).nativeElement.querySelectorAll('.barra-boton'));
    const ultima: HTMLButtonElement[] = Array.from(crear(100, 9).nativeElement.querySelectorAll('.barra-boton'));

    expect(primera[0].disabled).toBeTrue();
    expect(ultima[ultima.length - 1].disabled).toBeTrue();
  });
});
