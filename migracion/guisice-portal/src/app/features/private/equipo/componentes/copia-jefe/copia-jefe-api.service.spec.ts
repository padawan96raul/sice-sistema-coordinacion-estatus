import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { API } from '../../../../../shared/constants/api';
import { CopiaJefeApiService } from './copia-jefe-api.service';

describe('CopiaJefeApiService', () => {
    let servicio: CopiaJefeApiService;
    let http: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
        servicio = TestBed.inject(CopiaJefeApiService);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('consulta con GET y entrega data', () => {
        let ok = false;
        servicio.consultar().subscribe(v => (ok = v.ind_activa));
        const req = http.expectOne(API.ENVIOS.COPIA_JEFE);
        expect(req.request.method).toBe('GET');
        req.flush({ success: true, code: 200, businessMessage: 'Consulta exitosa.', data: { ind_activa: true, destinatarios: [], avisos: [] } });
        expect(ok).toBeTrue();
    });

    it('guarda con PUT en snake_case y un success:false llega como error', () => {
        let error: unknown;
        servicio.guardar(false, 'jefa.demo@ejemplo.mx').subscribe({ error: e => (error = e) });
        const req = http.expectOne(API.ENVIOS.COPIA_JEFE);
        expect(req.request.method).toBe('PUT');
        expect(req.request.body).toEqual({ ind_activa: false, ref_para: 'jefa.demo@ejemplo.mx' });
        req.flush({ success: false, code: 400, businessMessage: 'No son correos válidos.', errorCode: 'CORREO_INVALIDO', data: null });
        expect(error).toBeDefined();
    });
});
