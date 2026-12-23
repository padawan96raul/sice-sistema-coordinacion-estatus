package mx.gob.imss.mssice.envios.projection;

import java.time.Instant;

public interface EnvioProjection {
    Long getIdEnvio();
    Long getIdProyecto();
    String getNomProyecto();
    String getCveDisparo();
    String getDesDisparo();
    String getCveEstado();
    String getDesEstado();
    String getRefDestinatarios();
    String getDesAsunto();
    String getDesDetalle();
    Boolean getIndSinCambios();
    Instant getStpEnvio();
    String getCveUsuarioAlta();
}
