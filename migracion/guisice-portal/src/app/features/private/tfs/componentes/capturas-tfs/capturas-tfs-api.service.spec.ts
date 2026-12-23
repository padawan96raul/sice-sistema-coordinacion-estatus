import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ErrorApi } from '../../../../../core/api/api-tablero.service';
import { API } from '../../../../../shared/constants/api';
import { CapturasTfsApiService } from './capturas-tfs-api.service';
import { CapturasTfsApi } from './capturas-tfs.model';

const VISTA: CapturasTfsApi = { dashboards: [], num_max_dashboards: 5, num_max_bytes: 5242880 };

describe('CapturasTfsApiService', () => {
    let servicio: CapturasTfsApiService;
    let http: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
        servicio = TestBed.inject(CapturasTfsApiService);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('consulta sin cache y sube la imagen como multipart con PUT', () => {
        let max: number | undefined;
        servicio.consultar(3).subscribe(v => (max = v.num_max_dashboards));
        http.expectOne(API.TFS.CAPTURAS(3)).flush({ success: true, code: 200, businessMessage: '', data: VISTA });
        expect(max).toBe(5);

        let mensaje = '';
        servicio.subirImagen(3, new File([new Uint8Array([137, 80])], 'c.png', { type: 'image/png' })).subscribe(r => (mensaje = r.mensaje));
        const req = http.expectOne(API.TFS.CAPTURA_IMAGEN(3));
        expect(req.request.method).toBe('PUT');
        expect((req.request.body as FormData).get('archivo')).toBeTruthy();
        req.flush({ success: true, code: 200, businessMessage: 'Se guardó la imagen de la consulta de TFS.', data: VISTA });
        expect(mensaje).toContain('Se guardó');
    });

    it('agrega un dashboard con título y liga sin espacios y lo quita con DELETE', () => {
        servicio.agregarDashboard(3, ' Avance ', ' https://tfs.ejemplo.mx/d ', new File(['x'], 'd.png', { type: 'image/png' })).subscribe();
        const req = http.expectOne(API.TFS.CAPTURA_DASHBOARDS(3));
        expect(req.request.method).toBe('POST');
        expect((req.request.body as FormData).get('titulo')).toBe('Avance');
        expect((req.request.body as FormData).get('url')).toBe('https://tfs.ejemplo.mx/d');
        req.flush({ success: true, code: 200, businessMessage: 'ok', data: VISTA });

        servicio.quitarDashboard(3, 9).subscribe();
        const borrar = http.expectOne(API.TFS.CAPTURA_DASHBOARD(3, 9));
        expect(borrar.request.method).toBe('DELETE');
        borrar.flush({ success: true, code: 200, businessMessage: 'ok', data: VISTA });
    });

    it('un success false llega como ErrorApi', () => {
        let error: ErrorApi | undefined;
        servicio.consultar(3).subscribe({ error: e => (error = e) });
        http.expectOne(API.TFS.CAPTURAS(3)).flush({ success: false, code: 404, businessMessage: 'No existe el proyecto 3.', errorCode: 'RESOURCE_NOT_FOUND', data: null });
        expect(error?.message).toBe('No existe el proyecto 3.');
    });
});
