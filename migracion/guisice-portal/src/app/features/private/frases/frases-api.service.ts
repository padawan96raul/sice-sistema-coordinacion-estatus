import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { ApiTableroService } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { FrasesApi } from './frases.model';

/** Lectura sin caché: lo que guarda el jefe lo ve al momento. La escritura va con `mutar`, que además invalida el caché. */
@Injectable({ providedIn: 'root' })
export class FrasesApiService {
    private readonly api = inject(ApiTableroService);

    public consultar(): Observable<FrasesApi> {
        return this.api.get<FrasesApi>(API.ENVIOS.FRASES, {}, { cache: false });
    }

    public guardar(frases: Pick<FrasesApi, 'tarea' | 'observacion' | 'nota'>): Observable<{ mensaje: string; frases: FrasesApi | null }> {
        return this.api.mutar<FrasesApi>('PUT', API.ENVIOS.FRASES, frases).pipe(map(r => ({ mensaje: r.businessMessage, frases: r.data ?? null })));
    }
}
