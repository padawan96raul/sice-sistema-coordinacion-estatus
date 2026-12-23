package mx.gob.imss.mssice.envios.correo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import mx.gob.imss.mssice.envios.correo.Avance.Actividad;
import mx.gob.imss.mssice.envios.correo.Avance.Enlace;
import mx.gob.imss.mssice.envios.correo.Avance.Fila;

/**
 * Porcentajes y totales del avance, listos para el correo y la pantalla. Port de calcular_avance de sice/avance.py (4.13):
 * las pruebas comparan contra lo que la 4.13 devolvía, con su redondeo al par (round() de Python).
 */
public record AvanceCalculado(String titulo, Ejecucion ejecucion, Resumen resumen, Enlaces enlaces) {

    public record FilaCalculada(String nombre, int total, int exitosos, int fallidos, int pendientes, int pct, String obs) {
    }

    /** {@code diseno}: CP de la tabla contra los identificados, con dos decimales. */
    public record Totales(int total, int exitosos, int fallidos, int pendientes, int pct, int identificados, double diseno) {
    }

    public record Ejecucion(boolean mostrar, List<FilaCalculada> filas, Totales tot, String modoTotal) {
    }

    public record ActividadCalculada(String nombre, double avance, double peso, String fuente) {
    }

    public record Resumen(boolean mostrar, String titulo, List<ActividadCalculada> actividades, double total) {
    }

    /** {@code antes} y {@code despues}: el texto partido en {enlace}, que es donde va la URL. */
    public record EnlaceCalculado(String texto, String url, String antes, String despues) {
    }

    public record Enlaces(boolean mostrar, List<EnlaceCalculado> lista, String recordatorio) {
    }

    public static AvanceCalculado de(Avance d) {
        Avance.Ejecucion ej = d.ejecucion();
        List<FilaCalculada> filas = new ArrayList<>();
        for (Fila f : ej.filas()) {
            int total = Math.max(0, f.total());
            int exi = Math.max(0, f.exitosos());
            int fal = Math.max(0, f.fallidos());
            int pend = f.pendientes() != null ? Math.max(0, f.pendientes()) : Math.max(0, total - exi - fal);
            int pct = total == 0 ? 0 : (int) Math.min(100, Math.rint((exi + fal) * 100.0 / total));
            filas.add(new FilaCalculada(f.nombre(), total, exi, fal, pend, pct, f.obs()));
        }
        int tTotal = filas.stream().mapToInt(FilaCalculada::total).sum();
        int tExi = filas.stream().mapToInt(FilaCalculada::exitosos).sum();
        int tFal = filas.stream().mapToInt(FilaCalculada::fallidos).sum();
        int tPend = filas.stream().mapToInt(FilaCalculada::pendientes).sum();
        List<FilaCalculada> conTotal = filas.stream().filter(f -> f.total() > 0).toList();
        int tPct;
        if ("cp".equals(ej.modoTotal()))
            tPct = tTotal == 0 ? 0 : (int) Math.min(100, Math.rint((tExi + tFal) * 100.0 / tTotal));
        else
            tPct = conTotal.isEmpty() ? 0 : (int) Math.rint(conTotal.stream().mapToInt(FilaCalculada::pct).sum() / (double) conTotal.size());
        int ident = ej.identificados() == null || ej.identificados() <= 0 ? tTotal : Math.max(ej.identificados(), tTotal);
        double diseno = ident == 0 ? 0 : redondear(Math.min(100.0, tTotal * 100.0 / ident), 2);
        Totales tot = new Totales(tTotal, tExi, tFal, tPend, tPct, ident, diseno);

        List<Actividad> base = d.resumen().actividades().isEmpty() ? Avance.ACTIVIDADES_DEFAULT : d.resumen().actividades();
        List<ActividadCalculada> acts = new ArrayList<>();
        for (Actividad a : base) {
            double av = a.avance();
            if ("ejecucion".equals(a.fuente()) && !filas.isEmpty()) av = tPct;
            else if ("diseno".equals(a.fuente()) && !filas.isEmpty()) av = diseno;
            acts.add(new ActividadCalculada(a.nombre(), av, a.peso(), a.fuente()));
        }
        double peso = acts.stream().mapToDouble(ActividadCalculada::peso).sum();
        double totalRep = peso != 0 ? acts.stream().mapToDouble(a -> a.avance() * a.peso()).sum() / peso
                : acts.isEmpty() ? 0 : acts.stream().mapToDouble(ActividadCalculada::avance).sum() / acts.size();

        List<EnlaceCalculado> enl = new ArrayList<>();
        for (Enlace e : d.enlaces().lista()) {
            String texto = e.texto() == null ? "" : e.texto().strip();
            String url = e.url() == null ? "" : e.url().strip();
            if ((texto.isEmpty() && url.isEmpty()) || (url.isEmpty() && Avance.RE_SHAREPOINT.matcher(texto).find()))
                continue; // la fila de SharePoint sin enlace capturado no se envía
            int i = texto.indexOf("{enlace}");
            String antes = i >= 0 ? texto.substring(0, i).stripTrailing() : texto;
            String despues = i >= 0 ? texto.substring(i + "{enlace}".length()).strip() : "";
            enl.add(new EnlaceCalculado(texto, url, antes, despues));
        }
        String recordatorio = enl.isEmpty() || d.enlaces().recordatorio() == null ? "" : d.enlaces().recordatorio().replace("{enlace}", "");
        String tituloResumen = d.resumen().titulo() == null || d.resumen().titulo().isBlank()
                ? Avance.TITULO_RESUMEN_DEFAULT : d.resumen().titulo();
        return new AvanceCalculado(d.titulo(),
                new Ejecucion(ej.mostrar() && !filas.isEmpty(), List.copyOf(filas), tot, ej.modoTotal()),
                new Resumen(d.resumen().mostrar() && !d.resumen().actividades().isEmpty(), tituloResumen, List.copyOf(acts), totalRep),
                new Enlaces(d.enlaces().mostrar() && !enl.isEmpty(), List.copyOf(enl), recordatorio));
    }

    /** fmt_pct de la 4.13: 98 → «98», 98.8 → «98.80». */
    public static String fmtPct(double v) {
        return v == Math.rint(v) && !Double.isInfinite(v) ? String.valueOf((long) v) : dosDecimales(v);
    }

    /** '%.2f' de Python: redondea el valor binario exacto al par, no la representación decimal. */
    public static String dosDecimales(double v) {
        return new BigDecimal(v).setScale(2, RoundingMode.HALF_EVEN).toPlainString();
    }

    public static double redondear(double v, int decimales) {
        return new BigDecimal(v).setScale(decimales, RoundingMode.HALF_EVEN).doubleValue();
    }
}
