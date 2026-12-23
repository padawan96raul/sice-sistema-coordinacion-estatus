package mx.gob.imss.mssice.envios.correo;

import java.text.Normalizer;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Utilidades de texto del correo. Port de sice/texto.py y de contexto_marcadores de la 4.13, que es el oráculo:
 * las pruebas comparan contra lo que la 4.13 devolvía.
 */
public final class TextoCorreo {

    static final String[] MESES = {"enero", "febrero", "marzo", "abril", "mayo", "junio", "julio",
            "agosto", "septiembre", "octubre", "noviembre", "diciembre"};
    static final String[] DIAS = {"Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"};

    private static final Pattern MARCADOR = Pattern.compile("\\{(\\w+)\\}");
    private static final Pattern NUMERO_INICIAL = Pattern.compile("^\\s*(\\d+)");
    private static final Map<String, Integer> PALABRAS_SEVERIDAD = Map.ofEntries(
            Map.entry("critica", 1), Map.entry("critical", 1), Map.entry("bloqueante", 1), Map.entry("blocker", 1),
            Map.entry("alta", 2), Map.entry("high", 2), Map.entry("mayor", 2), Map.entry("major", 2),
            Map.entry("media", 3), Map.entry("medium", 3), Map.entry("moderada", 3),
            Map.entry("baja", 4), Map.entry("low", 4), Map.entry("menor", 4), Map.entry("minor", 4),
            Map.entry("cosmetica", 5), Map.entry("trivial", 5));

    private TextoCorreo() {
    }

    public static String fechaLarga(LocalDate d) {
        return d.getDayOfMonth() + " de " + MESES[d.getMonthValue() - 1] + " de " + d.getYear();
    }

    public static LocalDate lunesDe(LocalDate d) {
        return d.with(DayOfWeek.MONDAY);
    }

    /** «del 14 al 18 de diciembre» o «del 29 de diciembre al 2 de enero». */
    public static String textoSemana(LocalDate d) {
        LocalDate lunes = lunesDe(d);
        LocalDate viernes = lunes.plusDays(4);
        if (lunes.getMonth() == viernes.getMonth())
            return "del " + lunes.getDayOfMonth() + " al " + viernes.getDayOfMonth() + " de " + MESES[viernes.getMonthValue() - 1];
        return "del " + lunes.getDayOfMonth() + " de " + MESES[lunes.getMonthValue() - 1] + " al "
                + viernes.getDayOfMonth() + " de " + MESES[viernes.getMonthValue() - 1];
    }

    /** {@code cveSaludo} es la clave de sicec_saludo; «auto» depende de la hora local del envío. */
    public static String saludo(String cveSaludo, LocalDateTime momento) {
        String s = cveSaludo == null ? "auto" : cveSaludo;
        return switch (s) {
            case "buenos_dias" -> "Buenos días";
            case "buenas_tardes" -> "Buenas tardes";
            case "buenas_noches" -> "Buenas noches";
            default -> momento.getHour() < 12 ? "Buenos días" : momento.getHour() < 19 ? "Buenas tardes" : "Buenas noches";
        };
    }

    /** Sustituye {campo} por su valor; deja intactos los campos desconocidos. */
    public static String rellenar(String texto, Map<String, String> ctx) {
        if (texto == null) return "";
        Matcher m = MARCADOR.matcher(texto);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String valor = ctx.get(m.group(1));
            m.appendReplacement(sb, Matcher.quoteReplacement(valor != null ? valor : m.group(0)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    public static String escapar(String texto) {
        if (texto == null) return "";
        StringBuilder sb = new StringBuilder(texto.length());
        for (char c : texto.toCharArray()) {
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#x27;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    /** Texto plano a HTML seguro: saltos de línea a {@code <br>} y líneas con «- », «• » o «* » a viñetas. */
    public static String aHtml(String texto, Map<String, String> ctx) {
        String[] lineas = rellenar(texto, ctx).replace("\r\n", "\n").split("\n", -1);
        List<String> salida = new ArrayList<>();
        List<String> parrafo = new ArrayList<>();
        List<String> lista = new ArrayList<>();
        for (String linea : lineas) {
            String s = linea.strip();
            String inicio = s.length() >= 2 ? s.substring(0, 2) : s;
            if (inicio.equals("- ") || inicio.equals("• ") || inicio.equals("* ")) {
                volcarParrafo(salida, parrafo);
                lista.add(escapar(s.substring(2).strip()));
            } else {
                volcarLista(salida, lista);
                parrafo.add(escapar(linea));
            }
        }
        volcarParrafo(salida, parrafo);
        volcarLista(salida, lista);
        return String.join("", salida);
    }

    private static void volcarParrafo(List<String> salida, List<String> parrafo) {
        if (!parrafo.isEmpty()) {
            salida.add(String.join("<br>", parrafo));
            parrafo.clear();
        }
    }

    private static void volcarLista(List<String> salida, List<String> lista) {
        if (!lista.isEmpty()) {
            StringBuilder items = new StringBuilder();
            lista.forEach(x -> items.append("<li>").append(x).append("</li>"));
            salida.add("<ul style=\"margin:0 0 0 22px;padding:0;\">" + items + "</ul>");
            lista.clear();
        }
    }

    /**
     * Acentos y ñ como entidades (&#225;): el cuerpo queda en ASCII y se ve igual en cualquier cliente de correo
     * aunque cambie la codificación en el camino (html_ascii de la 4.13).
     */
    public static String htmlAscii(String html) {
        StringBuilder sb = new StringBuilder(html.length() + 64);
        html.codePoints().forEach(cp -> {
            if (cp < 128) sb.append((char) cp);
            else sb.append("&#").append(cp).append(';');
        });
        return sb.toString();
    }

    /** round() de Python redondea los .5 al par; se conserva para que el porcentaje sea el mismo que en la 4.13. */
    public static int porcentaje(int parte, int total) {
        return total == 0 ? 0 : (int) Math.rint(parte * 100.0 / total);
    }

    public static int ordenSeveridad(String severidad) {
        Matcher m = NUMERO_INICIAL.matcher(severidad == null ? "" : severidad);
        if (m.find()) return Integer.parseInt(m.group(1));
        String palabra = sinAcentos(severidad == null ? "" : severidad.toLowerCase(Locale.ROOT)).replaceAll("[^a-z]", "");
        return PALABRAS_SEVERIDAD.getOrDefault(palabra, 9);
    }

    /** Días del daily: [0..4] → «De lunes a viernes»; [0,2,4] → «Lunes, miércoles y viernes». Sin días, de lunes a viernes. */
    public static String textoDiasDaily(List<Integer> dias) {
        TreeSet<Integer> sel = new TreeSet<>();
        (dias == null || dias.isEmpty() ? List.of(0, 1, 2, 3, 4) : dias).stream().filter(d -> d >= 0 && d <= 6).forEach(sel::add);
        if (sel.isEmpty()) return "";
        List<Integer> orden = new ArrayList<>(sel);
        List<String> nombres = orden.stream().map(i -> DIAS[i].toLowerCase(Locale.ROOT)).toList();
        boolean seguidos = orden.get(orden.size() - 1) - orden.get(0) == orden.size() - 1;
        if (orden.size() > 2 && seguidos)
            return "De " + nombres.get(0) + " a " + nombres.get(nombres.size() - 1);
        if (orden.size() == 1)
            return orden.get(0) < 5 ? "Los " + nombres.get(0) : "Los " + nombres.get(0) + "s";
        String ultimo = nombres.get(nombres.size() - 1);
        String t = String.join(", ", nombres.subList(0, nombres.size() - 1))
                + (ultimo.startsWith("i") || ultimo.startsWith("hi") ? " e " : " y ") + ultimo;
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    static String sinAcentos(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
