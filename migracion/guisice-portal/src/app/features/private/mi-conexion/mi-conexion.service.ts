import { inject, Injectable, signal } from '@angular/core';
import { map, Observable, tap } from 'rxjs';
import { ApiTableroService } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { ConexionApi } from './mi-conexion.model';

/**
 * «Mi conexión»: la contraseña del Instituto con que SICE entra a TFS y al correo a nombre de la persona (decisión del
 * 22/12/2026). El estado es una señal que comparten la pantalla y el aviso del layout, y va sin caché: TFS o el correo pueden
 * marcarla como rechazada en cualquier momento.
 */
@Injectable({ providedIn: 'root' })
export class MiConexionService {
    private readonly api = inject(ApiTableroService);

    public readonly estado = signal<ConexionApi | null>(null);

    public consultar(): Observable<ConexionApi> {
        return this.api.get<ConexionApi>(API.MI_CONEXION, {}, { cache: false, spinner: false }).pipe(tap(e => this.estado.set(e)));
    }

    /** La contraseña viaja solo en este PUT (HTTPS en OpenShift); el micro la guarda cifrada. */
    public guardar(refUsuario: string, password: string): Observable<string> {
        return this.api.mutar<ConexionApi>('PUT', API.MI_CONEXION, { ref_usuario: refUsuario, password }).pipe(
            tap(r => { if (r.data) this.estado.set(r.data); }),
            map(r => r.businessMessage));
    }

    /** «Quitar mi contraseña»: el micro la borra (misma baja que al dar de baja la cuenta) y la vuelve a pedir. */
    public quitar(): Observable<string> {
        return this.api.mutar<ConexionApi>('DELETE', API.MI_CONEXION).pipe(
            tap(r => { if (r.data) this.estado.set(r.data); }),
            map(r => r.businessMessage));
    }
}
