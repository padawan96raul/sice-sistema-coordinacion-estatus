package mx.gob.imss.mssice.cuentas.directorio;

import mx.gob.imss.mssice.cuentas.exception.IntentionalException;

/**
 * Autenticacion institucional. SICE no guarda contrasenas (AGENTS.md, decision del 18/12/2026):
 * la contrasena solo viaja al Directorio Activo y se descarta.
 */
public interface DirectorioActivo {

    /**
     * @param usuario usuario de red ya normalizado (minusculas, sin dominio)
     * @throws IntentionalException 503 si el directorio no responde
     */
    ResultadoDirectorio autenticar(String usuario, String contrasena) throws IntentionalException;
}
