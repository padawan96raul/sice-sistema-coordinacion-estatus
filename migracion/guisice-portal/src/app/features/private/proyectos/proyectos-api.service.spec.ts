import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ErrorApi } from '../../../core/api/api-tablero.service';
import { API } from '../../../shared/constants/api';
import { ProyectoApi, SolicitudProyecto } from './proyecto.model';
import { ProyectosApiService } from './proyectos-api.service';

const PROYECTO: ProyectoApi = {
    id_proyecto: 7, nom_proyecto: 'Nómina (demo)', cve_cuenta: 'ana.demo', nom_cuenta: 'Ana (demo)', cve_saludo: 'auto',
    ref_hora_envio: '17:30', ind_pausado: false, cve_agrupacion_caso: 'area', num_destinatarios: 1,
    destinatarios: [{ cve_tipo_destinatario: 'cc', nom_destinatario: null, ref_correo: 'copia.demo@ejemplo.mx' }],
};

const SOLICITUD: SolicitudProyecto = {
    nombre: '  Nómina (demo) ', nombreDestinatario: '', asunto: ' ', cveSaludo: 'auto', intro: '', cierre: '',
    horaEnvio: '17:30', cveAgrupacionCaso: 'area', destinatarios: [{ tipo: 'para', nombre: '', correo: ' lider.demo@ejemplo.mx ' }],
    diasEnvio: ['1', '4'], integrantes: [{ nombre: 'Beto (demo)', correo: 'beto.demo@ejemplo.mx' }],
};

describe('ProyectosApiService', () => {
    let servicio: ProyectosApiService;
    let http: HttpTestingController;

    beforeEach(() => {
        TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
        servicio = TestBed.inject(ProyectosApiService);
        http = TestBed.inject(HttpTestingController);
    });

    afterEach(() => http.verify());

    it('lista con pagina y tamano (no pageNumber) y mapea snake_case', () => {
        let nombre: string | undefined;
        servicio.listar('nóm', 2, 20).subscribe(p => (nombre = p.content[0].nombre));

        const req = http.expectOne(r => r.url === API.PROYECTOS.LISTADO);
        expect(req.request.method).toBe('GET');
        expect(req.request.params.get('busqueda')).toBe('nóm');
        expect(req.request.params.get('pagina')).toBe('2');
        expect(req.request.params.get('tamano')).toBe('20');
        expect(req.request.params.has('pageNumber')).toBeFalse();
        req.flush({ success: true, code: 200, businessMessage: '', data: { content: [PROYECTO], totalElements: 1, pageNumber: 2, last: true } });

        expect(nombre).toBe('Nómina (demo)');
    });

    it('no pide mas de 200 renglones ni manda una busqueda vacia', () => {
        servicio.listar('   ', 0, 5000).subscribe();
        const req = http.expectOne(r => r.url === API.PROYECTOS.LISTADO);
        expect(req.request.params.get('tamano')).toBe('200');
        expect(req.request.params.has('busqueda')).toBeFalse();
        req.flush({ success: true, code: 200, businessMessage: '', data: { content: [], totalElements: 0 } });
    });

    it('registra con POST y el cuerpo en snake_case, sin espacios ni textos vacios', () => {
        let id: number | undefined;
        servicio.registrar(SOLICITUD).subscribe(p => (id = p.idProyecto));

        const req = http.expectOne(API.PROYECTOS.LISTADO);
        expect(req.request.method).toBe('POST');
        expect(req.request.body.nom_proyecto).toBe('Nómina (demo)');
        expect(req.request.body.des_asunto).toBeNull();
        expect(req.request.body.ref_hora_envio).toBe('17:30');
        expect(req.request.body.destinatarios).toEqual([{ cve_tipo_destinatario: 'para', nom_destinatario: null, ref_correo: 'lider.demo@ejemplo.mx' }]);
        expect(req.request.body.dias_envio).toEqual(['1', '4']);
        expect(req.request.body.integrantes).toEqual([{ nom_integrante: 'Beto (demo)', ref_correo: 'beto.demo@ejemplo.mx' }]);
        req.flush({ success: true, code: 201, businessMessage: 'La información se guardó correctamente.', data: PROYECTO });

        expect(id).toBe(7);
    });

    it('pausa con PATCH a la ruta de pausa y da de baja con DELETE', () => {
        servicio.cambiarPausa(7, true).subscribe();
        const pausa = http.expectOne(API.PROYECTOS.PAUSA(7, true));
        expect(pausa.request.method).toBe('PATCH');
        expect(pausa.request.url).toContain('/mssice-proyectos/v1/proyectos/7/pausa?pausado=true');
        pausa.flush({ success: true, code: 200, businessMessage: '', data: { ...PROYECTO, ind_pausado: true } });

        let mensaje: string | undefined;
        servicio.darDeBaja(7).subscribe(m => (mensaje = m));
        const baja = http.expectOne(API.PROYECTOS.DETALLE(7));
        expect(baja.request.method).toBe('DELETE');
        baja.flush({ success: true, code: 200, businessMessage: 'Eliminación exitosa.', data: null });
        expect(mensaje).toBe('Eliminación exitosa.');
    });

    it('convierte un 200 con success false en ErrorApi', () => {
        let error: ErrorApi | undefined;
        servicio.listar(null).subscribe({ error: (e: ErrorApi) => (error = e) });
        http.expectOne(r => r.url === API.PROYECTOS.LISTADO).flush({ success: false, code: 404, businessMessage: 'No existe el proyecto 7.', data: null, errorCode: 'RESOURCE_NOT_FOUND' });
        expect(error?.message).toBe('No existe el proyecto 7.');
        expect(error?.code).toBe(404);
    });

    it('el detalle va sin cache: dos lecturas son dos peticiones', () => {
        servicio.obtener(7).subscribe();
        http.expectOne(API.PROYECTOS.DETALLE(7)).flush({ success: true, code: 200, businessMessage: '', data: PROYECTO });
        servicio.obtener(7).subscribe(p => expect(p.destinatarios[0].tipo).toBe('cc'));
        http.expectOne(API.PROYECTOS.DETALLE(7)).flush({ success: true, code: 200, businessMessage: '', data: PROYECTO });
    });
});
