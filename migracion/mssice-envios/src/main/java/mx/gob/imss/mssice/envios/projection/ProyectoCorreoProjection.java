package mx.gob.imss.mssice.envios.projection;

/** Lo que el correo usa del proyecto y de la cuenta dueña. */
public interface ProyectoCorreoProjection {
    Long getIdProyecto();
    String getNomProyecto();
    String getNomDestinatario();
    String getDesAsunto();
    String getCveSaludo();
    String getDesIntro();
    String getDesHorario();
    String getDesTituloCp();
    String getDesNota();
    String getDesCierre();
    Boolean getIndIncluirHallazgos();
    String getCveHuellaEnvio();
    /** Hay algo guardado en ref_avance (ejecución, resumen o enlaces). */
    Boolean getIndConAvance();
    /** Para la huella de lo capturado (si no cambia entre dos envíos, el correo salió sin actualizar). */
    String getRefAvance();
    String getCveCuenta();
    String getNomCuenta();
    String getRefCorreoCuenta();
    String getDesFirma();
    /** Al enviar, quitar las actividades manuales concluidas que no se repiten (limpiar_concluidas de la 4.13). */
    Boolean getIndLimpiarConcluidas();
}
