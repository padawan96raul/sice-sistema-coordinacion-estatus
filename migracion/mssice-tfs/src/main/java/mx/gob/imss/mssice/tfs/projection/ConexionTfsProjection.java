package mx.gob.imss.mssice.tfs.projection;

/** Cuenta del Instituto guardada (sicet_conexion_institucional). La contraseña viene cifrada. */
public interface ConexionTfsProjection {
    String getRefUsuario();

    String getRefCifrado();
}
