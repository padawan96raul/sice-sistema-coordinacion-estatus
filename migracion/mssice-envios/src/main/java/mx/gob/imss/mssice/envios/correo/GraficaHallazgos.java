package mx.gob.imss.mssice.envios.correo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import mx.gob.imss.mssice.envios.correo.DatosCorreo.Hallazgo;

/**
 * Gráfico de asignación (estado × responsable, como TFS) y dona de estado del anexo (graficas_correo de app.py y color_estado de
 * sice/metricas.py, 4.13). Puro: recibe los hallazgos y los estados cerrados.
 */
public record GraficaHallazgos(List<Columna> columnas, List<Fila> filas, List<Integer> totales, int total, List<SegmentoEstado> segmentos,
                               byte[] dona) {

    public static final String CID_DONA = "estado_hallazgos";
    static final String[] PASTELES = {"#d9c9e9", "#c4b8ee", "#d3efec", "#fde2c4", "#cfe3f8", "#f6d0de", "#d8ecc8", "#ececec"};
    static final String VERDE = "#008a17";
    static final String AQUA = "#00b894";
    static final String AMARILLO = "#f2a600";
    static final String NARANJA = "#f47230";
    static final String VIOLETA = "#6a4ce2";
    private static final Set<String> ACTIVOS = Set.of("active", "activo", "in progress", "en progreso", "en proceso", "committed", "doing",
            "en revisión", "en revision", "reopened", "reabierto", "abierto", "open");
    private static final Set<String> NUEVOS = Set.of("new", "nuevo", "proposed", "propuesto", "to do", "por hacer", "pendiente");
    private static final String SIN_ASIGNAR = "Sin asignar";
    private static final String SIN_ESTADO = "Sin estado";

    public record Columna(String nombre, String completo, String color) {
    }

    public record Fila(String estado, List<Integer> valores, int total) {
    }

    public record SegmentoEstado(String etiqueta, int valor, String color, int pct) {
    }

    /** null si no hay hallazgos. */
    public static GraficaHallazgos de(List<Hallazgo> hallazgos, Set<String> cerrados) {
        if (hallazgos.isEmpty()) return null;
        Map<String, Integer> porResp = conteo(hallazgos.stream().map(h -> responsable(h.asignado())).toList());
        List<String> resp = new ArrayList<>(porResp.keySet());
        if (resp.size() > 7) {
            resp = new ArrayList<>(resp.subList(0, 6));
            resp.add("Otros");
        }
        final List<String> columnasResp = resp;
        List<String> estados = new ArrayList<>(conteo(hallazgos.stream().map(h -> estado(h.estado())).toList()).keySet());
        estados.sort(Comparator.comparing((String e) -> cerrados.contains(e.toLowerCase(Locale.ROOT))));   // estable: abiertos primero

        Map<String, Integer> celdas = new LinkedHashMap<>();
        for (Hallazgo h : hallazgos) {
            String r = responsable(h.asignado());
            String col = columnasResp.contains(r) ? r : "Otros";
            celdas.merge(estado(h.estado()) + "\u0000" + col, 1, Integer::sum);
        }
        List<Fila> filas = new ArrayList<>();
        for (String e : estados) {
            List<Integer> v = columnasResp.stream().map(r -> celdas.getOrDefault(e + "\u0000" + r, 0)).toList();
            filas.add(new Fila(e, v, v.stream().mapToInt(Integer::intValue).sum()));
        }
        List<Integer> totales = new ArrayList<>();
        for (int i = 0; i < columnasResp.size(); i++) {
            final int j = i;
            totales.add(filas.stream().mapToInt(f -> f.valores().get(j)).sum());
        }
        List<Columna> columnas = new ArrayList<>();
        for (int i = 0; i < columnasResp.size(); i++)
            columnas.add(new Columna(nombreCorto(columnasResp.get(i)), columnasResp.get(i), PASTELES[i % PASTELES.length]));

        int total = hallazgos.size();
        List<SegmentoEstado> segs = conteo(hallazgos.stream().map(h -> estado(h.estado())).toList()).entrySet().stream()
                .map(en -> new SegmentoEstado(en.getKey(), en.getValue(), color(en.getKey(), cerrados), TextoCorreo.porcentaje(en.getValue(), total)))
                .toList();
        byte[] dona = DonaPng.dibujar(segs.stream().map(s -> new DonaPng.Segmento(s.valor(), s.color())).toList(), String.valueOf(total), 300, 50);
        return new GraficaHallazgos(List.copyOf(columnas), List.copyOf(filas), List.copyOf(totales), total, segs, dona);
    }

    static String color(String estado, Set<String> cerrados) {
        String s = estado == null ? "" : estado.strip().toLowerCase(Locale.ROOT);
        if (cerrados.contains(s)) return s.contains("resol") || s.contains("resuel") ? AQUA : VERDE;
        if (ACTIVOS.contains(s)) return AMARILLO;
        if (NUEVOS.contains(s)) return NARANJA;
        return VIOLETA;
    }

    /** Conteo de mayor a menor, empates por nombre; los grupos «Sin …» al final (_conteo de la 4.13). */
    static Map<String, Integer> conteo(List<String> valores) {
        Map<String, Integer> c = valores.stream().collect(Collectors.toMap(v -> v, v -> 1, Integer::sum));
        return c.entrySet().stream()
                .sorted(Comparator.comparing((Map.Entry<String, Integer> e) -> e.getKey().startsWith("Sin "))
                        .thenComparing(e -> -e.getValue()).thenComparing(Map.Entry::getKey))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
    }

    static String nombreCorto(String n) {
        String[] p = n.strip().split("\\s+");
        return p.length > 2 ? p[0] + " " + p[1] : n;
    }

    private static String responsable(String a) {
        return a == null || a.isBlank() ? SIN_ASIGNAR : a.strip();
    }

    private static String estado(String e) {
        return e == null || e.isEmpty() ? SIN_ESTADO : e;
    }
}
