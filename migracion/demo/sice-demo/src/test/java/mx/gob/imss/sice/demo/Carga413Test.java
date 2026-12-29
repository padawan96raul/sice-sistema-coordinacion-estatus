package mx.gob.imss.sice.demo;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Las conversiones de la carga de la 4.13 dan lo mismo que cargar_4_13.py. */
class Carga413Test {

    @Test
    void lasFechasDeLaCuatroTreceSonHoraDeMexico() {
        OffsetDateTime t = Carga413.ts("2026-12-18 10:30:00");
        assertEquals(OffsetDateTime.of(2026, 12, 18, 10, 30, 0, 0, ZoneOffset.ofHours(-6)), t);
        assertEquals(OffsetDateTime.of(2026, 12, 18, 10, 30, 0, 0, ZoneOffset.ofHours(-6)), Carga413.ts("2026-12-18T10:30:00.123456"));
        assertEquals(LocalDate.of(2026, 12, 14), Carga413.fecha("2026-12-14"));
        assertNull(Carga413.ts("ayer"));
        assertNull(Carga413.ts(""));
    }

    @Test
    void losCorreosSeSeparanComoEnLaCuatroTrece() {
        assertEquals(List.of(new Carga413.Correo("Ing. Sofía Ramírez", "sofia.demo@ejemplo.mx"), new Carga413.Correo(null, "luis.demo@ejemplo.mx")),
                Carga413.correos("Ing. Sofía Ramírez <Sofia.Demo@ejemplo.mx>; luis.demo@ejemplo.mx\nSOFIA.DEMO@ejemplo.mx"));
        assertEquals(List.of(new Carga413.Correo("Ramírez, Sofía", "sofia.demo@ejemplo.mx")),
                Carga413.correos("\"Ramírez, Sofía\" <sofia.demo@ejemplo.mx>"));
        assertEquals(List.of(), Carga413.correos(null));
    }

    @Test
    void losDashboardsPasanAJsonYLosNombresDeArchivoSeLimpian() {
        assertEquals("[{\"titulo\": \"Avance \\\"QA\\\"\", \"url\": \"http://tfs.ejemplo.local/d\"}, {\"titulo\": \"Solo título\", \"url\": \"\"}]",
                Carga413.dashboardsJson("Avance \"QA\" | http://tfs.ejemplo.local/d\n\nSolo título"));
        assertNull(Carga413.dashboardsJson("  \n"));
        assertEquals("Diseno_de_casos.png", Carga413.nombreSeguro("Diseño de casos.png"));
        assertEquals("n", Carga413.nombreSeguro("ñ"));
        assertEquals("archivo", Carga413.nombreSeguro("…"));
        assertEquals("img.png", Carga413.nombreSeguro("C:\\\\adjuntos\\\\img.png"));
    }
}
