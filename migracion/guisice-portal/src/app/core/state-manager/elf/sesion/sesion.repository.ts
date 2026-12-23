import { createStore, withProps } from '@ngneat/elf';
import { persistState } from '@ngneat/elf-persist-state';
import { ElfEncryptedStorage } from '../elf-encrypted-storage';

/**
 * Contenido del accessToken que emite mssice-cuentas.
 *
 * Esto es un CONTRATO con el micro de login: si agregas un claim alla, se agrega aqui. Los
 * roles viajan en `roles` ya con el prefijo ROLE_, igual que los valida `@PreAuthorize` en el
 * back.
 *
 * Si el proyecto necesita un alcance —que el usuario solo vea su delegacion, su unidad o su
 * almacen— se modela aqui y en `perfil.service.ts`. A proposito no viene nada de eso en el
 * arquetipo: cada proyecto tiene su propia forma de acotar, y un modelo de alcance heredado de
 * otro sistema queda como codigo muerto que apunta a columnas que tu base no tiene.
 */
export type JwtToken = {
    sub: string;
    jti: string;
    iss: string;
    iat: number;
    exp: number;
    type: string;
    primer_acceso: boolean;
    /** Roles del usuario, con el prefijo ROLE_. Ver `shared/constants/roles.ts`. */
    roles: string[];
    datos: {
        matricula: number;
        nombreCompleto: string;
        cveRol: string;
        desRol: string;
        indActivo: boolean;
    };
};

export class SesionProps {
    access_token?: string;
    refresh_token?: string;
    tokenType?: string;
    iss?: string;
    jti?: string;
    exp?: number;
    iat?: number;
    primerAcceso?: boolean;

    usuario?: UsuarioSesion;

    constructor(init: Partial<SesionProps> = {}) {
        Object.assign(this, init);
    }
}

export class UsuarioSesion {
    matricula?: string;
    nombreCompleto?: string;
    cveRol?: string;
    desRol?: string;
    roles?: string[];

    constructor(init: Partial<UsuarioSesion> = {}) {
        Object.assign(this, init);
    }
}

export const CLAVE_SESION = btoa('guisice-portal-sesion');

export const sesionStore = createStore(
    { name: CLAVE_SESION },
    withProps<SesionProps>({
    })
);

export const persist = persistState(sesionStore, {
    key: CLAVE_SESION,
    storage: new ElfEncryptedStorage(), // Utiliza almacenamiento encriptado
});
