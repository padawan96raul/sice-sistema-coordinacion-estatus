import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { ApiTableroService, ErrorApi, Pagina, TAMANO_MAXIMO } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { aCuenta, aSolicitudApi, Cuenta, CuentaApi, SolicitudCuenta } from './cuenta.model';

/** Cuentas de SICE (solo jefe). Lee con ApiTableroService y escribe con `mutar`, que invalida el caché. */
@Injectable({
    providedIn: 'root',
})
export class CuentasApiService {

    private readonly api = inject(ApiTableroService);

    /** mssice-cuentas pagina con `pagina` (base cero) y `tamano` (tope 200). Primero vienen las pendientes. */
    public listar(busqueda: string | null, pagina = 0, tamano = 20): Observable<Pagina<Cuenta>> {
        const parametros = { busqueda: busqueda?.trim() || null, pagina, tamano: Math.min(tamano, TAMANO_MAXIMO) };
        return this.api.get<Pagina<CuentaApi>>(API.CUENTAS.LISTADO, parametros).pipe(
            map(p => ({ ...p, content: p.content.map(aCuenta) }))
        );
    }

    public registrar(solicitud: SolicitudCuenta): Observable<Cuenta> {
        return this.api.mutar<CuentaApi>('POST', API.CUENTAS.LISTADO, aSolicitudApi(solicitud, true)).pipe(map(r => aCuenta(this.conDatos(r.data))));
    }

    /** `aprobar` quita la marca de pendiente (cuentas cargadas de la 4.13 o altas por aprobar). */
    public actualizar(idCuenta: number, solicitud: SolicitudCuenta, aprobar = false): Observable<Cuenta> {
        return this.api.mutar<CuentaApi>('PUT', API.CUENTAS.DETALLE(idCuenta), aSolicitudApi(solicitud, false, aprobar)).pipe(map(r => aCuenta(this.conDatos(r.data))));
    }

    /** Solo modo local: contraseña temporal nueva (desbloquea la cuenta). Viene en `contrasenaTemporal`. */
    public restablecerContrasena(idCuenta: number): Observable<Cuenta> {
        return this.api.mutar<CuentaApi>('POST', API.CUENTAS.CONTRASENA(idCuenta)).pipe(map(r => aCuenta(this.conDatos(r.data))));
    }

    public darDeBaja(idCuenta: number): Observable<string> {
        return this.api.mutar<null>('DELETE', API.CUENTAS.DETALLE(idCuenta)).pipe(map(r => r.businessMessage));
    }

    private conDatos(data: CuentaApi | null): CuentaApi {
        if (!data) throw new ErrorApi('La respuesta no trajo la cuenta.', 502, 'INVALID_RESPONSE', 'contrato');
        return data;
    }
}
