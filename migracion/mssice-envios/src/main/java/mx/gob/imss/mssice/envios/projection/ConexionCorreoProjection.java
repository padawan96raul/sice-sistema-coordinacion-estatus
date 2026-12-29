package mx.gob.imss.mssice.envios.projection;

/** Cuenta del Instituto guardada (sicet_conexion_institucional). La contraseña viene cifrada. */
public interface ConexionCorreoProjection {
    String getRefUsuario();

    String getRefCifrado();

    /**
     * TFS o el correo la rechazaron y la persona no la ha cambiado: no se vuelve a probar, para que el programador no bloquee su
     * cuenta del Instituto con intentos fallidos cada vez que corre. Guardarla otra vez en «Mi conexión» limpia las dos marcas.
     */
    Boolean getIndRechazada();
}
