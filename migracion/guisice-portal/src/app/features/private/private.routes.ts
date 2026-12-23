import { Routes } from '@angular/router';
import { RUTA } from '../../shared/constants/rutas';
import { ROL } from '../../shared/constants/roles';
import { exigirRol } from '../../core/auth/guardian-rol';

export const PRIVATE_ROUTES: Routes = [
    {
        path: RUTA.PRIVADO.PROYECTOS,
        loadComponent: () => import('./proyectos/proyectos').then(componente => componente.Proyectos)
    },
    {
        // Operativo dueño (lee y escribe) o jefe (solo lee); el micro valida cada llamada.
        path: RUTA.PRIVADO.TFS,
        loadComponent: () => import('./tfs/tfs').then(componente => componente.Tfs)
    },
    {
        // Vista previa e historial: operativo dueño o jefe. Descargar y enviar: solo el dueño (mssice-envios).
        path: RUTA.PRIVADO.CORREO,
        loadComponent: () => import('./correo/correo').then(componente => componente.Correo)
    },
    {
        // Captura del avance del correo: operativo dueño (escribe) o jefe (solo lee). mssice-envios valida cada llamada.
        path: RUTA.PRIVADO.AVANCE,
        loadComponent: () => import('./avance/avance').then(componente => componente.AvanceCaptura)
    },
    {
        // El jefe ve a todo el equipo; el operativo, lo suyo (mssice-equipo filtra por el token).
        path: RUTA.PRIVADO.EQUIPO,
        loadComponent: () => import('./equipo/equipo').then(componente => componente.Equipo)
    },
    {
        // Solo el jefe administra cuentas (CodigoRol.ADMINISTRACION de mssice-cuentas).
        path: RUTA.PRIVADO.CUENTAS,
        canActivate: [exigirRol(ROL.JEFE)],
        loadComponent: () => import('./cuentas/cuentas').then(componente => componente.Cuentas)
    },
    {
        // Una lista para todo el equipo que administra el jefe (FraseController de mssice-envios, PUT con ADMINISTRACION).
        path: RUTA.PRIVADO.FRASES,
        canActivate: [exigirRol(ROL.JEFE)],
        loadComponent: () => import('./frases/frases').then(componente => componente.Frases)
    },
    {
        // Plantillas de los textos del correo: todos las aplican en Proyectos, solo el jefe las administra (ADMINISTRACION).
        path: RUTA.PRIVADO.PLANTILLAS,
        canActivate: [exigirRol(ROL.JEFE)],
        loadComponent: () => import('./plantillas/plantillas').then(componente => componente.Plantillas)
    },
    {
        // Cada quien la suya, operativo o jefe (ConexionController de mssice-cuentas, LECTURA).
        path: RUTA.PRIVADO.MI_CONEXION,
        loadComponent: () => import('./mi-conexion/mi-conexion').then(componente => componente.MiConexion)
    },
    {
        path: '',
        redirectTo: RUTA.PRIVADO.PROYECTOS,
        pathMatch: 'full'
    },
    {
        path: '**',
        redirectTo: RUTA.PRIVADO.PROYECTOS
    },
];
