import { Component, computed, inject } from '@angular/core';
import { AlertaService } from './alerta.service';
import { TIPO_ALERTA, TITULO_ALERTA } from './alerta.model';

@Component({
  selector: 'app-alerta',
  imports: [],
  templateUrl: './alerta.html',
  styleUrl: './alerta.css',
})
export class Alerta {

  protected TITULO_ALERTA = TITULO_ALERTA;  
  protected alertaService = inject(AlertaService);

  /** Clase de color e icono de cada tipo de alerta. */
  protected claseTipo = computed(() => {
    switch (this.alertaService.alertaModel().tipoAlerta) {
      case TIPO_ALERTA.ERROR: return 'error';
      case TIPO_ALERTA.EXITO: return 'exito';
      case TIPO_ALERTA.SUGERENCIA: return 'sugerencia';
      default: return 'precaucion';
    }
  });

  cerrarAlerta(){
    this.alertaService.hide();
  }


}
