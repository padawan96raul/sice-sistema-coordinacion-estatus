import { TestBed } from '@angular/core/testing';
import { InactividadService } from './inactividad.service';
import { POLITICA_SESION, PoliticaSesion } from './politica-sesion';

describe('InactividadService', () => {
  let servicio: InactividadService;
  const configurar = (cambios: Partial<PoliticaSesion> = {}) => {
    TestBed.configureTestingModule({ providers: [{ provide: POLITICA_SESION, useValue: { inactividadMs: 1000, avisoAntesMs: 200, revisionMs: 100, renovacionTimeoutMs: 500, ...cambios } }] });
    servicio = TestBed.inject(InactividadService);
  };
  beforeEach(() => { jasmine.clock().install(); jasmine.clock().mockDate(new Date('2026-01-01T00:00:00Z')); });
  afterEach(() => { servicio?.detener(); TestBed.resetTestingModule(); jasmine.clock().uninstall(); });

  it('avisa y vence una sola vez sin actividad', () => {
    configurar(); const vence = jasmine.createSpy(); servicio.vencida$.subscribe(vence);
    servicio.iniciar(); servicio.iniciar(); jasmine.clock().tick(800);
    expect(servicio.estado()).toBe('aviso'); expect(servicio.restanteMs()).toBe(200);
    jasmine.clock().tick(500); expect(servicio.estado()).toBe('expirada'); expect(vence).toHaveBeenCalledTimes(1);
  });
  it('la actividad reinicia el plazo y detener retira los listeners', () => {
    configurar(); servicio.iniciar(); jasmine.clock().tick(800);
    document.dispatchEvent(new Event('keydown')); expect(servicio.estado()).toBe('activa');
    jasmine.clock().tick(300); expect(servicio.estado()).toBe('activa');
    servicio.detener(); document.dispatchEvent(new Event('pointerdown')); jasmine.clock().tick(2000);
    expect(servicio.estado()).toBe('desactivada');
  });
  it('no reactiva una sesión vencida cuando el reloj avanzó con la pestaña suspendida', () => {
    configurar(); const vence = jasmine.createSpy(); servicio.vencida$.subscribe(vence); servicio.iniciar();
    jasmine.clock().mockDate(new Date('2026-01-01T00:00:10Z'));
    document.dispatchEvent(new Event('pointerdown'));
    expect(servicio.estado()).toBe('expirada'); expect(vence).toHaveBeenCalledTimes(1);
  });
  it('sin política activa no instala temporizador ni cierra sesiones', () => {
    configurar({ inactividadMs: null }); const vence = jasmine.createSpy(); servicio.vencida$.subscribe(vence);
    servicio.iniciar(); jasmine.clock().tick(1_000_000); expect(vence).not.toHaveBeenCalled(); expect(servicio.estado()).toBe('desactivada');
  });
});
