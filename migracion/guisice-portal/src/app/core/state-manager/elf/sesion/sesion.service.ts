import { Injectable } from '@angular/core';
import { CLAVE_SESION, SesionProps, sesionStore, UsuarioSesion } from './sesion.repository';

/**
 * El unico punto por donde se lee y se escribe la sesion.
 *
 * Ningun componente toca `sessionStorage` directo: lo que hay ahi lo cifra
 * `ElfEncryptedStorage`, asi que leerlo a mano devuelve basura. Hay un guardrail que lo bloquea.
 */
@Injectable({
    providedIn: 'root',
})
export class SesionService {
    private revision = 0;
    public readonly cambios$ = sesionStore.pipe();

    public guardarSesionProps(sesionProps: SesionProps, nuevaSesion = true) {
        if (nuevaSesion) this.revision++;
        sesionStore.update(() => sesionProps);
    }

    /** Vacia el store (sigue vivo para guardar la siguiente sesion) y borra lo cifrado en sessionStorage. */
    public limpiarSesion() {
        this.revision++;
        sesionStore.reset();
        try { sessionStorage.removeItem(CLAVE_SESION); } catch { /* La sesión en memoria ya está vacía. */ }
    }

    /** Cambia al entrar/salir; una respuesta tardía no puede reabrir otra sesión. */
    public obtenerRevision(): number { return this.revision; }
    public obtenerTipoToken(): string { return sesionStore.getValue().tokenType || 'Bearer'; }

    public obtenerTokenSesion(): string | undefined {
        return sesionStore.getValue().access_token;
    }

    public obtenerRefreshToken(): string | undefined {
        return sesionStore.getValue().refresh_token;
    }

    public obtenerSesionProps(): SesionProps | undefined {
        return sesionStore.state;
    }

    public obtenerUsuarioSesion(): UsuarioSesion | undefined {
        const usuario = sesionStore.getValue().usuario;
        return usuario ? new UsuarioSesion(usuario) : undefined;
    }

    /**
     * Si el usuario trae un rol. El back lo valida tambien con `@PreAuthorize`: esto solo
     * decide que se pinta, nunca es la unica defensa.
     */
    public tieneRol(...roles: string[]): boolean {
        const propios = sesionStore.getValue().usuario?.roles ?? [];
        return roles.some(rol => propios.includes(rol));
    }

}
