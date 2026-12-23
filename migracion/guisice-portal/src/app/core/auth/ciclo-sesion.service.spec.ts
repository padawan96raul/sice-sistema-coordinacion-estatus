import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { BehaviorSubject, Subject } from 'rxjs';
import { Router } from '@angular/router';
import { CicloSesionService } from './ciclo-sesion.service';
import { InactividadService } from './inactividad.service';
import { PerfilService } from './perfil.service';
import { SesionService } from '../state-manager/elf/sesion/sesion.service';
import { SesionProps } from '../state-manager/elf/sesion/sesion.repository';
import { ApiTableroService } from '../api/api-tablero.service';
import { ModalDialogService } from '../../shared/components/modal-dialog/modal-dialog.service';

describe('CicloSesionService', () => {
  let cambios: BehaviorSubject<SesionProps>; let vencimiento: Subject<void>; let revision: number;
  let idle: jasmine.SpyObj<InactividadService>; let cache: jasmine.SpyObj<ApiTableroService>; let modal: jasmine.SpyObj<ModalDialogService>;
  beforeEach(() => {
    cambios = new BehaviorSubject<SesionProps>({}); vencimiento = new Subject(); revision = 0;
    idle = jasmine.createSpyObj('InactividadService', ['iniciar', 'detener'], { vencida$: vencimiento.asObservable() });
    cache = jasmine.createSpyObj('ApiTableroService', ['invalidarCache']); modal = jasmine.createSpyObj('ModalDialogService', ['showDialog']);
    TestBed.configureTestingModule({ providers: [
      { provide: SesionService, useValue: { cambios$: cambios.asObservable(), obtenerRevision: () => revision, limpiarSesion: () => { revision++; cambios.next({}); } } },
      { provide: InactividadService, useValue: idle }, { provide: ApiTableroService, useValue: cache },
      { provide: PerfilService, useValue: { perfil: signal(null) } }, { provide: ModalDialogService, useValue: modal },
      { provide: Router, useValue: { navigate: jasmine.createSpy().and.returnValue(Promise.resolve(true)) } },
    ] });
  });
  it('iniciar es idempotente y renovar un token no reinicia actividad ni conserva caché de otro usuario', () => {
    const ciclo = TestBed.inject(CicloSesionService); ciclo.iniciar(); ciclo.iniciar(); expect(cache.invalidarCache).toHaveBeenCalledTimes(1);
    revision++; cambios.next({ access_token: 'primero' }); expect(idle.iniciar).toHaveBeenCalledTimes(1); expect(cache.invalidarCache).toHaveBeenCalledTimes(2);
    cambios.next({ access_token: 'renovado' }); expect(idle.iniciar).toHaveBeenCalledTimes(1); expect(cache.invalidarCache).toHaveBeenCalledTimes(2);
    revision++; cambios.next({ access_token: 'otro-usuario' }); expect(cache.invalidarCache).toHaveBeenCalledTimes(3); expect(idle.iniciar).toHaveBeenCalledTimes(2);
  });
  it('el vencimiento termina la sesión local y conserva el diálogo existente', () => {
    TestBed.inject(CicloSesionService).iniciar(); revision++; cambios.next({ access_token: 'activo' }); vencimiento.next();
    expect(cambios.value.access_token).toBeUndefined(); expect(modal.showDialog).toHaveBeenCalledTimes(1); expect(idle.detener).toHaveBeenCalled();
  });
});
