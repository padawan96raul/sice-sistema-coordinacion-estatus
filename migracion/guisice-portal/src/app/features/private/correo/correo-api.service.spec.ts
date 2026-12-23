import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { CorreoApiService } from './correo-api.service';
import { CorreoApi } from './correo.model';

const CORREO: CorreoApi = {
    id_proyecto: 3, nom_proyecto: 'Cartillas (demo)', des_asunto: 'Estatus semanal (demo)', ref_para: ['lider.demo@ejemplo.mx'],
    ref_cc: ['jefa.demo@ejemplo.mx'], des_html: '<p>Hola</p>', des_texto: 'Hola', ind_sin_cambios: false, ind_smtp_habilitado: false,
    des_avisos: ['Tu cuenta no tiene firma.'],
};

describe('CorreoApiService', () => {
    let servicio: CorreoApiService;
    let http: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
        servicio = TestBed.inject(CorreoApiService);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('lee la vista previa y la mapea desde snake_case', () => {
        let para: string[] | undefined;
        let smtp: boolean | undefined;
        servicio.vistaPrevia(3).subscribe(c => { para = c.para; smtp = c.isSmtpHabilitado; });
        const req = http.expectOne(API.ENVIOS.VISTA_PREVIA(3));
        expect(req.request.method).toBe('GET');
        req.flush({ success: true, code: 200, businessMessage: '', data: CORREO });
        expect(para).toEqual(['lider.demo@ejemplo.mx']);
        expect(smtp).toBeFalse();
    });

    it('envía con POST e ind_solo_a_mi, y devuelve el mensaje del back', () => {
        let mensaje: string | undefined;
        servicio.enviar(3, true).subscribe(m => (mensaje = m));
        const req = http.expectOne(API.ENVIOS.ENVIAR(3));
        expect(req.request.method).toBe('POST');
        expect(req.request.body).toEqual({ ind_solo_a_mi: true });
        req.flush({ success: true, code: 200, businessMessage: 'Se envió la prueba (demo).', data: null });
        expect(mensaje).toBe('Se envió la prueba (demo).');
    });

    it('un 409 al enviar llega como ErrorApi con su código', () => {
        let error: ErrorApi | undefined;
        servicio.enviar(3, false).subscribe({ error: e => (error = e) });
        http.expectOne(API.ENVIOS.ENVIAR(3)).flush(
            { success: false, code: 409, errorCode: 'SIN_DESTINATARIOS', businessMessage: 'El proyecto no tiene destinatarios.', data: null },
            { status: 409, statusText: 'Conflict' });
        expect(error?.errorCode).toBe('SIN_DESTINATARIOS');
        expect(error?.message).toBe('El proyecto no tiene destinatarios.');
    });

    it('pide el historial del proyecto con página y tamaño sin pasar de 200', () => {
        let estado: string | undefined;
        servicio.historial(3, 2, 5000).subscribe(p => (estado = p.content[0].cveEstado));
        const req = http.expectOne(r => r.url === API.ENVIOS.HISTORIAL);
        expect(req.request.params.get('idProyecto')).toBe('3');
        expect(req.request.params.get('pagina')).toBe('2');
        expect(req.request.params.get('tamano')).toBe('200');
        req.flush({ success: true, code: 200, businessMessage: '', data: { content: [{ id_envio: 1, cve_estado_envio: 'borrador', stp_envio: '2026-12-21T15:00:00Z' }], totalElements: 1 } });
        expect(estado).toBe('borrador');
    });
});
