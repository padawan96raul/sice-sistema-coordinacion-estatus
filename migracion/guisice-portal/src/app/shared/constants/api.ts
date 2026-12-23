/**
 * El unico lugar donde se escribe una URL de microservicio.
 *
 * Ninguna ruta se escribe a mano en un componente ni en un servicio: hay un guardrail que lo
 * bloquea. Si necesitas un endpoint nuevo, se agrega aqui y se consume desde `API`.
 */
const MS = {
    MS_LOGIN: '/mssice-cuentas/v1/',
    MS_CUENTAS: '/mssice-cuentas/v1/',
    MS_PROYECTOS: '/mssice-proyectos/v1/',
    MS_TFS: '/mssice-tfs/v1/',
    MS_ENVIOS: '/mssice-envios/v1/',
    MS_EQUIPO: '/mssice-equipo/v1/',
} as const;

/** Fronteras de las API propias: el token no se envía a recursos o sitios externos. */
export const PREFIJOS_API = Object.values(MS);

export const API = {
    AUTENTICACION: {
        LOGIN: `${MS.MS_LOGIN}auth/login`,
        REFRESH: `${MS.MS_LOGIN}auth/refresh`,
        LOGOUT: `${MS.MS_LOGIN}auth/logout`,
        PERFIL: `${MS.MS_LOGIN}auth/perfil`,
        /** Cómo se entra: directorio (usuario de red) o local (cuenta de SICE, servidor del equipo). */
        MODO: `${MS.MS_LOGIN}auth/modo`,
        /** Solo modo local: solicitud de cuenta desde el inicio de sesión. */
        REGISTRO: `${MS.MS_LOGIN}auth/registro`,
        /** Solo modo local: cambio de la contraseña propia. */
        CONTRASENA: `${MS.MS_LOGIN}auth/contrasena`,
    },
    /** Contraseña del Instituto de quien llama, para TFS y el correo. Nunca la devuelve. */
    MI_CONEXION: `${MS.MS_CUENTAS}mi-conexion`,
    CUENTAS: {
        LISTADO: `${MS.MS_CUENTAS}cuentas`,
        DETALLE: (idCuenta: number) => `${MS.MS_CUENTAS}cuentas/${encodeURIComponent(idCuenta)}`,
        /** Solo modo local: el jefe genera una contraseña temporal. */
        CONTRASENA: (idCuenta: number) => `${MS.MS_CUENTAS}cuentas/${encodeURIComponent(idCuenta)}/contrasena`,
    },
    PROYECTOS: {
        LISTADO: `${MS.MS_PROYECTOS}proyectos`,
        EQUIPO: `${MS.MS_PROYECTOS}proyectos/equipo`,
        PLANTILLAS: `${MS.MS_PROYECTOS}plantillas`,
        PLANTILLA: (id: number) => `${MS.MS_PROYECTOS}plantillas/${encodeURIComponent(id)}`,
        DETALLE: (idProyecto: number) => `${MS.MS_PROYECTOS}proyectos/${encodeURIComponent(idProyecto)}`,
        PAUSA: (idProyecto: number, pausado: boolean) =>
            `${MS.MS_PROYECTOS}proyectos/${encodeURIComponent(idProyecto)}/pausa?pausado=${encodeURIComponent(pausado)}`,
    },
    TFS: {
        RESUMEN: (idProyecto: number) => `${MS.MS_TFS}proyectos/${encodeURIComponent(idProyecto)}/tfs`,
        CONFIGURACION: (idProyecto: number) => `${MS.MS_TFS}proyectos/${encodeURIComponent(idProyecto)}/tfs/configuracion`,
        SINCRONIZAR: (idProyecto: number) => `${MS.MS_TFS}proyectos/${encodeURIComponent(idProyecto)}/tfs/sincronizar`,
        IMPORTAR: (idProyecto: number) => `${MS.MS_TFS}proyectos/${encodeURIComponent(idProyecto)}/tfs/importar`,
        ELEMENTOS: (idProyecto: number) => `${MS.MS_TFS}proyectos/${encodeURIComponent(idProyecto)}/tfs/elementos`,
        CAPTURAS: (idProyecto: number) => `${MS.MS_TFS}proyectos/${encodeURIComponent(idProyecto)}/tfs/capturas`,
        CAPTURA_IMAGEN: (idProyecto: number) => `${MS.MS_TFS}proyectos/${encodeURIComponent(idProyecto)}/tfs/capturas/imagen`,
        CAPTURA_DASHBOARDS: (idProyecto: number) => `${MS.MS_TFS}proyectos/${encodeURIComponent(idProyecto)}/tfs/capturas/dashboards`,
        CAPTURA_DASHBOARD: (idProyecto: number, idArchivo: number) =>
            `${MS.MS_TFS}proyectos/${encodeURIComponent(idProyecto)}/tfs/capturas/dashboards/${encodeURIComponent(idArchivo)}`,
        CAPTURA_CONTENIDO: (idProyecto: number, idArchivo: number) =>
            `${MS.MS_TFS}proyectos/${encodeURIComponent(idProyecto)}/tfs/capturas/${encodeURIComponent(idArchivo)}/contenido`,
        /** Periodo de la sincronización automática (tfs_sync_minutos). Solo el jefe. */
        SINCRONIZACION: `${MS.MS_TFS}tfs/sincronizacion`,
    },
    ENVIOS: {
        VISTA_PREVIA: (idProyecto: number) => `${MS.MS_ENVIOS}proyectos/${encodeURIComponent(idProyecto)}/correo/vista-previa`,
        EML: (idProyecto: number) => `${MS.MS_ENVIOS}proyectos/${encodeURIComponent(idProyecto)}/correo/eml`,
        ENVIAR: (idProyecto: number) => `${MS.MS_ENVIOS}proyectos/${encodeURIComponent(idProyecto)}/correo/enviar`,
        HISTORIAL: `${MS.MS_ENVIOS}envios`,
        /** Tabla de ejecución, resumen de actividades, enlaces y nota que lleva el correo (ref_avance). */
        AVANCE: (idProyecto: number) => `${MS.MS_ENVIOS}proyectos/${encodeURIComponent(idProyecto)}/avance`,
        /** «Formato de ejecución de CP» (.xlsx) con los criterios y la tabla guardada. GET. */
        AVANCE_FORMATO: (idProyecto: number) => `${MS.MS_ENVIOS}proyectos/${encodeURIComponent(idProyecto)}/avance/formato`,
        /** Carga del formato lleno o del SGMP de Diseño y Ejecución (multipart, campo `archivo`). */
        AVANCE_EXCEL: (idProyecto: number) => `${MS.MS_ENVIOS}proyectos/${encodeURIComponent(idProyecto)}/avance/excel`,
        /** Frases sugeridas (tareas, observaciones y nota): GET cualquiera, PUT solo el jefe. */
        FRASES: `${MS.MS_ENVIOS}frases`,
        /** Copia de cada correo de estatus al jefe de área. Solo el jefe. */
        COPIA_JEFE: `${MS.MS_ENVIOS}copia-jefe`,
    },
    EQUIPO: {
        RESUMEN: `${MS.MS_EQUIPO}equipo/resumen`,
        INCIDENCIAS: `${MS.MS_EQUIPO}equipo/incidencias`,
        FILTROS_INCIDENCIAS: `${MS.MS_EQUIPO}equipo/incidencias/filtros`,
        SEMANAS: (idProyecto: number) => `${MS.MS_EQUIPO}equipo/proyectos/${encodeURIComponent(idProyecto)}/semanas`,
        RESUMEN_JEFE: `${MS.MS_EQUIPO}equipo/resumen-jefe`,
        ENVIAR_RESUMEN_JEFE: `${MS.MS_EQUIPO}equipo/resumen-jefe/enviar`,
        CONFIGURACION_RESUMEN_JEFE: `${MS.MS_EQUIPO}equipo/resumen-jefe/configuracion`,
    },
    EVALUACIONES: {
        LISTADO: `${MS.MS_EQUIPO}evaluaciones`,
    },
} as const;
