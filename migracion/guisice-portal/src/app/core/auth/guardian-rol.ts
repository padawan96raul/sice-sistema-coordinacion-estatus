import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { SesionService } from '../state-manager/elf/sesion/sesion.service';
import { RUTA } from '../../shared/constants/rutas';

/**
 * Deja entrar a una pantalla solo con alguno de los roles. Va DESPUÉS de `canActivate` (sesión válida)
 * y debe declararse en la ruta: un permiso escrito y no invocado no protege nada.
 * Es solo para no pintar lo que el back va a rechazar; la autorización real es el @PreAuthorize del micro.
 */
export function exigirRol(...roles: string[]): CanActivateFn {
    return () => inject(SesionService).tieneRol(...roles) || inject(Router).createUrlTree([RUTA.PRIVADO.RAIZ]);
}
