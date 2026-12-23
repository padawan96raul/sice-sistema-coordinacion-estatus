import { inject } from '@angular/core';
import { CanActivateFn, GuardResult, MaybeAsync, Router } from '@angular/router';
import { filter, map, of, switchMap, take } from 'rxjs';
import { SesionService } from '../state-manager/elf/sesion/sesion.service';
import { persist } from '../state-manager/elf/sesion/sesion.repository';
import { ModalDialogService } from '../../shared/components/modal-dialog/modal-dialog.service';
import { MODAL_DIALOG_SESION_EXPIRADA } from '../../shared/constants/mensajes-dialog';
import { RUTA } from '../../shared/constants/rutas';
import { LoginService } from '../../features/public/login/login.service';

/**
 * Deja entrar a lo privado solo con sesion valida, y renueva el token si vencio.
 *
 * El arquetipo trae SOLO este guard, a proposito. Si tu proyecto necesita acotar una pantalla
 * por rol, escribe tu propio guard y **asegurate de invocarlo en la ruta**: un modelo de
 * permisos declarado y nunca invocado da la impresion de proteger y no protege nada, y es una
 * de las trampas que la skill de frontend documenta.
 */
export const canActivate: CanActivateFn = (): MaybeAsync<GuardResult> => {
    const sesionService = inject(SesionService);
    const loginService = inject(LoginService);
    const router = inject(Router);
    const modalDialogService = inject(ModalDialogService);

    const irALogin = () => router.createUrlTree([RUTA.LOGIN]);

    // Al recargar la pagina, Elf tarda un instante en restaurar la sesion cifrada; se espera
    // antes de decidir. Sin esta espera el guard manda a login a un usuario que si tenia sesion.
    return persist.initialized$.pipe(
        filter(isInicializado => isInicializado),
        take(1),
        switchMap(() => {
            const sesionProps = sesionService.obtenerSesionProps();

            if (!sesionProps?.access_token || !sesionProps.exp)
                return of(irALogin());

            // Con primer acceso pendiente todavia no puede entrar: primero cambia su contrasena.
            if (sesionProps.primerAcceso)
                return of(irALogin());

            if (!isTokenExpirado(sesionProps.exp))
                return of(true);

            // Vencio el accessToken: si hay refreshToken se renueva sin molestar al usuario.
            const revision = sesionService.obtenerRevision();
            return loginService.renovarToken().pipe(
                map(isRenovado => {
                    // Cancelar esta navegación si su renovación pertenece a otra sesión.
                    if (sesionService.obtenerRevision() !== revision)
                        return false;
                    if (isRenovado)
                        return true;

                    sesionService.limpiarSesion();
                    modalDialogService.showDialog(MODAL_DIALOG_SESION_EXPIRADA);
                    window.scroll(0, 0);
                    return irALogin();
                })
            );
        })
    );
};

function isTokenExpirado(tokenExp: number): boolean {
    const ahora = new Date().getTime() / 1000;
    return tokenExp <= ahora;
}
