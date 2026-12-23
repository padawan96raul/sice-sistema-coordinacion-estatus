import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { EquipoApiService } from './equipo-api.service';

describe('EquipoApiService', () => {
    let servicio: EquipoApiService;
    let http: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
        servicio = TestBed.inject(EquipoApiService);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('lee el resumen con GET y entrega data', () => {
        let horas: number | undefined;
        servicio.resumen().subscribe(r => (horas = r.num_aviso_horas));
        const req = http.expectOne(API.EQUIPO.RESUMEN);
        expect(req.request.method).toBe('GET');
        req.flush({ success: true, code: 200, businessMessage: '', data: { num_aviso_horas: 48 } });
        expect(horas).toBe(48);
    });

    it('un success false con 200 llega como ErrorApi', () => {
        let error: ErrorApi | undefined;
        servicio.resumen().subscribe({ error: e => (error = e) });
        http.expectOne(API.EQUIPO.RESUMEN).flush({ success: false, code: 200, businessMessage: 'No se pudo consultar (demo).', data: null });
        expect(error).toBeInstanceOf(ErrorApi);
        expect(error?.message).toBe('No se pudo consultar (demo).');
    });

    it('manda los filtros de hallazgos, omite los vacíos y no pide más de 200', () => {
        servicio.incidencias({ cveCuenta: 'ana.demo', idProyecto: 3, severidad: undefined }, 1, 5000).subscribe();
        const req = http.expectOne(r => r.url === API.EQUIPO.INCIDENCIAS);
        expect(req.request.params.get('cveCuenta')).toBe('ana.demo');
        expect(req.request.params.get('idProyecto')).toBe('3');
        expect(req.request.params.has('severidad')).toBeFalse();
        expect(req.request.params.get('pagina')).toBe('1');
        expect(req.request.params.get('tamano')).toBe('200');
        req.flush({ success: true, code: 200, businessMessage: '', data: { content: [], totalElements: 0, pageNumber: 1, last: true } });
    });

    it('la tendencia de un proyecto ajeno llega como 404', () => {
        let error: ErrorApi | undefined;
        servicio.semanas(3).subscribe({ error: e => (error = e) });
        http.expectOne(API.EQUIPO.SEMANAS(3)).flush(
            { success: false, code: 404, errorCode: 'RESOURCE_NOT_FOUND', businessMessage: 'No existe el proyecto 3.', data: null },
            { status: 404, statusText: 'Not Found' });
        expect(error?.message).toBe('No existe el proyecto 3.');
    });

    it('opina con POST en snake_case y un comentario en blanco va como null', () => {
        let mensaje: string | undefined;
        servicio.opinar('equipo', 'mejorar', '   ').subscribe(m => (mensaje = m));
        const req = http.expectOne(API.EVALUACIONES.LISTADO);
        expect(req.request.method).toBe('POST');
        expect(req.request.body).toEqual({ cve_pantalla: 'equipo', cve_opinion: 'mejorar', des_comentario: null });
        req.flush({ success: true, code: 200, businessMessage: 'Gracias: se guardó tu opinión.', data: null });
        expect(mensaje).toBe('Gracias: se guardó tu opinión.');
    });

    it('enviar el resumen al jefe es un POST y entrega el mensaje del micro', () => {
        let mensaje = '';
        servicio.enviarResumenJefe().subscribe(m => (mensaje = m));
        const req = http.expectOne(API.EQUIPO.ENVIAR_RESUMEN_JEFE);
        expect(req.request.method).toBe('POST');
        req.flush({ success: true, code: 200, businessMessage: 'Resumen enviado a jefa.demo@ejemplo.mx.', data: null });
        expect(mensaje).toBe('Resumen enviado a jefa.demo@ejemplo.mx.');
    });

    it('la configuración del resumen va por PUT con el cuerpo en snake_case', () => {
        servicio.configurarResumenJefe({ ind_activo: true, num_dias: [4], ref_hora: '19:00', ref_para: null }).subscribe();
        const req = http.expectOne(API.EQUIPO.CONFIGURACION_RESUMEN_JEFE);
        expect(req.request.method).toBe('PUT');
        expect(req.request.body).toEqual({ ind_activo: true, num_dias: [4], ref_hora: '19:00', ref_para: null });
        req.flush({ success: true, code: 200, businessMessage: 'Se guardó la configuración del resumen.', data: null });
    });
});
