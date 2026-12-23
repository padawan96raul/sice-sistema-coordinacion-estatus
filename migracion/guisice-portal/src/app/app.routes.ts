import { Routes } from '@angular/router';
import { RUTA } from './shared/constants/rutas';
import { canActivate } from './core/auth/guardian';
import { canActivateCambio } from './core/auth/guardian-cambio';
import { PRIVATE_ROUTES } from './features/private/private.routes';

export const routes: Routes = [
    {
        path: RUTA.LOGIN,
        loadComponent: () => import('./features/public/login/login').then(componente => componente.Login)
    },
    {
        path: RUTA.REGISTRO,
        loadComponent: () => import('./features/public/registro/registro').then(componente => componente.Registro)
    },
    {
        path: RUTA.CAMBIAR_CONTRASENA,
        canActivate: [canActivateCambio],
        loadComponent: () => import('./features/public/cambiar-contrasena/cambiar-contrasena').then(componente => componente.CambiarContrasena)
    },
    {
        path: RUTA.PRIVADO.RAIZ,
        canActivate: [canActivate],
        children: PRIVATE_ROUTES,
        loadComponent: () => import('./features/private/private').then(componente => componente.Private)
    },
    {
        path: '**',
        redirectTo: RUTA.LOGIN
    },
];
