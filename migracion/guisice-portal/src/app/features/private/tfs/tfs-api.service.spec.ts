import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { TfsApiService } from './tfs-api.service';
import { ResumenTfsApi } from './tfs.model';

const RESUMEN: ResumenTfsApi = {
    id_proyecto: 3, nom_proyecto: 'Cartillas (demo)', ref_consulta_url: null, ref_enlace_tfs: null, stp_ultima_sync: null,
    des_error_sync: null, ind_tfs_habilitado: true,
    conteos: [{ cve_tipo_item_tfs: 'hallazgo', des_tipo_item_tfs: 'Hallazgos', num_elementos: 3, stp_ultima_carga: '2026-12-18T10:00:00-06:00' }],
};

describe('TfsApiService', () => {
    let servicio: TfsApiService;
    let http: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
        servicio = TestBed.inject(TfsApiService);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('lee el resumen y lo mapea desde snake_case', () => {
        let numHallazgos: number | undefined;
        servicio.resumen(3).subscribe(r => (numHallazgos = r.conteos[0].numElementos));
        const req = http.expectOne(API.TFS.RESUMEN(3));
        expect(req.request.method).toBe('GET');
        req.flush({ success: true, code: 200, businessMessage: '', data: RESUMEN });
        expect(numHallazgos).toBe(3);
    });

    it('pide elementos con tipo, pagina y tamano sin pasar de 200', () => {
        let titulo: string | null | undefined;
        servicio.elementos(3, 'tarea', 1, 5000).subscribe(p => (titulo = p.content[0].titulo));
        const req = http.expectOne(r => r.url === API.TFS.ELEMENTOS(3));
        expect(req.request.params.get('tipo')).toBe('tarea');
        expect(req.request.params.get('pagina')).toBe('1');
        expect(req.request.params.get('tamano')).toBe('200');
        req.flush({ success: true, code: 200, businessMessage: '', data: { content: [{ id_item_tfs: 9, cve_tipo_item_tfs: 'tarea', num_item_tfs: 501, des_titulo: 'Preparar datos (demo)' }], totalElements: 1 } });
        expect(titulo).toBe('Preparar datos (demo)');
    });

    it('guarda la configuracion con PUT, sin espacios y con vacios como null', () => {
        servicio.configurar(3, ' https://tfs.ejemplo.mx/c/p/_queries/query/1 ', '  ').subscribe();
        const req = http.expectOne(API.TFS.CONFIGURACION(3));
        expect(req.request.method).toBe('PUT');
        expect(req.request.body).toEqual({ ref_consulta_url: 'https://tfs.ejemplo.mx/c/p/_queries/query/1', ref_enlace_tfs: null });
        req.flush({ success: true, code: 200, businessMessage: 'ok', data: RESUMEN });
    });

    it('importa un archivo en multipart con tipo y archivo, y devuelve el mensaje del back', () => {
        let mensaje: string | undefined;
        let cargados: number | undefined;
        const archivo = new File(['ID,Title\n1,Uno'], 'hallazgos.csv', { type: 'text/csv' });
        servicio.importar(3, 'hallazgo', { archivo }).subscribe(c => { mensaje = c.mensaje; cargados = c.resultado?.numCargados; });

        const req = http.expectOne(API.TFS.IMPORTAR(3));
        expect(req.request.method).toBe('POST');
        const cuerpo = req.request.body as FormData;
        expect(cuerpo instanceof FormData).toBeTrue();
        expect(cuerpo.get('tipo')).toBe('hallazgo');
        expect((cuerpo.get('archivo') as File).name).toBe('hallazgos.csv');
        expect(cuerpo.has('texto')).toBeFalse();
        req.flush({ success: true, code: 200, businessMessage: 'Se cargaron 1 hallazgos desde hallazgos.csv.',
            data: { cve_tipo_item_tfs: 'hallazgo', num_cargados: 1, num_omitidos: 0, columnas: { tfs_id: 'ID', titulo: 'Title' } } });

        expect(mensaje).toBe('Se cargaron 1 hallazgos desde hallazgos.csv.');
        expect(cargados).toBe(1);
    });

    it('importa texto pegado sin archivo', () => {
        servicio.importar(3, 'hu', { texto: 'ID\tTitle\n7\tHU (demo)' }).subscribe();
        const req = http.expectOne(API.TFS.IMPORTAR(3));
        const cuerpo = req.request.body as FormData;
        expect(cuerpo.get('texto')).toContain('HU (demo)');
        expect(cuerpo.has('archivo')).toBeFalse();
        req.flush({ success: true, code: 200, businessMessage: 'ok', data: { cve_tipo_item_tfs: 'hu', num_cargados: 1 } });
    });

    it('convierte un success:false de la sincronizacion en ErrorApi con su codigo', () => {
        let error: ErrorApi | undefined;
        servicio.sincronizar(3).subscribe({ error: (e: ErrorApi) => (error = e) });
        const req = http.expectOne(API.TFS.SINCRONIZAR(3));
        expect(req.request.method).toBe('POST');
        req.flush({ success: false, code: 409, errorCode: 'SIN_CONSULTA_TFS', businessMessage: 'El proyecto no tiene consulta de TFS.', data: null });
        expect(error instanceof ErrorApi).toBeTrue();
        expect(error?.message).toBe('El proyecto no tiene consulta de TFS.');
        expect(error?.errorCode).toBe('SIN_CONSULTA_TFS');
    });

    it('lee la sincronizacion automatica sin cache y guarda los minutos con PUT', () => {
        let minutos: number | undefined;
        servicio.sincronizacionAutomatica().subscribe(v => (minutos = v.num_minutos));
        http.expectOne(API.TFS.SINCRONIZACION).flush({ success: true, code: 200, businessMessage: '', data: { num_minutos: 60 } });
        expect(minutos).toBe(60);

        let mensaje: string | undefined;
        servicio.guardarSincronizacionAutomatica(15).subscribe(r => (mensaje = r.mensaje));
        const req = http.expectOne(API.TFS.SINCRONIZACION);
        expect(req.request.method).toBe('PUT');
        expect(req.request.body).toEqual({ num_minutos: 15 });
        req.flush({ success: true, code: 200, businessMessage: 'Guardado.', data: { num_minutos: 15 } });
        expect(mensaje).toBe('Guardado.');
    });

    it('un success:false al guardar los minutos llega como ErrorApi con su codigo', () => {
        let error: ErrorApi | undefined;
        servicio.guardarSincronizacionAutomatica(5000).subscribe({ error: (e: ErrorApi) => (error = e) });
        http.expectOne(API.TFS.SINCRONIZACION).flush({ success: false, code: 400, businessMessage: 'Los minutos deben ser…', errorCode: 'MINUTOS_INVALIDOS', data: null });
        expect(error?.errorCode).toBe('MINUTOS_INVALIDOS');
    });
});
