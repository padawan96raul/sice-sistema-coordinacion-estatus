import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ApiTableroService, ErrorApi, nombreDeArchivo } from './api-tablero.service';
import { API } from '../../shared/constants/api';
import { normalizarErrorApi } from './respuesta-api';

describe('Contrato HTTP del portal', () => {
  let api: ApiTableroService; let http: HttpTestingController;
  const url = API.PROYECTOS.LISTADO;
  const exito = (data: unknown) => ({ success: true, code: 200, businessMessage: 'Operación correcta.', data });
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(ApiTableroService); http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());
  it('unifica el mensaje y código estable de un error HTTP sin perder su status', () => {
    const recibido = jasmine.createSpy(); api.get(url).subscribe({ error: recibido });
    http.expectOne(url).flush({ success: false, code: 409, errorCode: 'REGISTRO_PROCESADO', businessMessage: 'El registro ya fue procesado.', data: null }, { status: 409, statusText: 'Conflict' });
    const error = recibido.calls.mostRecent().args[0] as ErrorApi;
    expect(error instanceof ErrorApi).toBeTrue(); expect(error.message).toBe('El registro ya fue procesado.');
    expect(error.errorCode).toBe('REGISTRO_PROCESADO'); expect(error.code).toBe(409); expect(error.httpStatus).toBe(409);
  });
  it('sigue detectando error de negocio heredado dentro de HTTP 200', () => {
    const recibido = jasmine.createSpy(); api.get(url).subscribe({ error: recibido });
    http.expectOne(url).flush({ success: false, code: 400, businessMessage: 'Revisar la solicitud.', data: null });
    expect(recibido.calls.mostRecent().args[0].message).toBe('Revisar la solicitud.'); expect(recibido.calls.mostRecent().args[0].origen).toBe('negocio');
  });
  it('distingue falta de conexión de un error de negocio', () => {
    const recibido = jasmine.createSpy(); api.get(url).subscribe({ error: recibido }); http.expectOne(url).error(new ProgressEvent('error'));
    expect(recibido.calls.mostRecent().args[0].origen).toBe('red'); expect(recibido.calls.mostRecent().args[0].code).toBe(0);
  });
  it('rechaza HTML o sobres incompletos como error de contrato', () => {
    const recibido = jasmine.createSpy(); api.get(url).subscribe({ error: recibido }); http.expectOne(url).flush('<html>SPA</html>');
    expect(recibido.calls.mostRecent().args[0].errorCode).toBe('INVALID_RESPONSE');
  });
  it('un fallo de parseo JSON dentro de HTTP 200 se reconoce como error de formato', () => {
    const error = normalizarErrorApi(new HttpErrorResponse({ status: 200, error: new SyntaxError('HTML en lugar de JSON') }));
    expect(error.origen).toBe('contrato'); expect(error.errorCode).toBe('INVALID_RESPONSE'); expect(error.httpStatus).toBe(200);
  });
  it('conserva el mensaje de éxito de escritura aunque data sea null e invalida el caché', () => {
    api.get(url).subscribe(); http.expectOne(url).flush(exito(['anterior']));
    const recibido = jasmine.createSpy(); api.mutar('POST', url, { nombre: 'Prueba' }).subscribe(recibido);
    const escritura = http.expectOne(url); expect(escritura.request.method).toBe('POST'); escritura.flush(exito(null));
    expect(recibido.calls.mostRecent().args[0].businessMessage).toBe('Operación correcta.'); expect(recibido.calls.mostRecent().args[0].data).toBeNull();
    api.get(url).subscribe(); http.expectOne(url).flush(exito(['nuevo']));
  });
  it('una escritura rechazada no se anuncia como éxito ni elimina lecturas válidas', () => {
    api.get(url).subscribe(); http.expectOne(url).flush(exito(['vigente']));
    const recibido = jasmine.createSpy(); api.mutar('PUT', url, {}).subscribe({ error: recibido });
    http.expectOne(url).flush({ success: false, code: 409, businessMessage: 'No se puede guardar.', data: null });
    expect(recibido).toHaveBeenCalled(); api.get(url).subscribe(datos => expect(datos).toEqual(['vigente'])); http.expectNone(url);
  });
  it('un snapshot activo puede omitir el caché sin sustituir un corte ya guardado', () => {
    api.get(url).subscribe(); http.expectOne(url).flush(exito(['corte']));
    api.get(url, {}, { cache: false }).subscribe(datos => expect(datos).toEqual(['actual'])); http.expectOne(url).flush(exito(['actual']));
    api.get(url).subscribe(datos => expect(datos).toEqual(['corte'])); http.expectNone(url);
  });
  it('un fallo antiguo no borra una consulta nueva para la misma clave', () => {
    api.get(url).subscribe({ error: () => {} }); const anterior = http.expectOne(url); api.invalidarCache();
    api.get(url).subscribe(); const siguiente = http.expectOne(url); siguiente.flush(exito(['actual']));
    anterior.flush({ success: false, code: 500, businessMessage: 'Fallo anterior.', data: null });
    api.get(url).subscribe(datos => expect(datos).toEqual(['actual'])); http.expectNone(url);
  });
  it('descargar entrega el Blob con el nombre de Content-Disposition, con acentos', () => {
    let nombre: string | undefined; let tamano: number | undefined;
    api.descargar(API.ENVIOS.EML(3), null, 'x.eml').subscribe(a => { nombre = a.nombre; tamano = a.datos.size; });
    const req = http.expectOne(API.ENVIOS.EML(3)); expect(req.request.method).toBe('POST'); expect(req.request.responseType).toBe('blob');
    req.flush(new Blob(['X-Unsent: 1']), { headers: { 'Content-Disposition': `attachment; filename="Estatus Afiliacion.eml"; filename*=UTF-8''Estatus%20Afiliaci%C3%B3n.eml` } });
    expect(nombre).toBe('Estatus Afiliación.eml'); expect(tamano).toBe(11);
  });
  it('el nombre del archivo cae al simple o al de omisión', () => {
    expect(nombreDeArchivo('attachment; filename="Estatus.eml"', 'x')).toBe('Estatus.eml');
    expect(nombreDeArchivo(null, 'x.eml')).toBe('x.eml');
  });
});
