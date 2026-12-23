package mx.gob.imss.mssice.equipo.projection;

import java.time.Instant;
import java.time.LocalDate;

/** Un proyecto vigente con sus conteos ya calculados en SQL (EquipoRepository.proyectos). */
public interface ProyectoEquipoProjection {
    Long getIdProyecto();
    String getNomProyecto();
    String getCveCuenta();
    String getNomCuenta();
    Boolean getIndPausado();
    String getRefHoraEnvio();
    /** Días del envío semanal, «0,2,4» (0 = lunes, sicec_dia_semana). */
    String getDiasSemanal();
    LocalDate getFecUltimoEnvio();
    String getCveHuellaEnvio();
    String getRefAvance();
    String getDesNota();
    String getNomSprint();
    /** hu, cp o tareas: de dónde sale el avance (analisis_proyecto de la 4.13). */
    String getCveFuenteAvance();
    Integer getNumAvanceHechas();
    Integer getNumAvanceTotal();
    Integer getNumHallazgos();
    Integer getNumHallazgosAbiertos();
    Instant getStpUltimoEnvio();
    Boolean getIndUltimoSinCambios();
    String getDesUltimoAsunto();
    Integer getNumErroresRecientes();
    Integer getNumEnviosSemana();
}
