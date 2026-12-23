/**
 * Las rutas de la aplicacion, en un solo lugar.
 *
 * Igual que con `api.ts`: ninguna ruta se escribe a mano en un `routerLink` ni en un
 * `router.navigate`. Si agregas una pantalla, agregas su ruta aqui.
 *
 * Los valores van SIN diagonal inicial: `app.routes.ts` los usa tal cual como `path` y el
 * router de Angular compone la URL.
 */
export const RUTA = {
    LOGIN: 'login',
    ACCESO_DENEGADO: 'acceso-denegado',
    /** Solo modo local (servidor del equipo): solicitar una cuenta. */
    REGISTRO: 'registro',
    /** Solo modo local: cambiar la contraseña (obligatorio con una temporal). */
    CAMBIAR_CONTRASENA: 'cambiar-contrasena',
    PRIVADO: {
        RAIZ: 'privado',
        PROYECTOS: 'proyectos',
        CUENTAS: 'cuentas',
        EQUIPO: 'equipo',
        /** Hija de PROYECTOS; el parametro se arma con `rutaTfs`. */
        TFS: 'proyectos/:idProyecto/tfs',
        /** Hija de PROYECTOS; el parametro se arma con `rutaCorreo`. */
        CORREO: 'proyectos/:idProyecto/correo',
        /** Hija de PROYECTOS; el parametro se arma con `rutaAvance`. */
        AVANCE: 'proyectos/:idProyecto/avance',
        /** Frases sugeridas al capturar el avance. Solo el jefe. */
        FRASES: 'frases',
        /** Plantillas de los textos del correo. Solo el jefe las administra. */
        PLANTILLAS: 'plantillas',
        /** Contraseña del Instituto para TFS y el correo. Todos. */
        MI_CONEXION: 'mi-conexion',
    },
};

/** Segmentos para `router.navigate` / `routerLink` hacia los datos TFS de un proyecto. */
export const rutaTfs = (idProyecto: number) => ['/', RUTA.PRIVADO.RAIZ, ...RUTA.PRIVADO.TFS.replace(':idProyecto', String(idProyecto)).split('/')];

/** Segmentos para `router.navigate` / `routerLink` hacia el correo de estatus de un proyecto. */
export const rutaCorreo = (idProyecto: number) => ['/', RUTA.PRIVADO.RAIZ, ...RUTA.PRIVADO.CORREO.replace(':idProyecto', String(idProyecto)).split('/')];

/** Segmentos para `router.navigate` / `routerLink` hacia la captura del avance de un proyecto. */
export const rutaAvance = (idProyecto: number) => ['/', RUTA.PRIVADO.RAIZ, ...RUTA.PRIVADO.AVANCE.replace(':idProyecto', String(idProyecto)).split('/')];
