package mx.gob.imss.mssice.envios.correo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Los valores esperados salen de calcular_avance de la 4.13 corrido con el mismo JSON (el oráculo). */
public class AvanceTest {

    public static final String JSON = """
            {"titulo":"Sprint 4 (demo)","ejecucion":{"mostrar":true,"modo_total":"promedio","identificados":"40","filas":[
             {"nombre":"HU-01 Alta <demo>","total":8,"exitosos":5,"fallidos":0,"pendientes":"","obs":"Issues abiertos"},
             {"nombre":"HU-02 Consulta","total":3,"exitosos":2,"fallidos":1,"pendientes":"","obs":""},
             {"nombre":"HU-03 Baja","total":0,"exitosos":0,"fallidos":0,"pendientes":"2","obs":"NA"}]},
             "resumen":{"mostrar":true,"titulo":"","actividades":[
              {"nombre":"Análisis de Prototipo","avance":"98.8","peso":10,"fuente":"manual"},
              {"nombre":"Diseño de casos","avance":0,"peso":30,"fuente":"manual"},
              {"nombre":"Ejecución de pruebas","avance":0,"peso":60,"fuente":"ejecucion"}]},
             "enlaces":{"mostrar":true,"lista":[
              {"texto":"Detalle del sprint:","url":"https://tfs.ejemplo.mx/sprint"},
              {"texto":"Ver {enlace} para el tablero","url":"https://tfs.ejemplo.mx/t"},
              {"texto":"Para el detalle (SharePoint):","url":""},
              {"texto":"Sin url","url":"javascript:alert(1)"}],
              "recordatorio":"** Recuerda:\\n* Usuario {proyecto}\\n* Alta"}}
            """;

    @Test
    void calculaComoLa413() {
        AvanceCalculado c = AvanceCalculado.de(Avance.leer(JSON));
        assertThat(c.ejecucion().mostrar()).isTrue();
        assertThat(c.ejecucion().filas()).extracting(AvanceCalculado.FilaCalculada::pct).containsExactly(62, 100, 0);
        assertThat(c.ejecucion().filas()).extracting(AvanceCalculado.FilaCalculada::pendientes).containsExactly(3, 0, 2);
        assertThat(c.ejecucion().tot()).isEqualTo(new AvanceCalculado.Totales(11, 7, 1, 5, 81, 40, 27.5));
        // «Diseño» guardado como manual antes de la v4.8 se calcula de la tabla.
        assertThat(c.resumen().actividades()).extracting(AvanceCalculado.ActividadCalculada::avance).containsExactly(98.8, 27.5, 81.0);
        assertThat(c.resumen().actividades().get(1).fuente()).isEqualTo("diseno");
        assertThat(AvanceCalculado.dosDecimales(c.resumen().total())).isEqualTo("66.73");
        assertThat(AvanceCalculado.fmtPct(27.5)).isEqualTo("27.50");
        assertThat(AvanceCalculado.fmtPct(81)).isEqualTo("81");
        // La fila de SharePoint sin enlace no se envía; {enlace} parte el texto.
        assertThat(c.enlaces().lista()).extracting(AvanceCalculado.EnlaceCalculado::antes).containsExactly("Detalle del sprint:", "Ver", "Sin url");
        assertThat(c.enlaces().lista().get(1).despues()).isEqualTo("para el tablero");
        // Diferencia intencional: un título de resumen vacío usa el de siempre (la 4.13 pintaba un encabezado vacío).
        assertThat(c.resumen().titulo()).isEqualTo(Avance.TITULO_RESUMEN_DEFAULT);
    }

    @Test
    void totalPorCasosDePrueba() {
        AvanceCalculado c = AvanceCalculado.de(Avance.leer(JSON.replace("\"promedio\"", "\"cp\"")));
        assertThat(c.ejecucion().tot().pct()).isEqualTo(73);
        assertThat(AvanceCalculado.dosDecimales(c.resumen().total())).isEqualTo("61.93");
    }

    @Test
    void vacioRotoOAusenteNoFallaYNoPintaNada() {
        for (String j : new String[]{null, "", "{}", "no es json", "[1,2]"}) {
            Avance a = Avance.leer(j);
            assertThat(a.capturado()).isFalse();
            AvanceCalculado c = AvanceCalculado.de(a);
            assertThat(c.ejecucion().mostrar()).isFalse();
            assertThat(c.resumen().mostrar()).isFalse();
            assertThat(c.enlaces().mostrar()).isFalse();
        }
    }

    @Test
    void paraCapturaProponeLoDeSiempreYConservaLoGuardado() {
        Avance vacio = Avance.leer(null).paraCaptura();
        assertThat(vacio.resumen().actividades()).isEqualTo(Avance.ACTIVIDADES_DEFAULT);
        assertThat(vacio.enlaces().mostrar()).isFalse();
        assertThat(vacio.enlaces().lista()).extracting(Avance.Enlace::texto).isEqualTo(Avance.ENLACES_DEFAULT);
        assertThat(vacio.enlaces().recordatorio()).isEqualTo(Avance.RECORDATORIO_DEFAULT);

        Avance guardado = Avance.leer(JSON).paraCaptura();
        assertThat(guardado.enlaces().lista()).hasSize(4);
        assertThat(guardado.ejecucion().identificados()).isEqualTo(40);
        assertThat(guardado.ejecucion().filas().get(2).pendientes()).isEqualTo(2);
        assertThat(guardado.ejecucion().filas().get(0).pendientes()).isNull();
    }

    @Test
    void elJsonGuardadoSeVuelveALeerIgual() {
        Avance a = Avance.leer(JSON);
        Avance otra = Avance.leer(a.aJson());
        assertThat(otra).isEqualTo(a);
        assertThat(a.aJson()).contains("\"diseno_auto_v48\":true");
    }

    @Test
    void elCorreoLlevaLasTablasYLosEnlaces() {
        DatosCorreo d = new DatosCorreo("Cartillas (demo)", null, null, "auto", "Hola.", null, null, "Sin bloqueos.", "Saludos.",
                false, "Ana (demo)", "Ana (demo)", List.of(), List.of(), List.of(), Set.of(), List.of(),
                LocalDateTime.of(2026, 12, 18, 9, 30), Avance.leer(JSON));
        CorreoArmado c = ArmadorCorreo.armar(d);
        assertThat(c.html())
                .contains("<b>Sprint 4 (demo)</b>")
                .contains("HU-01 Alta &lt;demo&gt;")
                .contains("background:#fff2cc;\">62%</td>")
                .contains(">100%</td>")
                .contains("font-weight:bold;\">81%</td>")
                .contains("% Total a reportar</td>")
                .contains(">66.73</td>")
                .contains(">98.80</td>")
                .contains(">27.50</td>")
                .contains("2. Ver <a href=\"https://tfs.ejemplo.mx/t\" style=\"color:#1f3a75;\">https://tfs.ejemplo.mx/t</a> para el tablero **")
                .doesNotContain("SharePoint")
                .doesNotContain("href=\"javascript:")
                .contains("3. Sin url javascript:alert(1) **")
                .contains("<li>Usuario Cartillas (demo)</li>");
        // Orden de la 4.13: ejecución y resumen antes de la nota; los enlaces después.
        assertThat(c.html().indexOf("% Ejecuci")).isLessThan(c.html().indexOf("<b>Nota:</b>"));
        assertThat(c.html().indexOf("<b>Nota:</b>")).isLessThan(c.html().indexOf("1. Detalle del sprint:"));
        assertThat(c.html().chars().allMatch(ch -> ch < 128)).isTrue();
        assertThat(c.texto())
                .contains("HU-01 Alta <demo> | 8 | 62% | 5 | 0 | 3 | Issues abiertos")
                .contains("TOTAL | 11 | 81% | 7 | 1 | 5")
                .contains("2. Diseño de casos: 27.50")
                .contains("% Total a reportar: 66.73")
                .contains("2. Ver https://tfs.ejemplo.mx/t para el tablero **");
    }
}
