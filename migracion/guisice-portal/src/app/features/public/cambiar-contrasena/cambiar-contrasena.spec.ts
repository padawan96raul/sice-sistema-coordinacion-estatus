import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import { CambiarContrasena } from './cambiar-contrasena';
import { LoginService, ResultadoLogin } from '../login/login.service';
import { ModalDialogService } from '../../../shared/components/modal-dialog/modal-dialog.service';
import { SesionService } from '../../../core/state-manager/elf/sesion/sesion.service';
import { RUTA } from '../../../shared/constants/rutas';

describe('Cambiar contraseña', () => {
  let servicio: jasmine.SpyObj<LoginService>; let modal: jasmine.SpyObj<ModalDialogService>;

  function crear(temporal: boolean) {
    TestBed.configureTestingModule({
      imports: [CambiarContrasena],
      providers: [provideRouter([]), { provide: LoginService, useValue: servicio }, { provide: ModalDialogService, useValue: modal },
        { provide: SesionService, useValue: { obtenerSesionProps: () => ({ primerAcceso: temporal }) } }],
    });
    const fixture = TestBed.createComponent(CambiarContrasena); fixture.detectChanges();
    return fixture;
  }

  function llenar(fixture: ReturnType<typeof crear>, actual: string, nueva: string, confirmacion: string) {
    const el: HTMLElement = fixture.nativeElement;
    for (const [id, valor] of [['#cambio-actual', actual], ['#cambio-nueva', nueva], ['#cambio-confirmacion', confirmacion]]) {
      const i = el.querySelector<HTMLInputElement>(id)!; i.value = valor; i.dispatchEvent(new Event('input')); i.dispatchEvent(new Event('blur'));
    }
    fixture.detectChanges();
  }

  beforeEach(() => {
    servicio = jasmine.createSpyObj<LoginService>('LoginService', ['cambiarContrasena', 'cerrarSesion']);
    modal = jasmine.createSpyObj<ModalDialogService>('ModalDialogService', ['showDialog']);
  });

  it('con contraseña temporal lo avisa y cambia al entrar', () => {
    servicio.cambiarContrasena.and.returnValue(of<ResultadoLogin>({ exitoso: true, mensaje: 'Tu contraseña se cambió.' }));
    const fixture = crear(true); const router = TestBed.inject(Router); spyOn(router, 'navigate');
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Tu contraseña es temporal');
    llenar(fixture, 'Temporal123', 'MiClave2026', 'MiClave2026');
    (fixture.nativeElement as HTMLElement).querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));
    expect(servicio.cambiarContrasena).toHaveBeenCalledWith('Temporal123', 'MiClave2026');
    expect(router.navigate).toHaveBeenCalledWith(['/', RUTA.PRIVADO.RAIZ]);
  });

  it('no deja enviar si la confirmación no coincide o la nueva es débil', () => {
    const fixture = crear(false);
    llenar(fixture, 'MiClave2026', 'MiClave2027', 'OtraClave1');
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Las contraseñas no coinciden.');
    llenar(fixture, 'MiClave2026', 'corta', 'corta');
    const boton = (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button[type=submit]')!;
    expect(boton.disabled).toBeTrue();
    expect(servicio.cambiarContrasena).not.toHaveBeenCalled();
  });

  it('muestra el motivo del back si la actual no es correcta', () => {
    servicio.cambiarContrasena.and.returnValue(of<ResultadoLogin>({ exitoso: false, mensaje: 'La contraseña actual no es correcta.' }));
    const fixture = crear(false);
    llenar(fixture, 'Mala12345', 'MiClave2026', 'MiClave2026');
    (fixture.nativeElement as HTMLElement).querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));
    expect(modal.showDialog.calls.mostRecent().args[0].mensajeModel?.mensaje).toBe('La contraseña actual no es correcta.');
  });
});
