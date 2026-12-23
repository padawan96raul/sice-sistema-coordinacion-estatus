package mx.gob.imss.mssice.equipo.projection;

/** Valor distinto de un campo de los hallazgos abiertos: severidad, estado o asignado. */
public interface FiltroProjection {
    String getCveCampo();
    String getValor();
}
