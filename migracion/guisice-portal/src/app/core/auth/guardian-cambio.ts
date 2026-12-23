import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { filter, map, take } from 'rxjs';
import { persist } from '../state-manager/elf/sesion/sesion.repository';
import { SesionService } from '../state-manager/elf/sesion/sesion.service';
import { RUTA } from '../../shared/constants/rutas';

/**
 * Para cambiar la contraseña basta una sesión, aunque sea con contraseña temporal (sin roles). Sin sesión, a login.
 * No renueva el token: si venció, la persona vuelve a entrar con la temporal.
 */
export const canActivateCambio: CanActivateFn = () => {
    const sesion = inject(SesionService);
    const router = inject(Router);
    return persist.initialized$.pipe(
        filter(isInicializado => isInicializado),
        take(1),
        map(() => {
            const props = sesion.obtenerSesionProps();
            const vigente = !!props?.access_token && !!props.exp && props.exp > Date.now() / 1000;
            return vigente ? true : router.createUrlTree([RUTA.LOGIN]);
        })
    );
};
