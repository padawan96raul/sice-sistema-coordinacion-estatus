import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { ApiTableroService, ArchivoDescargado, ErrorApi } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { AvanceApi } from './avance.model';

/** Avance del correo (mssice-envios). La lectura va sin caché: se acaba de guardar o lo cambia otra pestaña. */
@Injectable({
    providedIn: 'root',
})
export class AvanceApiService {

    private readonly api = inject(ApiTableroService);

    public consultar(idProyecto: number): Observable<AvanceApi> {
        return this.api.get<AvanceApi>(API.ENVIOS.AVANCE(idProyecto), {}, { cache: false });
    }

    /** Reemplaza el avance completo. Devuelve lo guardado ya recalculado y el mensaje del back. */
    public guardar(idProyecto: number, avance: AvanceApi): Observable<{ avance: AvanceApi; mensaje: string }> {
        return this.api.mutar<AvanceApi>('PUT', API.ENVIOS.AVANCE(idProyecto), avance).pipe(map(r => this.conAvance(r.data, r.businessMessage)));
    }

    /** El «Formato de ejecución de CP» con la tabla guardada; el nombre sale del Content-Disposition. */
    public descargarFormato(idProyecto: number): Observable<ArchivoDescargado> {
        return this.api.descargar(API.ENVIOS.AVANCE_FORMATO(idProyecto), null, 'Formato_ejecucion_CP.xlsx', 'GET');
    }

    /**
     * Multipart: el interceptor no pone Content-Type JSON a un FormData y el navegador arma el boundary. Si el archivo no cumple,
     * el micro responde 400 con la lista de errores y el interceptor la muestra; nada se guarda.
     */
    public cargarFormato(idProyecto: number, archivo: File): Observable<{ avance: AvanceApi; mensaje: string }> {
        const datos = new FormData();
        datos.append('archivo', archivo, archivo.name);
        return this.api.mutar<AvanceApi>('POST', API.ENVIOS.AVANCE_EXCEL(idProyecto), datos).pipe(map(r => this.conAvance(r.data, r.businessMessage)));
    }

    private conAvance(data: AvanceApi | null, mensaje: string): { avance: AvanceApi; mensaje: string } {
        if (!data) throw new ErrorApi('La respuesta no trajo el avance.', 502, 'INVALID_RESPONSE', 'contrato');
        return { avance: data, mensaje };
    }
}
