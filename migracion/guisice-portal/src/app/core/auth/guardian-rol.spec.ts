import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, provideRouter, RouterStateSnapshot, UrlTree } from '@angular/router';
import { SesionService } from '../state-manager/elf/sesion/sesion.service';
import { ROL } from '../../shared/constants/roles';
import { exigirRol } from './guardian-rol';

describe('exigirRol', () => {
    function correr(rol: string) {
        TestBed.configureTestingModule({
            providers: [provideRouter([]), { provide: SesionService, useValue: { tieneRol: (...r: string[]) => r.includes(rol) } }],
        });
        return TestBed.runInInjectionContext(() => exigirRol(ROL.JEFE)({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot));
    }

    it('deja pasar al jefe', () => expect(correr(ROL.JEFE)).toBeTrue());

    it('manda al operativo a la raíz privada', () => {
        const r = correr(ROL.OPERATIVO);
        expect(r instanceof UrlTree).toBeTrue();
        expect((r as UrlTree).toString()).toBe('/privado');
    });
});
