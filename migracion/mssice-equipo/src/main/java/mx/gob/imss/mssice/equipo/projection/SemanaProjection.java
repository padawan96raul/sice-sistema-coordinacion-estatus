package mx.gob.imss.mssice.equipo.projection;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Estatus guardado de una semana (sicet_estatus_semanal). */
public interface SemanaProjection {
    LocalDate getFecSemana();
    BigDecimal getPorAvanceCp();
    Integer getNumCpIdentificados();
    Integer getNumCpDisenados();
    Integer getNumHallazgosAbiertos();
    Integer getNumHallazgosTotal();
}
