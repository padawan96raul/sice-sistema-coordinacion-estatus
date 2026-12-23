package mx.gob.imss.mssice.tfs.helpers;

import mx.gob.imss.mssice.tfs.dto.ConteoTipoDto;
import mx.gob.imss.mssice.tfs.dto.ItemTfsDto;
import mx.gob.imss.mssice.tfs.projection.ConteoTipoProjection;
import mx.gob.imss.mssice.tfs.projection.ItemTfsProjection;
import org.springframework.stereotype.Component;

/** Projection → DTO, sin lógica. */
@Component
public class TfsMapper {

    public ItemTfsDto toItemDto(ItemTfsProjection p) {
        return ItemTfsDto.builder()
                .idItemTfs(p.getIdItemTfs()).cveTipoItemTfs(p.getCveTipoItemTfs()).numItemTfs(p.getNumItemTfs())
                .desTitulo(p.getDesTitulo()).tipWorkItemTfs(p.getTipWorkItemTfs()).nomEstadoTfs(p.getNomEstadoTfs())
                .nomAsignado(p.getNomAsignado()).nomSeveridad(p.getNomSeveridad()).nomPrioridad(p.getNomPrioridad())
                .nomArea(p.getNomArea()).desEtiquetas(p.getDesEtiquetas()).nomIteracion(p.getNomIteracion())
                .stpCreadoTfs(p.getStpCreadoTfs()).stpModificadoTfs(p.getStpModificadoTfs()).refUrl(p.getRefUrl())
                .build();
    }

    public ConteoTipoDto toConteoDto(ConteoTipoProjection p) {
        return ConteoTipoDto.builder()
                .cveTipoItemTfs(p.getCveTipoItemTfs()).desTipoItemTfs(p.getDesTipoItemTfs())
                .numElementos(p.getNumElementos()).stpUltimaCarga(p.getStpUltimaCarga())
                .build();
    }
}
