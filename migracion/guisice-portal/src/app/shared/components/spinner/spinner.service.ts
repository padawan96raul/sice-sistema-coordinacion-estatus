import { Injectable, signal } from '@angular/core';

@Injectable({
  providedIn: 'root',
})
export class SpinnerService {

  mostrar = signal(false);
  private solicitudesActivas = 0;
  private temporizadorMostrar?: ReturnType<typeof setTimeout>;
  private temporizadorOcultar?: ReturnType<typeof setTimeout>;

  show(): void {
    this.solicitudesActivas++;
    if (this.temporizadorOcultar) {
      clearTimeout(this.temporizadorOcultar);
      this.temporizadorOcultar = undefined;
    }

    this.mostrar.set(true);
    if (this.temporizadorMostrar) {
      clearTimeout(this.temporizadorMostrar);
    }
    this.temporizadorMostrar = setTimeout(() => {
      this.temporizadorMostrar = undefined;
      const box = document.getElementById("box");
      if (this.solicitudesActivas > 0) {
        box?.classList.add('show');
      }
    }, 100);
  }

  hide(): void {
    if (this.solicitudesActivas === 0) {
      return;
    }

    this.solicitudesActivas--;
    if (this.solicitudesActivas > 0) {
      return;
    }

    if (this.temporizadorMostrar) {
      clearTimeout(this.temporizadorMostrar);
      this.temporizadorMostrar = undefined;
    }

    const box = document.getElementById("box");
    box?.classList.remove("show");
    this.temporizadorOcultar = setTimeout(() => {
      this.temporizadorOcultar = undefined;
      if (this.solicitudesActivas === 0) {
        this.mostrar.set(false);
      }
    }, 100);
  }

}