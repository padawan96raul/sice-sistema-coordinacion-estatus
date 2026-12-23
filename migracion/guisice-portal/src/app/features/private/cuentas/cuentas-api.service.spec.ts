import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { CuentaApi } from './cuenta.model';
import { CuentasApiService } from './cuentas-api.service';

const CUENTA: CuentaApi = {
    id_cuenta: 4, cve_cuenta: 'luis.demo', nom_cuenta: 'Luis (demo)', ref_correo: 'luis.demo@ejemplo.mx',
    cve_rol: 'operativo', des_rol: 'Operativo', ind_pendiente: true, stp_ultimo_acceso: null,
};

describe('CuentasApiService', () => {
    let servicio: CuentasApiService;
    let http: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
        servicio = TestBed.inject(CuentasApiService);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('lista con pagina y tamano, con tope de 200, y mapea snake_case', () => {
        let pendiente: boolean | undefined;
        servicio.listar(' luis ', 1, 9999).subscribe(p => (pendiente = p.content[0].isPendiente));
        const req = http.expectOne(r => r.url === API.CUENTAS.LISTADO);
        expect(req.request.method).toBe('GET');
        expect(req.request.params.get('busqueda')).toBe('luis');
        expect(req.request.params.get('pagina')).toBe('1');
        expect(req.request.params.get('tamano')).toBe('200');
        req.flush({ success: true, code: 200, businessMessage: '', data: { content: [CUENTA], totalElements: 1, pageNumber: 1, last: true } });
        expect(pendiente).toBeTrue();
    });

    it('el alta manda el usuario en minúsculas y sin espacios, y el correo vacío como null', () => {
        servicio.registrar({ usuario: ' Luis.Demo ', nombre: ' Luis (demo) ', correo: '  ', cveRol: 'operativo' }).subscribe();
        const req = http.expectOne(API.CUENTAS.LISTADO);
        expect(req.request.method).toBe('POST');
        expect(req.request.body).toEqual({ cve_cuenta: 'luis.demo', nom_cuenta: 'Luis (demo)', ref_correo: null, cve_rol: 'operativo' });
        req.flush({ success: true, code: 201, businessMessage: '', data: CUENTA });
    });

    it('la edición no manda el usuario de red y aprobar quita la marca de pendiente', () => {
        servicio.actualizar(4, { usuario: 'luis.demo', nombre: 'Luis (demo)', correo: 'Luis.Demo@Ejemplo.mx', cveRol: 'jefe' }, true).subscribe();
        const req = http.expectOne(API.CUENTAS.DETALLE(4));
        expect(req.request.method).toBe('PUT');
        expect(req.request.body).toEqual({ cve_cuenta: null, nom_cuenta: 'Luis (demo)', ref_correo: 'luis.demo@ejemplo.mx', cve_rol: 'jefe', ind_pendiente: false });
        req.flush({ success: true, code: 200, businessMessage: '', data: { ...CUENTA, ind_pendiente: false } });
    });

    it('da de baja con DELETE', () => {
        let mensaje: string | undefined;
        servicio.darDeBaja(4).subscribe(m => (mensaje = m));
        const req = http.expectOne(API.CUENTAS.DETALLE(4));
        expect(req.request.method).toBe('DELETE');
        req.flush({ success: true, code: 200, businessMessage: 'Eliminación exitosa.', data: null });
        expect(mensaje).toBe('Eliminación exitosa.');
    });

    it('convierte un success false en ErrorApi con el mensaje del back', () => {
        let error: ErrorApi | undefined;
        servicio.listar(null).subscribe({ error: (e: ErrorApi) => (error = e) });
        http.expectOne(r => r.url === API.CUENTAS.LISTADO).flush({ success: false, code: 409, businessMessage: 'Ya existe una cuenta.', data: null, errorCode: 'CONFLICT' });
        expect(error?.message).toBe('Ya existe una cuenta.');
    });
});
