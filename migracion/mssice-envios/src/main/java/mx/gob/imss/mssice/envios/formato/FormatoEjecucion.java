package mx.gob.imss.mssice.envios.formato;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import mx.gob.imss.mssice.envios.correo.Avance;

/**
 * Lee el «Formato de ejecución de CP» lleno (leer y leer_sgmp de formato_excel.py de la 4.13). Acepta, en este orden:
 * <ol>
 *   <li>el formato institucional SGMP_PC_DA_DisEjePbaQA (Diseño y Ejecución de Pruebas): cualquier hoja con «Caso de prueba» y
 *       «Estatus» en sus primeras 15 filas; agrupa por la HU de Observaciones;</li>
 *   <li>la hoja «Casos de prueba» del formato de SICE: una fila por caso;</li>
 *   <li>la hoja «Resumen por HU»: una fila por HU con Total CP, Exitosos, Fallidos y Pendientes.</li>
 * </ol>
 * Si una fila no cumple, el archivo completo se rechaza con todos los errores (hoja, fila y columna) y no se guarda nada.
 */
public final class FormatoEjecucion {

    public static final String HOJA_CRITERIOS = "Criterios de aceptación";
    public static final String HOJA_RESUMEN = "Resumen por HU";
    public static final String HOJA_DETALLE = "Casos de prueba";
    public static final String HOJA_SGMP = "Formato SGMP (Diseño y Ejecución)";
    public static final String ENC_HU = "HU / CU / Módulo / Funcionalidad";
    public static final String ENC_ID = "ID del caso";
    public static final List<String> RESULTADOS = List.of("Exitoso", "Fallido", "Pendiente", "No aplica");
    public static final int FILA_INICIO = 4;   // 1: título, 2: totales, 3: encabezados
    public static final int MAX_TEXTO = 500;
    public static final int MAX_CP = 100_000;

    /** Topes de lo que se guarda (ValidadorAvance): la 4.13 no los tenía al leer el Excel. */
    static final int MAX_FILAS = 300;
    static final int MAX_NOMBRE = 300;
    static final int MAX_OBS = 1000;

    static final Map<String, String> SINONIMOS = new HashMap<>();

    static {
        for (String s : List.of("exitoso", "exitosa", "exito", "aprobado", "passed", "pass", "ok")) SINONIMOS.put(s, "Exitoso");
        for (String s : List.of("fallido", "fallida", "fallo", "failed", "fail", "rechazado")) SINONIMOS.put(s, "Fallido");
        for (String s : List.of("pendiente", "no ejecutado", "not run", "bloqueado", "blocked")) SINONIMOS.put(s, "Pendiente");
        for (String s : List.of("no aplica", "n/a", "na")) SINONIMOS.put(s, "No aplica");
    }

    private static final Pattern CP_RE = Pattern.compile("^\\s*(CP[\\s_-]*\\d+)\\s*[-–—:.)]*\\s*(.*)$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL | Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern HU_RE = Pattern.compile("\\bHU\\s*[-_]?\\s*(\\d+)(\\s+BIS)?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern SEPARADORES_ID = Pattern.compile("[\\s_-]+", Pattern.UNICODE_CHARACTER_CLASS);

    /** Lo que se carga: las filas de la tabla, los CP identificados (solo SGMP; null si no aplica) y de dónde salieron. */
    public record Carga(List<Avance.Fila> filas, Integer identificados, String origen) {
    }

    private FormatoEjecucion() {
    }

    public static Carga leer(String nombreArchivo, byte[] datos) {
        Carga c = leerSinTopes(LibroArchivo.leer(nombreArchivo, datos));
        if (c.filas().size() > MAX_FILAS)
            throw new ErrorFormato("El archivo da " + c.filas().size() + " filas para la tabla de ejecución; el máximo es " + MAX_FILAS + ".");
        return c;
    }

    static Carga leerSinTopes(Map<String, List<List<String>>> hojas) {
        Carga sgmp = leerSgmp(hojas);
        if (sgmp != null) return sgmp;
        Carga detalle = leerDetalle(hojas);
        if (detalle != null) return detalle;
        return leerResumen(hojas);
    }

    // ---------------------------------------------------------------- formato SGMP

    private static final class Caso {
        final String id;
        final String desc;
        final String ciclo;
        final List<String> estatus = new ArrayList<>();
        String hu = "";
        int pasos;

        Caso(String id, String desc, String ciclo) {
            this.id = id;
            this.desc = desc;
            this.ciclo = ciclo;
        }
    }

    private static final class Grupo {
        int total;
        int exitosos;
        int fallidos;
        int pendientes;
        int na;
        final List<String> fallidosIds = new ArrayList<>();
        final List<String> pendientesIds = new ArrayList<>();
    }

    /** null si ninguna hoja tiene la fila de encabezados del formato SGMP. */
    static Carga leerSgmp(Map<String, List<List<String>>> hojas) {
        record Hoja(String nombre, List<List<String>> filas, int inicio, Map<String, Integer> col) {
        }
        List<Hoja> encontradas = new ArrayList<>();
        hojas.forEach((nombre, filas) -> {
            for (int i = 0; i < Math.min(15, filas.size()); i++) {
                List<String> normal = filas.get(i).stream().map(LibroArchivo::norm).toList();
                if (normal.contains("caso de prueba") && normal.contains("estatus")) {
                    Map<String, Integer> col = new HashMap<>();
                    col.put("caso", normal.indexOf("caso de prueba"));
                    col.put("estatus", normal.indexOf("estatus"));
                    for (int k = 0; k < normal.size(); k++) {
                        if (normal.get(k).equals("observaciones") || normal.get(k).equals("observacion")) {
                            col.put("obs", k);
                            break;
                        }
                    }
                    int paso = normal.indexOf("paso");
                    if (paso >= 0) col.put("paso", paso);
                    encontradas.add(new Hoja(nombre, filas, i, col));
                    break;
                }
            }
        });
        if (encontradas.isEmpty()) return null;

        List<String> errores = new ArrayList<>();
        List<Caso> casos = new ArrayList<>();
        int omitidos = 0;
        for (Hoja h : encontradas) {
            String ciclo = ciclo(h.filas(), h.inicio());
            if (ciclo.isEmpty()) ciclo = h.nombre();
            Map<String, Integer> ids = new HashMap<>();
            Caso actual = null;
            for (int idx = h.inicio() + 1; idx < h.filas().size(); idx++) {
                int r = idx + 1;
                List<String> fila = h.filas().get(idx);
                String celda = celda(fila, h.col().get("caso"));
                if (!celda.isEmpty()) {
                    omitidos += cerrar(actual, casos);
                    Matcher m = CP_RE.matcher(celda);
                    if (!m.matches()) {
                        errores.add("«" + h.nombre() + "» fila " + r + ", Caso de prueba: «" + corta(celda, 40)
                                + "» debe empezar con el ID del caso (CP001-…).");
                        actual = null;
                        continue;
                    }
                    String cid = SEPARADORES_ID.matcher(m.group(1)).replaceAll("").toUpperCase(java.util.Locale.ROOT);
                    if (ids.containsKey(cid)) {
                        errores.add("«" + h.nombre() + "» fila " + r + ", Caso de prueba: «" + cid + "» está repetido en la hoja "
                                + "(también en la fila " + ids.get(cid) + ").");
                    }
                    ids.put(cid, r);
                    actual = new Caso(cid, m.group(2).strip(), ciclo);
                }
                if (actual == null) continue;
                String est = celda(fila, h.col().get("estatus"));
                String e = estatusSgmp(est);
                if (e == null) {
                    errores.add("«" + h.nombre() + "» fila " + r + ", Estatus: «" + est + "» no es válido; usa "
                            + String.join(", ", RESULTADOS) + ".");
                } else if (!e.isEmpty()) {
                    actual.estatus.add(e);
                }
                if (h.col().containsKey("paso") && !celda(fila, h.col().get("paso")).isEmpty()) actual.pasos++;
                if (actual.hu.isEmpty() && h.col().containsKey("obs")) {
                    Matcher hu = HU_RE.matcher(celda(fila, h.col().get("obs")));
                    if (hu.find()) actual.hu = String.format("HU%03d", new BigInteger(hu.group(1))) + (hu.group(2) != null ? " BIS" : "");
                }
            }
            omitidos += cerrar(actual, casos);
        }
        if (!errores.isEmpty()) throw new ErrorFormato(errores);
        if (casos.isEmpty())
            throw new ErrorFormato("Encontré la hoja de Diseño y Ejecución, pero no tiene casos de prueba capturados.");

        Map<String, Grupo> grupos = new LinkedHashMap<>();
        for (Caso c : casos) {
            String r;
            if (c.estatus.contains("Fallido")) r = "Fallido";
            else if (c.estatus.contains("Pendiente") || c.estatus.isEmpty()) r = "Pendiente";
            else if (c.estatus.stream().allMatch("No aplica"::equals)) r = "No aplica";
            else r = "Exitoso";
            Grupo g = grupos.computeIfAbsent(c.hu.isEmpty() ? "Sin HU" : c.hu, k -> new Grupo());
            if (r.equals("No aplica")) {
                g.na++;
                continue;
            }
            g.total++;
            switch (r) {
                case "Exitoso" -> g.exitosos++;
                case "Fallido" -> {
                    g.fallidos++;
                    g.fallidosIds.add(c.id);
                }
                default -> {
                    g.pendientes++;
                    g.pendientesIds.add(c.id);
                }
            }
        }
        List<Map.Entry<String, Grupo>> orden = new ArrayList<>(grupos.entrySet());
        orden.sort((a, b) -> {
            boolean sa = a.getKey().equals("Sin HU");
            boolean sb = b.getKey().equals("Sin HU");
            return sa != sb ? Boolean.compare(sa, sb) : a.getKey().compareTo(b.getKey());
        });
        List<Avance.Fila> filas = new ArrayList<>();
        int identificados = omitidos;
        for (Map.Entry<String, Grupo> en : orden) {
            Grupo g = en.getValue();
            identificados += g.total;
            if (g.total == 0) continue;
            List<String> obs = new ArrayList<>();
            if (!g.fallidosIds.isEmpty()) obs.add("Fallidos: " + String.join(", ", g.fallidosIds));
            if (!g.pendientesIds.isEmpty()) obs.add("Pendientes: " + String.join(", ", g.pendientesIds));
            if (g.na > 0) obs.add("No aplica: " + g.na);
            filas.add(new Avance.Fila(en.getKey(), g.total, g.exitosos, g.fallidos, g.pendientes, corta(String.join("; ", obs), MAX_OBS)));
        }
        if (filas.isEmpty()) throw new ErrorFormato("Todos los casos están como «No aplica»; no hay nada que cargar.");
        TreeSet<String> ciclos = new TreeSet<>();
        casos.forEach(c -> ciclos.add(c.ciclo));
        String origen = casos.size() + " casos de prueba del formato SGMP de Diseño y Ejecución (" + String.join(", ", ciclos) + ")";
        if (omitidos > 0) origen += "; " + omitidos + " ID sin descripción ni estatus cuentan como identificados por diseñar";
        return new Carga(filas, identificados, origen);
    }

    /** 1 si el caso se omite (ID reservado sin descripción, estatus ni pasos: cuenta como identificado por diseñar). */
    private static int cerrar(Caso c, List<Caso> casos) {
        if (c == null) return 0;
        if (c.desc.isEmpty() && c.estatus.isEmpty() && c.pasos == 0) return 1;
        casos.add(c);
        return 0;
    }

    /** El valor debajo de la celda «Sprint/Ciclo…» de las filas previas a los encabezados, o vacío. */
    private static String ciclo(List<List<String>> filas, int hasta) {
        for (int i = 0; i < Math.min(hasta, filas.size() - 1); i++) {
            List<String> fila = filas.get(i);
            for (int k = 0; k < fila.size(); k++) {
                if (LibroArchivo.norm(fila.get(k)).startsWith("sprint/ciclo") && k < filas.get(i + 1).size())
                    return filas.get(i + 1).get(k).strip();
            }
        }
        return "";
    }

    /** "" = sin estatus (cuenta como pendiente); null = no válido. */
    static String estatusSgmp(String v) {
        String t = quitarOrillas(LibroArchivo.norm(v), " .;,");
        if (t.isEmpty() || t.equals("[selecciona]") || t.equals("selecciona") || t.equals("-")) return "";
        String r = SINONIMOS.get(t);
        return r != null ? r : SINONIMOS.get(t.replace(".", ""));
    }

    // ---------------------------------------------------------------- hoja «Casos de prueba»

    /** null si no está la hoja o no tiene casos (entonces se lee el resumen). */
    static Carga leerDetalle(Map<String, List<List<String>>> hojas) {
        List<List<String>> detalle = buscarHoja(hojas, HOJA_DETALLE, ENC_ID);
        if (detalle == null) return null;
        int ini = inicio(detalle, ENC_ID);
        List<String> errores = new ArrayList<>();
        record CasoDetalle(String id, String hu, String resultado) {
        }
        List<CasoDetalle> casos = new ArrayList<>();
        Map<String, Integer> ids = new HashMap<>();
        for (int idx = ini; idx < detalle.size(); idx++) {
            int i = idx + 1;
            List<String> f = rellenar(detalle.get(idx), 6);
            if (f.subList(0, 6).stream().allMatch(String::isEmpty)) continue;
            String cid = f.get(0), hu = f.get(1), nombre = f.get(2), criterio = f.get(3), res = f.get(4), obs = f.get(5);
            String pre = "«" + HOJA_DETALLE + "» fila " + i + ", ";
            String clave = cid.toLowerCase(java.util.Locale.ROOT);
            if (cid.isEmpty()) errores.add(pre + "ID del caso: es obligatorio.");
            else if (ids.containsKey(clave)) errores.add(pre + "ID del caso: «" + cid + "» está repetido (también en la fila " + ids.get(clave) + ").");
            else ids.put(clave, i);
            if (hu.isEmpty()) errores.add(pre + "HU / CU / Módulo: es obligatorio.");
            else if (hu.length() > MAX_NOMBRE) errores.add(pre + "HU / CU / Módulo: tiene más de " + MAX_NOMBRE + " caracteres.");
            if (nombre.isEmpty()) errores.add(pre + "Nombre del caso: es obligatorio.");
            else if (nombre.length() > 200) errores.add(pre + "Nombre del caso: tiene más de 200 caracteres.");
            if (criterio.isEmpty()) errores.add(pre + "Criterio de aceptación: es obligatorio.");
            String r = SINONIMOS.get(LibroArchivo.norm(res));
            if (r == null) errores.add(pre + "Resultado: «" + (res.isEmpty() ? "vacío" : res) + "» no es válido; usa " + String.join(", ", RESULTADOS) + ".");
            if (obs.length() > MAX_TEXTO) errores.add(pre + "Observaciones: tiene más de " + MAX_TEXTO + " caracteres.");
            casos.add(new CasoDetalle(cid, hu, r));
        }
        if (!errores.isEmpty()) throw new ErrorFormato(errores);
        if (casos.isEmpty()) return null;
        Map<String, Grupo> grupos = new LinkedHashMap<>();
        for (CasoDetalle c : casos) {
            Grupo g = grupos.computeIfAbsent(c.hu(), k -> new Grupo());
            if (c.resultado().equals("No aplica")) continue;
            g.total++;
            switch (c.resultado()) {
                case "Exitoso" -> g.exitosos++;
                case "Fallido" -> {
                    g.fallidos++;
                    g.fallidosIds.add(c.id());
                }
                default -> g.pendientes++;
            }
        }
        List<Avance.Fila> filas = new ArrayList<>();
        grupos.forEach((hu, g) -> {
            if (g.total == 0) return;
            String obs = g.fallidosIds.isEmpty() ? "" : corta("Fallidos: " + String.join(", ", g.fallidosIds), MAX_OBS);
            filas.add(new Avance.Fila(hu, g.total, g.exitosos, g.fallidos, g.pendientes, obs));
        });
        if (filas.isEmpty()) throw new ErrorFormato("Todos los casos están como «No aplica»; no hay nada que cargar.");
        return new Carga(filas, null, casos.size() + " casos de prueba de la hoja «" + HOJA_DETALLE + "»");
    }

    // ---------------------------------------------------------------- hoja «Resumen por HU»

    static Carga leerResumen(Map<String, List<List<String>>> hojas) {
        List<List<String>> resumen = buscarHoja(hojas, HOJA_RESUMEN, ENC_HU);
        if (resumen == null) {
            if (hojas.size() == 1) resumen = hojas.values().iterator().next();
            else throw new ErrorFormato("No encontré la hoja «" + HOJA_RESUMEN + "». Descarga el formato del sistema y "
                    + "captura ahí la información.");
        }
        int ini = inicio(resumen, ENC_HU);
        List<String> errores = new ArrayList<>();
        List<Avance.Fila> filas = new ArrayList<>();
        Map<String, Integer> vistos = new HashMap<>();
        for (int idx = ini; idx < resumen.size(); idx++) {
            int i = idx + 1;
            List<String> f = rellenar(resumen.get(idx), 7);
            String nombre = f.get(0), tot = f.get(1), exi = f.get(2), fal = f.get(3), pen = f.get(4), obs = f.get(6);
            if (List.of(nombre, tot, exi, fal, pen, obs).stream().allMatch(String::isEmpty)) continue;
            if (LibroArchivo.norm(nombre).equals("total")) continue;
            String pre = "«" + HOJA_RESUMEN + "» fila " + i + ", ";
            Integer t = entero(tot), e = entero(exi), fa = entero(fal), p = entero(pen);
            boolean et = esError(tot, t), ee = esError(exi, e), ef = esError(fal, fa), ep = esError(pen, p);
            String clave = LibroArchivo.norm(nombre);
            if (nombre.isEmpty()) errores.add(pre + "HU / CU / Módulo: es obligatorio.");
            else if (nombre.length() > 150) errores.add(pre + "HU / CU / Módulo: tiene más de 150 caracteres.");
            else if (vistos.containsKey(clave)) errores.add(pre + "HU / CU / Módulo: «" + nombre + "» está repetido (también en la fila " + vistos.get(clave) + ").");
            else vistos.put(clave, i);
            verificar(errores, pre, "Total CP", tot, t, et, 1);
            verificar(errores, pre, "Exitosos", exi, e, ee, 0);
            verificar(errores, pre, "Fallidos", fal, fa, ef, 0);
            if (ep || (p != null && p < 0)) errores.add(pre + "Pendientes: «" + pen + "» debe ser un número entero de 0 o más (o déjalo vacío).");
            else if (p != null && p > MAX_CP) errores.add(pre + "Pendientes: «" + pen + "» no puede ser mayor que " + MAX_CP + ".");
            boolean enteros = t != null && e != null && fa != null && !et && !ee && !ef;
            if (enteros) {
                if (e + fa > t) errores.add(pre + "Exitosos + Fallidos: suman " + (e + fa) + " y no pueden ser más que Total CP (" + t + ").");
                else if (p != null && !ep && e + fa + p != t)
                    errores.add(pre + "Pendientes: Exitosos + Fallidos + Pendientes = " + (e + fa + p) + ", debe ser igual a Total CP (" + t + ").");
            }
            if (obs.length() > MAX_TEXTO) errores.add(pre + "Observaciones: tiene más de " + MAX_TEXTO + " caracteres.");
            if (enteros) filas.add(new Avance.Fila(nombre, t, e, fa, ep ? null : p, obs));
        }
        if (!errores.isEmpty()) throw new ErrorFormato(errores);
        if (filas.isEmpty())
            throw new ErrorFormato("El archivo no tiene filas capturadas en «" + HOJA_RESUMEN + "» ni en «" + HOJA_DETALLE + "».");
        return new Carga(filas, null, filas.size() + " fila(s) de la hoja «" + HOJA_RESUMEN + "»");
    }

    private static void verificar(List<String> errores, String pre, String col, String texto, Integer v, boolean error, int minimo) {
        if (!error && v == null) errores.add(pre + col + ": es obligatorio.");
        else if (error || v < minimo)
            errores.add(pre + col + ": «" + texto + "» debe ser un número entero" + (minimo > 0 ? " mayor que 0" : " de 0 o más") + ".");
        else if (v > MAX_CP) errores.add(pre + col + ": «" + texto + "» no puede ser mayor que " + MAX_CP + ".");
    }

    // ---------------------------------------------------------------- utilidades

    private static final Integer NO_ENTERO = Integer.MIN_VALUE;

    /** _entero de la 4.13: vacío = null; «1,200» = 1200; «40.0» = 40; «2.5» o «abc» = error (NO_ENTERO). */
    static Integer entero(String v) {
        String t = v == null ? "" : v.strip().replace(",", "");
        if (t.isEmpty()) return null;
        BigDecimal d;
        try {
            d = new BigDecimal(t);
        } catch (NumberFormatException e) {
            return NO_ENTERO;
        }
        if (d.signum() != 0 && d.stripTrailingZeros().scale() > 0) return NO_ENTERO;
        try {
            return d.intValueExact();
        } catch (ArithmeticException e) {
            return NO_ENTERO; // fuera del rango de int: ningún conteo de CP llega ahí
        }
    }

    private static boolean esError(String texto, Integer v) {
        return v != null && v.equals(NO_ENTERO);
    }

    private static List<List<String>> buscarHoja(Map<String, List<List<String>>> hojas, String nombre, String encabezado) {
        for (Map.Entry<String, List<List<String>>> en : hojas.entrySet())
            if (LibroArchivo.norm(en.getKey()).equals(LibroArchivo.norm(nombre))) return en.getValue();
        for (List<List<String>> filas : hojas.values()) { // por si cambiaron el nombre de la hoja: buscar por encabezados
            for (List<String> fila : filas.subList(0, Math.min(6, filas.size())))
                if (!fila.isEmpty() && LibroArchivo.norm(fila.get(0)).equals(LibroArchivo.norm(encabezado))) return filas;
        }
        return null;
    }

    /** Índice (base cero) de la primera fila de datos: la que sigue a los encabezados, o la 4 si no se encuentran. */
    private static int inicio(List<List<String>> filas, String primerEncabezado) {
        for (int i = 0; i < Math.min(10, filas.size()); i++)
            if (!filas.get(i).isEmpty() && LibroArchivo.norm(filas.get(i).get(0)).equals(LibroArchivo.norm(primerEncabezado))) return i + 1;
        return FILA_INICIO - 1;
    }

    private static List<String> rellenar(List<String> fila, int n) {
        List<String> r = new ArrayList<>(fila.stream().map(x -> x == null ? "" : x.strip()).toList());
        while (r.size() < n) r.add("");
        return r;
    }

    private static String celda(List<String> fila, Integer col) {
        return col != null && col < fila.size() && fila.get(col) != null ? fila.get(col).strip() : "";
    }

    private static String corta(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private static String quitarOrillas(String s, String chars) {
        int a = 0, b = s.length();
        while (a < b && chars.indexOf(s.charAt(a)) >= 0) a++;
        while (b > a && chars.indexOf(s.charAt(b - 1)) >= 0) b--;
        return s.substring(a, b);
    }
}
