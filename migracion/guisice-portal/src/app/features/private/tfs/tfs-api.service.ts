import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { ApiTableroService, ErrorApi, Pagina, TAMANO_MAXIMO } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { aItemTfs, aResultadoCarga, aResumenTfs, Carga, ItemTfs, ItemTfsApi, ResultadoCargaApi, ResumenTfs, ResumenTfsApi, SincronizacionTfs, TipoItemTfs } from './tfs.model';

/** Lo que se importa: un archivo (CSV, TSV, XLSX) o el texto pegado de una tabla. */
export type FuenteImportacion = { archivo: File } | { texto: string };

/**
 * Datos de TFS de un proyecto (mssice-tfs). Las lecturas van sin cache: la pantalla muestra lo recien cargado y
 * una sincronizacion puede cambiar los conteos en cualquier momento. Las escrituras van con `mutar`.
 */
@Injectable({
    providedIn: 'root',
})
export class TfsApiService {

    private readonly api = inject(ApiTableroService);

    public resumen(idProyecto: number): Observable<ResumenTfs> {
        return this.api.get<ResumenTfsApi>(API.TFS.RESUMEN(idProyecto), {}, { cache: false }).pipe(map(aResumenTfs));
    }

    /** mssice-tfs pagina con `pagina` (base cero) y `tamano` (tope 200). */
    public elementos(idProyecto: number, tipo: TipoItemTfs, pagina = 0, tamano = 50): Observable<Pagina<ItemTfs>> {
        const parametros = { tipo, pagina, tamano: Math.min(tamano, TAMANO_MAXIMO) };
        return this.api.get<Pagina<ItemTfsApi>>(API.TFS.ELEMENTOS(idProyecto), parametros, { cache: false }).pipe(
            map(p => ({ ...p, content: p.content.map(aItemTfs) }))
        );
    }

    public configurar(idProyecto: number, consultaUrl: string | null, enlaceTfs: string | null): Observable<ResumenTfs> {
        const texto = (v: string | null) => (v && v.trim() ? v.trim() : null);
        const cuerpo = { ref_consulta_url: texto(consultaUrl), ref_enlace_tfs: texto(enlaceTfs) };
        return this.api.mutar<ResumenTfsApi>('PUT', API.TFS.CONFIGURACION(idProyecto), cuerpo).pipe(
            map(r => aResumenTfs(this.conDatos(r.data)))
        );
    }

    /** Lee la consulta de TFS con la cuenta de servicio del micro. Puede tardar: el spinner bloquea la pantalla. */
    public sincronizar(idProyecto: number): Observable<Carga> {
        return this.api.mutar<ResultadoCargaApi>('POST', API.TFS.SINCRONIZAR(idProyecto)).pipe(
            map(r => ({ resultado: r.data ? aResultadoCarga(r.data) : null, mensaje: r.businessMessage }))
        );
    }

    /** Periodo de la sincronización automática. Solo el jefe; a un operativo el micro le responde 403. */
    public sincronizacionAutomatica(): Observable<SincronizacionTfs> {
        return this.api.get<SincronizacionTfs>(API.TFS.SINCRONIZACION, {}, { cache: false });
    }

    /** Guarda el periodo (0 a 1440 minutos) y devuelve el mensaje del micro con lo que quedó vigente. */
    public guardarSincronizacionAutomatica(minutos: number): Observable<{ mensaje: string; vista: SincronizacionTfs | null }> {
        return this.api.mutar<SincronizacionTfs>('PUT', API.TFS.SINCRONIZACION, { num_minutos: minutos }).pipe(
            map(r => ({ mensaje: r.businessMessage, vista: r.data }))
        );
    }

    /** Multipart: el interceptor no pone Content-Type JSON cuando el cuerpo es FormData y el navegador arma el boundary. */
    public importar(idProyecto: number, tipo: TipoItemTfs, fuente: FuenteImportacion): Observable<Carga> {
        const datos = new FormData();
        datos.append('tipo', tipo);
        if ('archivo' in fuente) datos.append('archivo', fuente.archivo, fuente.archivo.name);
        else datos.append('texto', fuente.texto);
        return this.api.mutar<ResultadoCargaApi>('POST', API.TFS.IMPORTAR(idProyecto), datos).pipe(
            map(r => ({ resultado: r.data ? aResultadoCarga(r.data) : null, mensaje: r.businessMessage }))
        );
    }

    private conDatos(data: ResumenTfsApi | null): ResumenTfsApi {
        if (!data) throw new ErrorApi('La respuesta no trajo los datos de TFS.', 502, 'INVALID_RESPONSE', 'contrato');
        return data;
    }
}
