package mx.gob.imss.mssice.envios.helpers;

import mx.gob.imss.mssice.envios.dto.EnvioDto;
import mx.gob.imss.mssice.envios.projection.EnvioProjection;
import org.springframework.stereotype.Component;

@Component
public class EnvioMapper {

    public EnvioDto toEnvioDto(EnvioProjection p) {
        return EnvioDto.builder()
                .idEnvio(p.getIdEnvio()).idProyecto(p.getIdProyecto()).nomProyecto(p.getNomProyecto())
                .cveDisparoEnvio(p.getCveDisparo()).desDisparoEnvio(p.getDesDisparo())
                .cveEstadoEnvio(p.getCveEstado()).desEstadoEnvio(p.getDesEstado())
                .refDestinatarios(p.getRefDestinatarios()).desAsunto(p.getDesAsunto()).desDetalle(p.getDesDetalle())
                .indSinCambios(p.getIndSinCambios()).stpEnvio(p.getStpEnvio()).cveUsuario(p.getCveUsuarioAlta())
                .build();
    }
}
