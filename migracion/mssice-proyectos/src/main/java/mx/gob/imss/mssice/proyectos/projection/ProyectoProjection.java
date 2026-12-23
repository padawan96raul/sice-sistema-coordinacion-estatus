package mx.gob.imss.mssice.proyectos.projection;

import java.time.Instant;

/** Un getter por alias del SELECT de ProyectoRepository (alias en camelCase y entre comillas). */
public interface ProyectoProjection {

    Long getIdProyecto();

    String getNomProyecto();

    String getCveCuenta();

    String getNomCuenta();

    String getNomDestinatario();

    String getDesAsunto();

    String getCveSaludo();

    String getDesIntro();

    String getDesCierre();

    String getRefHoraEnvio();

    Boolean getIndPausado();

    String getCveAgrupacionCaso();

    Integer getNumDestinatarios();

    Instant getStpAlta();

    /** Claves del envío semanal separadas por coma ("0,3"); null si no tiene días. */
    String getRefDiasEnvio();
}
