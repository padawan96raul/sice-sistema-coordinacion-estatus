import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { ApiTableroService, ErrorApi, Pagina, TAMANO_MAXIMO } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { aIntegrante, aProyecto, aSolicitudApi, Integrante, IntegranteApi, Proyecto, ProyectoApi, SolicitudProyecto } from './proyecto.model';

/** Datos de la pantalla de proyectos. Lee con ApiTableroService (cache 5 min) y escribe con `mutar`, que invalida el cache. */
@Injectable({
    providedIn: 'root',
})
export class ProyectosApiService {

    private readonly api = inject(ApiTableroService);

    /** mssice-proyectos pagina con `pagina` (base cero) y `tamano` (tope 200), no con pageNumber/pageSize. */
    public listar(busqueda: string | null, pagina = 0, tamano = 20): Observable<Pagina<Proyecto>> {
        const parametros = { busqueda: busqueda?.trim() || null, pagina, tamano: Math.min(tamano, TAMANO_MAXIMO) };
        return this.api.get<Pagina<ProyectoApi>>(API.PROYECTOS.LISTADO, parametros).pipe(
            map(p => ({ ...p, content: p.content.map(aProyecto) }))
        );
    }

    /** Sin cache: el formulario debe editar lo ultimo guardado. */
    public obtener(idProyecto: number): Observable<Proyecto> {
        return this.api.get<ProyectoApi>(API.PROYECTOS.DETALLE(idProyecto), {}, { cache: false }).pipe(map(aProyecto));
    }

    /** Las cuentas del equipo con correo (menos la propia), para ponerlas en copia. */
    public equipo(): Observable<Integrante[]> {
        return this.api.get<IntegranteApi[]>(API.PROYECTOS.EQUIPO).pipe(map(l => l.map(aIntegrante)));
    }

    public registrar(solicitud: SolicitudProyecto): Observable<Proyecto> {
        return this.api.mutar<ProyectoApi>('POST', API.PROYECTOS.LISTADO, aSolicitudApi(solicitud)).pipe(map(r => aProyecto(this.conDatos(r.data))));
    }

    public actualizar(idProyecto: number, solicitud: SolicitudProyecto): Observable<Proyecto> {
        return this.api.mutar<ProyectoApi>('PUT', API.PROYECTOS.DETALLE(idProyecto), aSolicitudApi(solicitud)).pipe(map(r => aProyecto(this.conDatos(r.data))));
    }

    public cambiarPausa(idProyecto: number, pausado: boolean): Observable<Proyecto> {
        return this.api.mutar<ProyectoApi>('PATCH', API.PROYECTOS.PAUSA(idProyecto, pausado)).pipe(map(r => aProyecto(this.conDatos(r.data))));
    }

    public darDeBaja(idProyecto: number): Observable<string> {
        return this.api.mutar<null>('DELETE', API.PROYECTOS.DETALLE(idProyecto)).pipe(map(r => r.businessMessage));
    }

    private conDatos(data: ProyectoApi | null): ProyectoApi {
        if (!data) throw new ErrorApi('La respuesta no trajo el proyecto.', 502, 'INVALID_RESPONSE', 'contrato');
        return data;
    }
}
