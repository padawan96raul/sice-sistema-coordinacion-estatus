/**
 * Los roles que emite mssice-cuentas en el claim `roles`, ya con el prefijo ROLE_.
 *
 * Coinciden exactamente con `security/CodigoRol.java` de mssice-proyectos, que los valida con
 * `@PreAuthorize`: el front solo decide que pinta. Si no coinciden, el usuario ve una pantalla que
 * el back le rechaza con 403.
 */
export const ROL = {
    /** Analista QA: registra y edita sus proyectos. */
    OPERATIVO: 'ROLE_OPERATIVO',
    /** Jefe de area: ve los proyectos de todos, sin editarlos. */
    JEFE: 'ROLE_JEFE',
} as const;

export type Rol = (typeof ROL)[keyof typeof ROL];
