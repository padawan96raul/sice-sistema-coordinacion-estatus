import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { ApiTableroService } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { PlantillaApi } from './plantilla.model';

/** Plantillas del equipo. Sin caché: el jefe las cambia y el operativo debe ver la última al aplicarla. */
@Injectable({ providedIn: 'root' })
export class PlantillasApiService {

    private readonly api = inject(ApiTableroService);

    public listar(): Observable<PlantillaApi[]> {
        return this.api.get<PlantillaApi[]>(API.PROYECTOS.PLANTILLAS, {}, { cache: false });
    }

    public guardar(p: PlantillaApi): Observable<string> {
        const { id_plantilla_correo: id, ...cuerpo } = p;
        const peticion = id
            ? this.api.mutar<PlantillaApi>('PUT', API.PROYECTOS.PLANTILLA(id), cuerpo)
            : this.api.mutar<PlantillaApi>('POST', API.PROYECTOS.PLANTILLAS, cuerpo);
        return peticion.pipe(map(r => r.businessMessage));
    }

    public darDeBaja(id: number): Observable<string> {
        return this.api.mutar<null>('DELETE', API.PROYECTOS.PLANTILLA(id)).pipe(map(r => r.businessMessage));
    }
}
