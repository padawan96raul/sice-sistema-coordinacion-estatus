package mx.gob.imss.mssice.envios.service.implement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import mx.gob.imss.mssice.envios.dto.AvanceDto;
import mx.gob.imss.mssice.envios.exception.IntentionalException;
import org.junit.jupiter.api.Test;

class ValidadorAvanceTest {

    private static AvanceDto conFila(AvanceDto.Fila f) {
        return new AvanceDto(null, new AvanceDto.Ejecucion(true, null, null, List.of(f)), null, null, null, null, null, null);
    }

    private static AvanceDto conActividad(AvanceDto.Actividad a) {
        return new AvanceDto(null, null, new AvanceDto.Resumen(true, null, List.of(a)), null, null, null, null, null);
    }

    private static AvanceDto conEnlace(String url) {
        return new AvanceDto(null, null, null, new AvanceDto.Enlaces(true, List.of(new AvanceDto.Enlace("Ver:", url)), null), null, null, null, null);
    }

    private static void rechaza(AvanceDto d, String inicio) {
        assertThatThrownBy(() -> ValidadorAvance.validar(d)).isInstanceOf(IntentionalException.class).hasMessageStartingWith(inicio);
    }

    @Test
    void reglasDeLosRenglones() {
        rechaza(null, "Falta el avance");
        rechaza(conFila(new AvanceDto.Fila("", new BigDecimal("3"), null, null, null, null)), "Renglón 1 de la ejecución: escribe la HU");
        rechaza(conFila(new AvanceDto.Fila("HU", new BigDecimal("-1"), null, null, null, null)), "Renglón 1 de la ejecución: el total de CP");
        rechaza(conFila(new AvanceDto.Fila("HU", BigDecimal.ONE, new BigDecimal("100001"), null, null, null)), "Renglón 1 de la ejecución: los exitosos");
        rechaza(conFila(new AvanceDto.Fila("x".repeat(301), BigDecimal.ONE, null, null, null, null)), "Renglón 1 de la ejecución: el nombre admite");
        rechaza(new AvanceDto(null, new AvanceDto.Ejecucion(true, "suma", null, List.of()), null, null, null, null, null, null), "El total de ejecución");
        rechaza(new AvanceDto(null, new AvanceDto.Ejecucion(true, null, null, Collections.nCopies(301,
                new AvanceDto.Fila("HU", BigDecimal.ONE, null, null, null, null))), null, null, null, null, null, null), "La tabla de ejecución admite");
    }

    @Test
    void reglasDeActividadesYEnlaces() {
        rechaza(conActividad(new AvanceDto.Actividad("A", new BigDecimal("100.5"), null, null)), "Actividad 1: el avance va de 0 a 100");
        rechaza(conActividad(new AvanceDto.Actividad("A", new BigDecimal("33.333"), null, null)), "Actividad 1: el avance va de 0 a 100");
        rechaza(conActividad(new AvanceDto.Actividad("A", null, null, "otra")), "Actividad 1: el avance sale de");
        rechaza(conEnlace("javascript:alert(1)"), "Enlace 1: la direcci");
        rechaza(conEnlace("ftp://x"), "Enlace 1: la direcci");
        rechaza(new AvanceDto(null, null, null, null, "n".repeat(4001), null, null, null), "La nota admite");
    }

    @Test
    void aceptaLoValidoYNormaliza() throws IntentionalException {
        ValidadorAvance.Resultado r = ValidadorAvance.validar(new AvanceDto(null, null,
                new AvanceDto.Resumen(null, null, List.of(new AvanceDto.Actividad("A", new BigDecimal("98.80"), new BigDecimal("10.0"), "DISENO"),
                        new AvanceDto.Actividad(" ", null, null, null))),
                conEnlace("HTTPS://tfs.ejemplo.mx").enlaces(), null, null, null, null));
        assertThat(r.avance().resumen().actividades()).hasSize(1);
        assertThat(r.avance().resumen().actividades().get(0).fuente()).isEqualTo("diseno");
        assertThat(r.avance().resumen().actividades().get(0).avance()).isEqualTo(98.8);
        assertThat(r.avance().resumen().mostrar()).isTrue();
        assertThat(r.avance().ejecucion().modoTotal()).isEqualTo("promedio");
        assertThat(r.avance().enlaces().lista()).hasSize(1);
        assertThat(r.nota()).isEmpty();
    }
}
