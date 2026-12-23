package mx.gob.imss.mssice.envios.helpers;

import java.math.BigDecimal;
import java.math.RoundingMode;
import mx.gob.imss.mssice.envios.correo.Avance;
import mx.gob.imss.mssice.envios.correo.AvanceCalculado;
import mx.gob.imss.mssice.envios.dto.AvanceDto;
import mx.gob.imss.mssice.envios.projection.CasoCapturaProjection;
import mx.gob.imss.mssice.envios.projection.TareaCapturaProjection;
import org.springframework.stereotype.Component;

/** Avance del dominio → DTO de la pantalla. Sin lógica: el cálculo ya viene hecho en AvanceCalculado. */
@Component
public class AvanceMapper {

    public AvanceDto toAvanceDto(Avance a, AvanceCalculado c, String nota, boolean capturado, boolean editable) {
        Avance.Ejecucion ej = a.ejecucion();
        return new AvanceDto(
                a.titulo(),
                new AvanceDto.Ejecucion(ej.mostrar(), ej.modoTotal(), ej.identificados() == null ? null : BigDecimal.valueOf(ej.identificados()),
                        ej.filas().stream().map(f -> new AvanceDto.Fila(f.nombre(), BigDecimal.valueOf(f.total()), BigDecimal.valueOf(f.exitosos()),
                                BigDecimal.valueOf(f.fallidos()), f.pendientes() == null ? null : BigDecimal.valueOf(f.pendientes()), f.obs())).toList()),
                new AvanceDto.Resumen(a.resumen().mostrar(), a.resumen().titulo(),
                        a.resumen().actividades().stream().map(x -> new AvanceDto.Actividad(x.nombre(), decimal(x.avance()), decimal(x.peso()),
                                x.fuente())).toList()),
                new AvanceDto.Enlaces(a.enlaces().mostrar(),
                        a.enlaces().lista().stream().map(e -> new AvanceDto.Enlace(e.texto(), e.url())).toList(), a.enlaces().recordatorio()),
                nota == null ? "" : nota,
                capturado,
                editable,
                new AvanceDto.Calculo(
                        c.ejecucion().filas().stream().map(f -> new AvanceDto.FilaCalculada(f.pendientes(), f.pct())).toList(),
                        new AvanceDto.Totales(c.ejecucion().tot().total(), c.ejecucion().tot().exitosos(), c.ejecucion().tot().fallidos(),
                                c.ejecucion().tot().pendientes(), c.ejecucion().tot().pct(), c.ejecucion().tot().identificados(),
                                decimal(c.ejecucion().tot().diseno())),
                        c.resumen().actividades().stream().map(x -> decimal(x.avance())).toList(),
                        new BigDecimal(AvanceCalculado.dosDecimales(c.resumen().total())),
                        c.ejecucion().mostrar(), c.resumen().mostrar(), c.enlaces().mostrar()));
    }

    public AvanceDto.Tarea toTareaDto(TareaCapturaProjection t) {
        return new AvanceDto.Tarea(t.getIdTarea(), t.getDesTarea() == null ? "" : t.getDesTarea(), t.getCveEstado(),
                t.getDesObservacion() == null ? "" : t.getDesObservacion(), Boolean.TRUE.equals(t.getIndRecurrente()), t.getCveOrigen(),
                t.getNumItemTfs());
    }

    public AvanceDto.Caso toCasoDto(CasoCapturaProjection c) {
        return new AvanceDto.Caso(c.getIdCaso(), c.getNomArea() == null ? "" : c.getNomArea(),
                BigDecimal.valueOf(c.getNumIdentificados() == null ? 0 : c.getNumIdentificados()),
                BigDecimal.valueOf(c.getNumDisenados() == null ? 0 : c.getNumDisenados()), c.getCveOrigen());
    }

    /** Dos decimales como máximo y sin ceros de sobra: 98.80 → 98.8, 10.0 → 10. */
    private static BigDecimal decimal(double v) {
        BigDecimal d = new BigDecimal(v).setScale(2, RoundingMode.HALF_EVEN).stripTrailingZeros();
        return d.scale() < 0 ? d.setScale(0) : d; // 1E+1 → 10
    }
}
