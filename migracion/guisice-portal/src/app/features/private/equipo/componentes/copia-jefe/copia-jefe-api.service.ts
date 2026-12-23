import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { ApiTableroService } from '../../../../../core/api/api-tablero.service';
import { API } from '../../../../../shared/constants/api';
import { CopiaJefeApi } from './copia-jefe.model';

/** Sin caché: lo que guarda el jefe cambia los CC del siguiente correo. */
@Injectable({ providedIn: 'root' })
export class CopiaJefeApiService {
    private readonly api = inject(ApiTableroService);

    public consultar(): Observable<CopiaJefeApi> {
        return this.api.get<CopiaJefeApi>(API.ENVIOS.COPIA_JEFE, {}, { cache: false });
    }

    public guardar(indActiva: boolean, refPara: string): Observable<{ mensaje: string; vista: CopiaJefeApi | null }> {
        return this.api
            .mutar<CopiaJefeApi>('PUT', API.ENVIOS.COPIA_JEFE, { ind_activa: indActiva, ref_para: refPara })
            .pipe(map(r => ({ mensaje: r.businessMessage, vista: r.data ?? null })));
    }
}
