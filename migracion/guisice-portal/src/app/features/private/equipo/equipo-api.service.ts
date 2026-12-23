import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { ApiTableroService, Pagina, TAMANO_MAXIMO } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { ConfiguracionResumenJefe, Evaluacion, FiltroIncidencias, FiltrosIncidencia, Incidencia, Opinion, ResumenEquipo, Semana, VistaResumenJefe } from './equipo.model';

/**
 * Tablero del equipo y evaluaciones (mssice-equipo). Las lecturas van sin caché: las alertas dependen de lo que se
 * capture, se descargue o se envíe en otras pantallas, y un dato de hace cinco minutos puede decir «sin cambios» de más.
 */
@Injectable({
    providedIn: 'root',
})
export class EquipoApiService {

    private readonly api = inject(ApiTableroService);

    public resumen(): Observable<ResumenEquipo> {
        return this.api.get<ResumenEquipo>(API.EQUIPO.RESUMEN, {}, { cache: false });
    }

    /** Hallazgos abiertos, de mayor a menor severidad. `pagina` base cero; el micro recorta `tamano` a 200. */
    public incidencias(filtro: FiltroIncidencias, pagina = 0, tamano = 20): Observable<Pagina<Incidencia>> {
        const parametros = { ...filtro, pagina, tamano: Math.min(tamano, TAMANO_MAXIMO) };
        return this.api.get<Pagina<Incidencia>>(API.EQUIPO.INCIDENCIAS, parametros, { cache: false });
    }

    public filtrosIncidencias(): Observable<FiltrosIncidencia> {
        return this.api.get<FiltrosIncidencia>(API.EQUIPO.FILTROS_INCIDENCIAS, {}, { cache: false });
    }

    public semanas(idProyecto: number): Observable<Semana[]> {
        return this.api.get<Semana[]>(API.EQUIPO.SEMANAS(idProyecto), {}, { cache: false });
    }

    public opinar(cvePantalla: string, opinion: Opinion, comentario: string): Observable<string> {
        return this.api.mutar<null>('POST', API.EVALUACIONES.LISTADO, {
            cve_pantalla: cvePantalla, cve_opinion: opinion, des_comentario: comentario.trim() || null,
        }).pipe(map(r => r.businessMessage));
    }

    /** Solo el jefe; a un operativo el micro le responde 403. */
    public evaluaciones(pantalla: string | null, pagina = 0, tamano = 20): Observable<Pagina<Evaluacion>> {
        return this.api.get<Pagina<Evaluacion>>(API.EVALUACIONES.LISTADO, { pantalla, pagina, tamano: Math.min(tamano, TAMANO_MAXIMO) }, { cache: false });
    }

    /** El resumen como saldría hoy. Solo el jefe; a un operativo el micro le responde 403. */
    public resumenJefe(): Observable<VistaResumenJefe> {
        return this.api.get<VistaResumenJefe>(API.EQUIPO.RESUMEN_JEFE, {}, { cache: false });
    }

    /** Envía el resumen ahora por el relay. Devuelve el mensaje del micro («Resumen enviado a …»). */
    public enviarResumenJefe(): Observable<string> {
        return this.api.mutar<null>('POST', API.EQUIPO.ENVIAR_RESUMEN_JEFE).pipe(map(r => r.businessMessage));
    }

    /** Guarda los parámetros resumen_* (solo jefe). */
    public configurarResumenJefe(configuracion: ConfiguracionResumenJefe): Observable<string> {
        return this.api.mutar<null>('PUT', API.EQUIPO.CONFIGURACION_RESUMEN_JEFE, configuracion).pipe(map(r => r.businessMessage));
    }
}
