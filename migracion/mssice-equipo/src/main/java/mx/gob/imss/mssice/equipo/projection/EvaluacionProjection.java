package mx.gob.imss.mssice.equipo.projection;

import java.time.Instant;

public interface EvaluacionProjection {
    Long getIdEvaluacion();
    String getCvePantalla();
    String getCveOpinion();
    String getDesOpinion();
    String getDesComentario();
    String getCveCuenta();
    String getNomCuenta();
    Instant getStpAlta();
}
