import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router } from '@angular/router';
import { generalInterceptor } from './general.interceptor';
import { API } from '../../shared/constants/api';
import { ADAPTADOR_SESION } from '../auth/adaptador-sesion';
import { TokenResponse } from '../auth/autenticacion.service';
import { SesionService } from '../state-manager/elf/sesion/sesion.service';
import { SesionProps } from '../state-manager/elf/sesion/sesion.repository';
import { SpinnerService } from '../../shared/components/spinner/spinner.service';
import { ModalDialogService } from '../../shared/components/modal-dialog/modal-dialog.service';

describe('generalInterceptor: sesión y concurrencia', () => {
  let client: HttpClient; let http: HttpTestingController; let sesion: SesionService;
  let modal: jasmine.SpyObj<ModalDialogService>; let spinner: jasmine.SpyObj<SpinnerService>;
  beforeEach(() => {
    modal = jasmine.createSpyObj('ModalDialogService', ['showDialog']); spinner = jasmine.createSpyObj('SpinnerService', ['show', 'hide']);
    TestBed.configureTestingModule({ providers: [
      provideHttpClient(withInterceptors([generalInterceptor])), provideHttpClientTesting(),
      { provide: Router, useValue: { navigate: jasmine.createSpy().and.returnValue(Promise.resolve(true)) } },
      { provide: ModalDialogService, useValue: modal }, { provide: SpinnerService, useValue: spinner },
      { provide: ADAPTADOR_SESION, useValue: (token: TokenResponse) => new SesionProps({ access_token: token.accessToken, refresh_token: token.refreshToken ?? undefined, exp: Date.now() / 1000 + 300 }) },
    ] });
    client = TestBed.inject(HttpClient); http = TestBed.inject(HttpTestingController); sesion = TestBed.inject(SesionService);
    sesion.limpiarSesion(); sesion.guardarSesionProps(new SesionProps({ access_token: 'anterior', refresh_token: 'renovar', exp: Date.now() / 1000 + 60 }));
  });
  afterEach(() => { http.verify(); sesion.limpiarSesion(); });

  it('no envía el token a sitios ajenos', () => {
    client.get('https://externo.invalid/datos').subscribe();
    const request = http.expectOne('https://externo.invalid/datos');
    expect(request.request.headers.has('Authorization')).toBeFalse(); request.flush({}); expect(spinner.show).not.toHaveBeenCalled();
  });
  it('dos 401 comparten la renovación y reintentan con el nuevo token', () => {
    const resultados: unknown[] = [];
    client.get(API.PROYECTOS.LISTADO).subscribe(v => resultados.push(v)); client.get(API.CUENTAS.LISTADO).subscribe(v => resultados.push(v));
    const first = http.expectOne(API.PROYECTOS.LISTADO); const second = http.expectOne(API.CUENTAS.LISTADO);
    first.flush({}, { status: 401, statusText: 'Unauthorized' }); second.flush({}, { status: 401, statusText: 'Unauthorized' });
    const refresh = http.expectOne(API.AUTENTICACION.REFRESH); expect(refresh.request.headers.has('Authorization')).toBeFalse();
    refresh.flush({ estatus: true, respuesta: { accessToken: 'nuevo', refreshToken: 'rotado', tokenType: 'Bearer', primerAcceso: false } });
    const retry1 = http.expectOne(API.PROYECTOS.LISTADO); const retry2 = http.expectOne(API.CUENTAS.LISTADO);
    expect(retry1.request.headers.get('Authorization')).toBe('Bearer nuevo'); expect(retry2.request.headers.get('Authorization')).toBe('Bearer nuevo');
    retry1.flush({ ok: true }); retry2.flush({ ok: true }); expect(resultados.length).toBe(2); expect(modal.showDialog).not.toHaveBeenCalled();
  });
  it('un fallo de renovación termina ambas peticiones y avisa una vez', () => {
    const error = jasmine.createSpy(); client.get(API.PROYECTOS.LISTADO).subscribe({ error }); client.get(API.CUENTAS.LISTADO).subscribe({ error });
    http.expectOne(API.PROYECTOS.LISTADO).flush({}, { status: 401, statusText: 'Unauthorized' });
    http.expectOne(API.CUENTAS.LISTADO).flush({}, { status: 401, statusText: 'Unauthorized' });
    http.expectOne(API.AUTENTICACION.REFRESH).flush({}, { status: 500, statusText: 'Error' });
    expect(error).toHaveBeenCalledTimes(2); expect(sesion.obtenerTokenSesion()).toBeUndefined(); expect(modal.showDialog).toHaveBeenCalledTimes(1);
  });
  it('no cambia el content-type de FormData', () => {
    client.post(API.PROYECTOS.LISTADO, new FormData()).subscribe(); const req = http.expectOne(API.PROYECTOS.LISTADO);
    expect(req.request.headers.has('Content-Type')).toBeFalse(); req.flush({});
  });
  it('un 401 tardío de otra sesión no cierra la actual', () => {
    client.get(API.PROYECTOS.LISTADO).subscribe({ error: () => {} }); const old = http.expectOne(API.PROYECTOS.LISTADO);
    sesion.guardarSesionProps(new SesionProps({ access_token: 'usuario-nuevo' })); old.flush({}, { status: 401, statusText: 'Unauthorized' });
    http.expectNone(API.AUTENTICACION.REFRESH); expect(sesion.obtenerTokenSesion()).toBe('usuario-nuevo'); expect(modal.showDialog).not.toHaveBeenCalled();
  });
  it('una descarga con error lee el sobre JSON del Blob y muestra su mensaje', async () => {
    const recibido = new Promise<unknown>(resolver => client.post(API.ENVIOS.EML(3), null, { responseType: 'blob' }).subscribe({ error: resolver }));
    const sobre = { businessMessage: 'El envío desde SICE no está habilitado (demo).', data: null, success: false, code: 503, errorCode: 'ENVIO_NO_HABILITADO' };
    http.expectOne(API.ENVIOS.EML(3)).flush(new Blob([JSON.stringify(sobre)], { type: 'application/json' }), { status: 503, statusText: 'Service Unavailable' });
    const error = await recibido as { status: number; error: typeof sobre };
    expect(error.status).toBe(503); expect(error.error.errorCode).toBe('ENVIO_NO_HABILITADO');
    expect(modal.showDialog.calls.mostRecent().args[0].mensajeModel?.mensaje).toBe(sobre.businessMessage);
  });
});
