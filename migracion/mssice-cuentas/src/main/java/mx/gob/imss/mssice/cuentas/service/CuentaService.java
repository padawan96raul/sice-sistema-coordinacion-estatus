package mx.gob.imss.mssice.cuentas.service;

import mx.gob.imss.mssice.cuentas.dto.CuentaSolicitudDto;
import mx.gob.imss.mssice.cuentas.dto.ResponseServiceDto;

public interface CuentaService {
    ResponseServiceDto consultarCuentas(String busqueda, int pagina, int tamano);
    ResponseServiceDto consultarCuenta(Long idCuenta);
    ResponseServiceDto registrarCuenta(CuentaSolicitudDto solicitud);
    ResponseServiceDto actualizarCuenta(Long idCuenta, CuentaSolicitudDto solicitud);
    ResponseServiceDto darDeBaja(Long idCuenta);
    /** Solo modo local: nueva contrasena temporal para la cuenta (la desbloquea). */
    ResponseServiceDto restablecerContrasena(Long idCuenta);
}
