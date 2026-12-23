package mx.gob.imss.mssice.envios.projection;

/** Cuenta del Instituto guardada (sicet_conexion_institucional). La contraseña viene cifrada. */
public interface ConexionCorreoProjection {
    String getRefUsuario();

    String getRefCifrado();
}
