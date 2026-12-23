package mx.gob.imss.mssice.proyectos.projection;

/** Destinatario vigente de un proyecto, con la clave de su tipo (para, cc). */
public interface DestinatarioProjection {

    String getCveTipoDestinatario();

    String getNomDestinatario();

    String getRefCorreo();
}
