package mx.gob.imss.mssice.cuentas.helpers;

import mx.gob.imss.mssice.cuentas.dto.CuentaDto;
import mx.gob.imss.mssice.cuentas.projection.CuentaProjection;
import org.springframework.stereotype.Component;

@Component
public class CuentaMapper {

    public CuentaDto toCuentaDto(CuentaProjection c) {
        return CuentaDto.builder()
                .idCuenta(c.getIdCuenta()).cveCuenta(c.getCveCuenta()).nomCuenta(c.getNomCuenta())
                .refCorreo(c.getRefCorreo()).cveRol(c.getCveRol()).desRol(c.getDesRol())
                .indPendiente(c.getIndPendiente()).stpUltimoAcceso(c.getStpUltimoAcceso())
                .build();
    }
}
