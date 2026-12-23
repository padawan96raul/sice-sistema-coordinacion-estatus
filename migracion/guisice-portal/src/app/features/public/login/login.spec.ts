import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import { Login } from './login';
import { LoginService, ResultadoLogin } from './login.service';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';

describe('Login con usuario de red', () => {
  let servicio: jasmine.SpyObj<LoginService>; let modal: jasmine.SpyObj<ModalDialogService>;

  function crear() {
    TestBed.configureTestingModule({
      imports: [Login],
      providers: [provideRouter([]), { provide: LoginService, useValue: servicio }, { provide: ModalDialogService, useValue: modal }],
    });
    const fixture = TestBed.createComponent(Login); fixture.detectChanges();
    return fixture;
  }

  function llenarYEnviar(fixture: ReturnType<typeof crear>, usuario: string, contrasena: string) {
    const el: HTMLElement = fixture.nativeElement;
    const u = el.querySelector<HTMLInputElement>('#login-usuario')!; u.value = usuario; u.dispatchEvent(new Event('input'));
    const c = el.querySelector<HTMLInputElement>('#login-contrasena')!; c.value = contrasena; c.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    el.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit')); fixture.detectChanges();
  }

  beforeEach(() => {
    servicio = jasmine.createSpyObj<LoginService>('LoginService', ['iniciarSesion', 'limpiarSesion']);
    modal = jasmine.createSpyObj<ModalDialogService>('ModalDialogService', ['showDialog']);
  });

  it('no ofrece cambio ni restablecimiento de contraseña', () => {
    const texto = (crear().nativeElement as HTMLElement).textContent ?? '';
    expect(texto).toContain('Usuario de red');
    expect(texto).not.toContain('Olvidé mi contraseña');
    expect(texto).not.toContain('Cambio de contraseña');
  });

  it('entra con el usuario sin espacios y navega al portal', () => {
    servicio.iniciarSesion.and.returnValue(of<ResultadoLogin>({ exitoso: true }));
    const fixture = crear(); const router = TestBed.inject(Router); spyOn(router, 'navigate');
    llenarYEnviar(fixture, ' ana.demo ', 'clave-demo');
    expect(servicio.iniciarSesion).toHaveBeenCalledWith('ana.demo', 'clave-demo');
    expect(router.navigate).toHaveBeenCalled();
  });

  it('muestra el motivo que manda el back y borra la contraseña', () => {
    servicio.iniciarSesion.and.returnValue(of<ResultadoLogin>({ exitoso: false, mensaje: 'Tu usuario de red no tiene cuenta en SICE. Pide el alta a tu jefe de área.' }));
    const fixture = crear();
    llenarYEnviar(fixture, 'luis.demo', 'clave-demo');
    const modelo = modal.showDialog.calls.mostRecent().args[0];
    expect(modelo.mensajeModel?.mensaje).toContain('no tiene cuenta en SICE');
    expect(fixture.componentInstance['formulario'].value.contrasena).toBeNull();
  });

  it('no repite el aviso cuando el interceptor ya mostró un 503', () => {
    servicio.iniciarSesion.and.returnValue(of<ResultadoLogin>({ exitoso: false, mensaje: 'El Directorio Activo no responde.', mostrado: true }));
    llenarYEnviar(crear(), 'ana.demo', 'clave-demo');
    expect(modal.showDialog).not.toHaveBeenCalled();
  });
});
