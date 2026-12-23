/**
 * Cuentas de SICE tal como las manda mssice-cuentas (snake_case) y como las usa la pantalla.
 * Contrato: CuentaDto y CuentaSolicitudDto del micro.
 */

export type CveRol = 'operativo' | 'jefe';

export const ROLES_CUENTA: readonly { cve: CveRol; nombre: string }[] = [
    { cve: 'operativo', nombre: 'Operativo' },
    { cve: 'jefe', nombre: 'Jefe de área' },
];

export interface Cuenta {
    idCuenta: number;
    /** Usuario de red, en minúsculas. No cambia después del alta. */
    usuario: string;
    nombre: string;
    correo: string | null;
    cveRol: CveRol;
    rol: string;
    isPendiente: boolean;
    ultimoAcceso: string | null;
    /** Solo modo local, solo en la respuesta del alta o del restablecimiento. No se guarda en el portal. */
    contrasenaTemporal?: string | null;
}

export interface SolicitudCuenta {
    usuario: string;
    nombre: string;
    correo: string | null;
    cveRol: CveRol;
}

export interface CuentaApi {
    id_cuenta: number;
    cve_cuenta: string;
    nom_cuenta: string;
    ref_correo?: string | null;
    cve_rol: CveRol;
    des_rol?: string | null;
    ind_pendiente?: boolean | null;
    stp_ultimo_acceso?: string | null;
    ind_tiene_contrasena?: boolean | null;
    contrasena_temporal?: string | null;
}

export interface CuentaSolicitudApi {
    cve_cuenta: string | null;
    nom_cuenta: string;
    ref_correo: string | null;
    cve_rol: CveRol;
    ind_pendiente?: boolean;
}

export function aCuenta(c: CuentaApi): Cuenta {
    return {
        idCuenta: c.id_cuenta,
        usuario: c.cve_cuenta,
        nombre: c.nom_cuenta,
        correo: c.ref_correo ?? null,
        cveRol: c.cve_rol,
        rol: c.des_rol ?? ROLES_CUENTA.find(r => r.cve === c.cve_rol)?.nombre ?? c.cve_rol,
        isPendiente: !!c.ind_pendiente,
        ultimoAcceso: c.stp_ultimo_acceso ?? null,
        contrasenaTemporal: c.contrasena_temporal ?? null,
    };
}

const vacioANulo = (v: string | null | undefined): string | null => (v?.trim() ? v.trim() : null);

/** En la edición el usuario de red no viaja: el micro lo ignora y no debe parecer editable. */
export function aSolicitudApi(s: SolicitudCuenta, esAlta: boolean, aprobar = false): CuentaSolicitudApi {
    const api: CuentaSolicitudApi = {
        cve_cuenta: esAlta ? s.usuario.trim().toLowerCase() : null,
        nom_cuenta: s.nombre.trim(),
        ref_correo: vacioANulo(s.correo)?.toLowerCase() ?? null,
        cve_rol: s.cveRol,
    };
    if (aprobar) api.ind_pendiente = false;
    return api;
}
