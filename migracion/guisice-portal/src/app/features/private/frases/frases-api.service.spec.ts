import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { FrasesApiService } from './frases-api.service';

describe('FrasesApiService', () => {
    let servicio: FrasesApiService;
    let http: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
        servicio = TestBed.inject(FrasesApiService);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('consulta con GET y guarda las tres listas con PUT', () => {
        let tareas: string[] = [];
        servicio.consultar().subscribe(f => (tareas = f.tarea));
        const get = http.expectOne(API.ENVIOS.FRASES);
        expect(get.request.method).toBe('GET');
        get.flush({ success: true, code: 200, businessMessage: '', data: { tarea: ['UX'], observacion: [], nota: [] } });
        expect(tareas).toEqual(['UX']);

        let mensaje = '';
        servicio.guardar({ tarea: ['UX'], observacion: ['Sin bloqueos'], nota: [] }).subscribe(r => (mensaje = r.mensaje));
        const put = http.expectOne(API.ENVIOS.FRASES);
        expect(put.request.method).toBe('PUT');
        expect(put.request.body).toEqual({ tarea: ['UX'], observacion: ['Sin bloqueos'], nota: [] });
        put.flush({ success: true, code: 200, businessMessage: 'Frases guardadas.', data: null });
        expect(mensaje).toBe('Frases guardadas.');
    });

    it('un success false llega como ErrorApi con el mensaje del micro', () => {
        let error: ErrorApi | undefined;
        servicio.guardar({ tarea: [], observacion: [], nota: [] }).subscribe({ error: e => (error = e) });
        http.expectOne(API.ENVIOS.FRASES).flush({ success: false, code: 400, businessMessage: 'Tareas: admite hasta 100 frases.', errorCode: 'FRASES_INVALIDAS', data: null });
        expect(error).toEqual(jasmine.any(ErrorApi));
        expect(error?.message).toBe('Tareas: admite hasta 100 frases.');
    });
});
