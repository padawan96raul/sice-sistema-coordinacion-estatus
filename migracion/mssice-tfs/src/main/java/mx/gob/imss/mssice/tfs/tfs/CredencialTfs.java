package mx.gob.imss.mssice.tfs.tfs;

/**
 * Cuenta del Instituto de una persona, ya descifrada, solo para la llamada a TFS (decisión del 22/12/2026).
 * Vive lo que dura la sincronización; no se guarda ni se loguea.
 *
 * @param usuario  usuario o DOMINIO\\usuario.
 * @param password contraseña del Instituto.
 */
public record CredencialTfs(String usuario, String password) {

    /** Sin la contraseña en el texto. */
    @Override
    public String toString() {
        return "CredencialTfs[usuario=" + usuario + "]";
    }
}
