import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot } from '@angular/router';
import { Observable, Subject, filter, firstValueFrom, take } from 'rxjs';
import { canActivate } from './guardian';
import { persist, SesionProps } from '../state-manager/elf/sesion/sesion.repository';
import { SesionService } from '../state-manager/elf/sesion/sesion.service';
import { LoginService } from '../../features/public/login/login.service';
import { ModalDialogService } from '../../shared/components/modal-dialog/modal-dialog.service';

describe('Guardian durante renovación de sesión', () => {
  let sesion: SesionService; let respuesta: Subject<boolean>;
  let login: jasmine.SpyObj<LoginService>; let modal: jasmine.SpyObj<ModalDialogService>;
  beforeEach(async () => {
    await firstValueFrom(persist.initialized$.pipe(filter(Boolean), take(1)));
    respuesta = new Subject<boolean>();
    login = jasmine.createSpyObj('LoginService', ['renovarToken']); login.renovarToken.and.returnValue(respuesta);
    modal = jasmine.createSpyObj('ModalDialogService', ['showDialog']);
    TestBed.configureTestingModule({ providers: [
      { provide: LoginService, useValue: login }, { provide: ModalDialogService, useValue: modal },
      { provide: Router, useValue: { createUrlTree: () => 'login' } },
    ] });
    spyOn(window, 'scroll'); sesion = TestBed.inject(SesionService);
    sesion.guardarSesionProps(new SesionProps({ access_token: 'vencido', refresh_token: 'renovar', exp: Date.now() / 1000 - 1 }));
  });
  afterEach(() => sesion.limpiarSesion());
  const navegar = () => firstValueFrom(TestBed.runInInjectionContext(() => canActivate({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot)) as Observable<unknown>);

  it('un fallo de renovación anterior cancela su navegación sin cerrar la siguiente sesión', async () => {
    const resultado = navegar();
    sesion.guardarSesionProps(new SesionProps({ access_token: 'otro-usuario', exp: Date.now() / 1000 + 300 }));
    respuesta.next(false); respuesta.complete();
    expect(await resultado).toBeFalse(); expect(sesion.obtenerTokenSesion()).toBe('otro-usuario'); expect(modal.showDialog).not.toHaveBeenCalled();
  });
  it('un fallo de la sesión actual la limpia y dirige al acceso', async () => {
    const resultado = navegar(); respuesta.next(false); respuesta.complete();
    expect(await resultado).toBe('login'); expect(sesion.obtenerTokenSesion()).toBeUndefined(); expect(modal.showDialog).toHaveBeenCalledTimes(1);
  });
  it('renueva también cuando se alcanza exactamente el segundo de expiración', async () => {
    jasmine.clock().install();
    try {
      jasmine.clock().mockDate(new Date(100_000)); sesion.guardarSesionProps(new SesionProps({ access_token: 'limite', exp: 100 }));
      const resultado = navegar(); respuesta.next(true); respuesta.complete();
      expect(await resultado).toBeTrue(); expect(login.renovarToken).toHaveBeenCalledTimes(1);
    } finally { jasmine.clock().uninstall(); }
  });
});
