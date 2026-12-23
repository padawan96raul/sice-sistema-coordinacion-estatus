import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { ApiTableroService, ArchivoDescargado, Pagina, TAMANO_MAXIMO } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { aEnvio, aVistaCorreo, CorreoApi, Envio, EnvioApi, VistaCorreo } from './correo.model';

/**
 * Correo de estatus de un proyecto (mssice-envios). Las lecturas van sin caché: la vista previa depende del avance y
 * de TFS, que cambian en otras pantallas, y el historial crece con cada descarga o envío.
 */
@Injectable({
    providedIn: 'root',
})
export class CorreoApiService {

    private readonly api = inject(ApiTableroService);

    public vistaPrevia(idProyecto: number): Observable<VistaCorreo> {
        return this.api.get<CorreoApi>(API.ENVIOS.VISTA_PREVIA(idProyecto), {}, { cache: false }).pipe(map(aVistaCorreo));
    }

    /** El .eml lleva `X-Unsent: 1`: Outlook lo abre como borrador y la persona lo envía desde su buzón. */
    public descargarEml(idProyecto: number): Observable<ArchivoDescargado> {
        return this.api.descargar(API.ENVIOS.EML(idProyecto), null, 'Estatus.eml');
    }

    /** Envío por el relay SMTP del micro. Con `soloAMi` va únicamente a la cuenta de la persona («Prueba a mí»). */
    public enviar(idProyecto: number, soloAMi: boolean): Observable<string> {
        return this.api.mutar<null>('POST', API.ENVIOS.ENVIAR(idProyecto), { ind_solo_a_mi: soloAMi }).pipe(map(r => r.businessMessage));
    }

    /** mssice-envios pagina con `pagina` (base cero) y `tamano` (tope 200). El operativo solo recibe sus envíos. */
    public historial(idProyecto: number, pagina = 0, tamano = 20): Observable<Pagina<Envio>> {
        const parametros = { idProyecto, pagina, tamano: Math.min(tamano, TAMANO_MAXIMO) };
        return this.api.get<Pagina<EnvioApi>>(API.ENVIOS.HISTORIAL, parametros, { cache: false }).pipe(
            map(p => ({ ...p, content: p.content.map(aEnvio) }))
        );
    }
}
