package mx.gob.imss.mssice.envios.projection;

/** Para, CC e integrantes en copia, ya en el orden del correo. */
public interface DestinatarioProjection {
    /** para, cc o integrante. */
    String getCveTipo();
    String getNomDestinatario();
    String getRefCorreo();
}
