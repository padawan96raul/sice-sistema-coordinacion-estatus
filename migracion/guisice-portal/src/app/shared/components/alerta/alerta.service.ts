import { Injectable, signal } from '@angular/core';
import { AlertaModel, TIPO_ALERTA } from './alerta.model';

@Injectable({
  providedIn: 'root',
})
export class AlertaService {

  mostrarAlerta = signal(false);
  alertaModel = signal(new AlertaModel());

  show(tipoAlerta: TIPO_ALERTA, mensaje: string): void {
    // Objeto nuevo en cada alerta: la señal solo avisa cuando cambia la referencia.
    this.alertaModel.set(new AlertaModel({ tipoAlerta, mensaje }));
    this.mostrarAlerta.set(true);
    
    const alerta = document.getElementById("alerta");
    alerta?.classList.add("animate-fade-in-alert");

  }

  hide(): void {    
    const alerta = document.getElementById("alerta");
    alerta?.classList.remove("animate-fade-in");
    alerta?.classList.add("animate-fade-out");
    this.mostrarAlerta.set(false);
  }

}
