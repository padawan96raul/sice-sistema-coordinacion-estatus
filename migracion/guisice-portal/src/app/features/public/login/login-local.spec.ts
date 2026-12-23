import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import { Login } from './login';
import { LoginService, ResultadoLogin } from './login.service';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { ModoAutenticacionService } from '../../../core/auth/modo-autenticacion.service';
import { ModoAutenticacion } from '../../../core/auth/autenticacion.service';
import { RUTA } from '../../../shared/constants/rutas';

describe('Login en el servidor del equipo (modo local)', () => {
  let servicio: jasmine.SpyObj<LoginService>;

  function crear() {
    const modo = signal<ModoAutenticacion | null>({ modo: 'local', registroAbierto: true });
    const modoService = { modo, isLocal: () => modo()?.modo === 'local', cargar: () => of(modo()!) };
    TestBed.configureTestingModule({
      imports: [Login],
      providers: [provideRouter([]), { provide: LoginService, useValue: servicio },
        { provide: ModalDialogService, useValue: jasmine.createSpyObj('ModalDialogService', ['showDialog']) },
        { provide: ModoAutenticacionService, useValue: modoService }],
    });
    const fixture = TestBed.createComponent(Login); fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => servicio = jasmine.createSpyObj<LoginService>('LoginService', ['iniciarSesion', 'limpiarSesion']));

  it('ofrece solicitar cuenta y explica que el jefe restablece la contraseña', () => {
    const texto = (crear().nativeElement as HTMLElement).textContent ?? '';
    expect(texto).toContain('Solicita tu cuenta');
    expect(texto).toContain('Pide a tu jefe de área que la restablezca');
    expect(texto).not.toContain('Mesa de Servicio');
  });

  it('con contraseña temporal manda a cambiarla en vez de entrar', () => {
    servicio.iniciarSesion.and.returnValue(of<ResultadoLogin>({ exitoso: true, primerAcceso: true }));
    const fixture = crear(); const router = TestBed.inject(Router); spyOn(router, 'navigate');
    const el: HTMLElement = fixture.nativeElement;
    const u = el.querySelector<HTMLInputElement>('#login-usuario')!; u.value = 'ana.demo'; u.dispatchEvent(new Event('input'));
    const c = el.querySelector<HTMLInputElement>('#login-contrasena')!; c.value = 'Temporal123'; c.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    el.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));
    expect(router.navigate).toHaveBeenCalledWith([RUTA.CAMBIAR_CONTRASENA]);
  });
});
