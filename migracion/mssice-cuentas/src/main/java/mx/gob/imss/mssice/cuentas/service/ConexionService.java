package mx.gob.imss.mssice.cuentas.service;

import mx.gob.imss.mssice.cuentas.dto.ConexionSolicitudDto;
import mx.gob.imss.mssice.cuentas.dto.ResponseServiceDto;

/** «Mi conexión»: la cuenta del Instituto con que SICE entra a TFS y al correo a nombre de quien llama. */
public interface ConexionService {
    ResponseServiceDto consultar();

    ResponseServiceDto guardar(ConexionSolicitudDto solicitud);

    /** «Quitar mi contraseña»: la persona la retira cuando quiera; SICE deja de usarla y la vuelve a pedir. */
    ResponseServiceDto quitar();
}
