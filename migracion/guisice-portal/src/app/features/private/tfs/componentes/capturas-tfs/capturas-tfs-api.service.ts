import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { ApiTableroService, ArchivoDescargado } from '../../../../../core/api/api-tablero.service';
import { API } from '../../../../../shared/constants/api';
import { CapturasTfsApi } from './capturas-tfs.model';

export interface ResultadoCapturas {
    mensaje: string;
    vista: CapturasTfsApi | null;
}

/** Capturas del anexo del correo (mssice-tfs): imagen de la consulta y dashboards. Sin cache: cada escritura cambia la lista. */
@Injectable({
    providedIn: 'root',
})
export class CapturasTfsApiService {

    private readonly api = inject(ApiTableroService);

    public consultar(idProyecto: number): Observable<CapturasTfsApi> {
        return this.api.get<CapturasTfsApi>(API.TFS.CAPTURAS(idProyecto), {}, { cache: false });
    }

    public subirImagen(idProyecto: number, archivo: File): Observable<ResultadoCapturas> {
        const datos = new FormData();
        datos.append('archivo', archivo, archivo.name);
        return this.api.mutar<CapturasTfsApi>('PUT', API.TFS.CAPTURA_IMAGEN(idProyecto), datos).pipe(map(r => ({ mensaje: r.businessMessage, vista: r.data })));
    }

    public quitarImagen(idProyecto: number): Observable<ResultadoCapturas> {
        return this.api.mutar<CapturasTfsApi>('DELETE', API.TFS.CAPTURA_IMAGEN(idProyecto)).pipe(map(r => ({ mensaje: r.businessMessage, vista: r.data })));
    }

    public agregarDashboard(idProyecto: number, titulo: string, url: string, archivo: File): Observable<ResultadoCapturas> {
        const datos = new FormData();
        datos.append('titulo', titulo.trim());
        datos.append('url', url.trim());
        datos.append('archivo', archivo, archivo.name);
        return this.api.mutar<CapturasTfsApi>('POST', API.TFS.CAPTURA_DASHBOARDS(idProyecto), datos).pipe(map(r => ({ mensaje: r.businessMessage, vista: r.data })));
    }

    public quitarDashboard(idProyecto: number, idArchivo: number): Observable<ResultadoCapturas> {
        return this.api.mutar<CapturasTfsApi>('DELETE', API.TFS.CAPTURA_DASHBOARD(idProyecto, idArchivo)).pipe(map(r => ({ mensaje: r.businessMessage, vista: r.data })));
    }

    /** La imagen pasa por el interceptor (lleva el token): un <img src> directo al micro respondería 401. */
    public contenido(idProyecto: number, idArchivo: number): Observable<ArchivoDescargado> {
        return this.api.descargar(API.TFS.CAPTURA_CONTENIDO(idProyecto, idArchivo), null, 'captura', 'GET');
    }
}
