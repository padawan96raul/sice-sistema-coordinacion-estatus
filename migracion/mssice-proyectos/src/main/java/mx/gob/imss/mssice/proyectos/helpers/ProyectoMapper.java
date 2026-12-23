package mx.gob.imss.mssice.proyectos.helpers;

import java.util.List;
import mx.gob.imss.mssice.proyectos.dto.DestinatarioDto;
import mx.gob.imss.mssice.proyectos.dto.IntegranteDto;
import mx.gob.imss.mssice.proyectos.dto.ProyectoDto;
import mx.gob.imss.mssice.proyectos.projection.DestinatarioProjection;
import mx.gob.imss.mssice.proyectos.projection.IntegranteProjection;
import mx.gob.imss.mssice.proyectos.projection.ProyectoProjection;
import org.springframework.stereotype.Component;

/** Projection -> DTO, sin logica. */
@Component
public class ProyectoMapper {

    public ProyectoDto toProyectoDto(ProyectoProjection p) {
        return ProyectoDto.builder()
                .idProyecto(p.getIdProyecto())
                .nomProyecto(p.getNomProyecto())
                .cveCuenta(p.getCveCuenta())
                .nomCuenta(p.getNomCuenta())
                .nomDestinatario(p.getNomDestinatario())
                .desAsunto(p.getDesAsunto())
                .cveSaludo(p.getCveSaludo())
                .desIntro(p.getDesIntro())
                .desCierre(p.getDesCierre())
                .refHoraEnvio(p.getRefHoraEnvio())
                .indPausado(p.getIndPausado())
                .cveAgrupacionCaso(p.getCveAgrupacionCaso())
                .numDestinatarios(p.getNumDestinatarios())
                .stpAlta(p.getStpAlta())
                .diasEnvio(p.getRefDiasEnvio() == null || p.getRefDiasEnvio().isBlank() ? List.of()
                        : List.of(p.getRefDiasEnvio().split(",")))
                .build();
    }

    public ProyectoDto toProyectoDto(ProyectoProjection p, List<DestinatarioProjection> destinatarios) {
        ProyectoDto dto = toProyectoDto(p);
        dto.setDestinatarios(destinatarios.stream().map(this::toDestinatarioDto).toList());
        return dto;
    }

    public ProyectoDto toProyectoDto(ProyectoProjection p, List<DestinatarioProjection> destinatarios,
                                     List<IntegranteProjection> integrantes) {
        ProyectoDto dto = toProyectoDto(p, destinatarios);
        dto.setIntegrantes(integrantes.stream().map(this::toIntegranteDto).toList());
        return dto;
    }

    public IntegranteDto toIntegranteDto(IntegranteProjection i) {
        return IntegranteDto.builder().nomIntegrante(i.getNomIntegrante()).refCorreo(i.getRefCorreo()).build();
    }

    public DestinatarioDto toDestinatarioDto(DestinatarioProjection d) {
        return DestinatarioDto.builder()
                .cveTipoDestinatario(d.getCveTipoDestinatario())
                .nomDestinatario(d.getNomDestinatario())
                .refCorreo(d.getRefCorreo())
                .build();
    }
}
