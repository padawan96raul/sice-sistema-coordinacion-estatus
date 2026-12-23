import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { AvanceApiService } from './avance-api.service';
import { AvanceApi } from './avance.model';

export const AVANCE: AvanceApi = {
    des_titulo: 'Sprint 4 (demo)',
    ejecucion: {
        ind_mostrar: true, cve_modo_total: 'promedio', num_identificados: 40,
        filas: [{ nom_fila: 'HU-01 (demo)', num_total: 8, num_exitosos: 5, num_fallidos: 0, num_pendientes: null, des_observacion: '' }],
    },
    resumen: {
        ind_mostrar: true, des_titulo: '',
        actividades: [
            { nom_actividad: 'Análisis', por_avance: 98.8, num_peso: 10, cve_fuente: 'manual' },
            { nom_actividad: 'Ejecución', por_avance: 0, num_peso: 60, cve_fuente: 'ejecucion' },
        ],
    },
    enlaces: { ind_mostrar: false, lista: [{ des_texto: 'Sprint:', ref_url: '' }], des_recordatorio: 'Recuerda (demo)' },
    des_nota: 'Sin bloqueos (demo).',
    ind_capturado: true,
    ind_editable: true,
    calculo: {
        filas: [{ num_pendientes: 3, por_ejecucion: 62 }],
        totales: { num_total: 8, num_exitosos: 5, num_fallidos: 0, num_pendientes: 3, por_ejecucion: 62, num_identificados: 40, por_diseno: 20 },
        actividades: [98.8, 62],
        por_total_reportar: 66.83,
        ind_ejecucion_en_correo: true, ind_resumen_en_correo: true, ind_enlaces_en_correo: false,
    },
};

describe('AvanceApiService', () => {
    let servicio: AvanceApiService;
    let http: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
        servicio = TestBed.inject(AvanceApiService);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('consulta el avance con GET', () => {
        let titulo: string | undefined;
        servicio.consultar(3).subscribe(a => (titulo = a.des_titulo));
        const req = http.expectOne(API.ENVIOS.AVANCE(3));
        expect(req.request.method).toBe('GET');
        req.flush({ success: true, code: 200, businessMessage: '', data: AVANCE });
        expect(titulo).toBe('Sprint 4 (demo)');
    });

    it('guarda con PUT el cuerpo completo y devuelve lo recalculado', () => {
        let mensaje: string | undefined;
        let total: number | undefined;
        servicio.guardar(3, AVANCE).subscribe(r => { mensaje = r.mensaje; total = r.avance.calculo?.por_total_reportar; });
        const req = http.expectOne(API.ENVIOS.AVANCE(3));
        expect(req.request.method).toBe('PUT');
        expect(req.request.body.ejecucion.filas[0].nom_fila).toBe('HU-01 (demo)');
        req.flush({ success: true, code: 200, businessMessage: 'Avance guardado (demo).', data: AVANCE });
        expect(mensaje).toBe('Avance guardado (demo).');
        expect(total).toBe(66.83);
    });

    it('un success false llega como ErrorApi con su código', () => {
        let error: ErrorApi | undefined;
        servicio.guardar(3, AVANCE).subscribe({ error: e => (error = e) });
        http.expectOne(API.ENVIOS.AVANCE(3)).flush({ success: false, code: 400, errorCode: 'AVANCE_INVALIDO', businessMessage: 'Renglón 1 (demo)', data: null });
        expect(error).toEqual(jasmine.any(ErrorApi));
        expect(error?.message).toBe('Renglón 1 (demo)');
    });

    it('descarga el formato con GET como archivo y toma el nombre del Content-Disposition', () => {
        let nombre: string | undefined;
        servicio.descargarFormato(3).subscribe(a => (nombre = a.nombre));
        const req = http.expectOne(API.ENVIOS.AVANCE_FORMATO(3));
        expect(req.request.method).toBe('GET');
        expect(req.request.responseType).toBe('blob');
        req.flush(new Blob(['PK']), { headers: { 'Content-Disposition': "attachment; filename*=UTF-8''Formato_ejecucion_CP_M%C3%A9dico.xlsx" } });
        expect(nombre).toBe('Formato_ejecucion_CP_Médico.xlsx');
    });

    it('carga el Excel como multipart en el campo «archivo» y devuelve lo recalculado', () => {
        let mensaje: string | undefined;
        const archivo = new File(['x'], 'ejecucion.xlsx');
        servicio.cargarFormato(3, archivo).subscribe(r => (mensaje = r.mensaje));
        const req = http.expectOne(API.ENVIOS.AVANCE_EXCEL(3));
        expect(req.request.method).toBe('POST');
        expect(req.request.body instanceof FormData).toBeTrue();
        expect((req.request.body as FormData).get('archivo')).toEqual(jasmine.any(File));
        req.flush({ success: true, code: 200, businessMessage: 'Se cargaron 1 fila(s) (demo).', data: AVANCE });
        expect(mensaje).toBe('Se cargaron 1 fila(s) (demo).');
    });
});
