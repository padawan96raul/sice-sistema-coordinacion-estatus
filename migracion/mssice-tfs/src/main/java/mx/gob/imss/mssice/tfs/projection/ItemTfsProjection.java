package mx.gob.imss.mssice.tfs.projection;

import java.time.Instant;

public interface ItemTfsProjection {

    Long getIdItemTfs();

    String getCveTipoItemTfs();

    Integer getNumItemTfs();

    String getDesTitulo();

    String getTipWorkItemTfs();

    String getNomEstadoTfs();

    String getNomAsignado();

    String getNomSeveridad();

    String getNomPrioridad();

    String getNomArea();

    String getDesEtiquetas();

    String getNomIteracion();

    Instant getStpCreadoTfs();

    Instant getStpModificadoTfs();

    String getRefUrl();
}
