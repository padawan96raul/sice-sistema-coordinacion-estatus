import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { Subject, of, throwError } from 'rxjs';
import { AutenticacionService, RespuestaServicio, TokenResponse } from '../../../core/auth/autenticacion.service';
import { POLITICA_SESION } from '../../../core/auth/politica-sesion';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { CLAVE_SESION, SesionProps } from '../../../core/state-manager/elf/sesion/sesion.repository';
import { LoginService } from './login.service';

function respuesta(): RespuestaServicio<TokenResponse> {
  const payload = { exp: Math.floor(Date.now() / 1000) + 300, sub: '0001', datos: { matricula: 1, nombreCompleto: 'Prueba' }, roles: ['ROLE_LECTURA'] };
  return { mensaje: '', estatus: true, code: 200, respuesta: { accessToken: 'e30.' + btoa(JSON.stringify(payload)).replace(/=+$/, '') + '.firma', refreshToken: 'renovado', tokenType: 'Bearer', expiresIn: 300, primerAcceso: false } };
}

describe('LoginService y ciclo de tokens', () => {
  let login: LoginService; let sesion: SesionService; let auth: jasmine.SpyObj<AutenticacionService>;
  beforeEach(() => {
    auth = jasmine.createSpyObj<AutenticacionService>('AutenticacionService', ['renovarToken', 'cerrarSesion', 'autenticar']);
    TestBed.configureTestingModule({ providers: [provideHttpClient(), { provide: AutenticacionService, useValue: auth }, { provide: POLITICA_SESION, useValue: { inactividadMs: null, avisoAntesMs: 0, revisionMs: 100, renovacionTimeoutMs: 500 } }] });
    sesion = TestBed.inject(SesionService); login = TestBed.inject(LoginService); sesion.limpiarSesion();
    sesion.guardarSesionProps(new SesionProps({ access_token: 'anterior', refresh_token: 'renovar', exp: Math.floor(Date.now() / 1000) + 60 }));
  });
  afterEach(() => { sesion.limpiarSesion(); sessionStorage.removeItem('dato-ajeno'); });

  it('comparte una renovación concurrente y distribuye el token nuevo', () => {
    const backend = new Subject<RespuestaServicio<TokenResponse>>(); auth.renovarToken.and.returnValue(backend);
    const resultados: boolean[] = []; login.renovarToken().subscribe(v => resultados.push(v)); login.renovarToken().subscribe(v => resultados.push(v));
    expect(auth.renovarToken).toHaveBeenCalledTimes(1); backend.next(respuesta()); backend.complete();
    expect(resultados).toEqual([true, true]); expect(sesion.obtenerRefreshToken()).toBe('renovado');
  });
  it('un fallo libera a todos los observadores y permite volver a intentar', () => {
    const backend = new Subject<RespuestaServicio<TokenResponse>>(); auth.renovarToken.and.returnValue(backend);
    const resultados: boolean[] = []; login.renovarToken().subscribe(v => resultados.push(v)); login.renovarToken().subscribe(v => resultados.push(v));
    backend.error(new Error('Fallo simulado')); expect(resultados).toEqual([false, false]);
    auth.renovarToken.and.returnValue(of(respuesta())); login.renovarToken().subscribe(v => expect(v).toBeTrue()); expect(auth.renovarToken).toHaveBeenCalledTimes(2);
  });
  it('una respuesta tardía no reabre la sesión ni cambia la del siguiente usuario', () => {
    const backend = new Subject<RespuestaServicio<TokenResponse>>(); auth.renovarToken.and.returnValue(backend);
    const recibido = jasmine.createSpy(); login.renovarToken().subscribe(recibido);
    sesion.limpiarSesion(); sesion.guardarSesionProps(new SesionProps({ access_token: 'otro-usuario' }));
    backend.next(respuesta()); backend.complete(); expect(recibido).toHaveBeenCalledWith(false); expect(sesion.obtenerTokenSesion()).toBe('otro-usuario');
  });
  it('cerrar la sesión conserva el almacenamiento de otros módulos', () => {
    sessionStorage.setItem('dato-ajeno', 'conservar'); sesion.limpiarSesion();
    expect(sessionStorage.getItem('dato-ajeno')).toBe('conservar'); expect(sessionStorage.getItem(CLAVE_SESION)).toBeNull();
  });
  it('un resultado de logout antiguo no elimina la siguiente sesión', () => {
    const backend = new Subject<RespuestaServicio<null>>(); auth.cerrarSesion.and.returnValue(backend); login.cerrarSesion().subscribe();
    sesion.guardarSesionProps(new SesionProps({ access_token: 'nuevo-usuario' })); backend.next({ mensaje: '', estatus: true, code: 200, respuesta: null }); backend.complete();
    expect(sesion.obtenerTokenSesion()).toBe('nuevo-usuario');
  });
  it('limita una renovación que no responde', () => {
    jasmine.clock().install();
    try {
      auth.renovarToken.and.returnValue(new Subject()); const recibido = jasmine.createSpy(); login.renovarToken().subscribe(recibido);
      jasmine.clock().tick(501); expect(recibido).toHaveBeenCalledWith(false);
    } finally { jasmine.clock().uninstall(); }
  });
});
