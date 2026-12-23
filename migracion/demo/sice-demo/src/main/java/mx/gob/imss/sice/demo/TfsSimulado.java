package mx.gob.imss.sice.demo;

import com.sun.net.httpserver.BasicAuthenticator;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiPredicate;

/**
 * TFS simulado para la demostración: responde la consulta guardada de hallazgos (API REST de work items: {@code _apis/wit/wiql} y
 * {@code _apis/wit/workitems}) y pide usuario y contraseña con Basic, como el TFS del Instituto pide la cuenta de cada persona. Acepta
 * a las personas «(demo)» con la clave de la sesión, así que una contraseña capturada en otra sesión ya no sirve: es lo que pasa cada
 * mes en el Instituto, y SICE la vuelve a pedir. Solo escucha en 127.0.0.1 y SICE solo tiene permitido ese host: la demo nunca
 * consulta un TFS real (RN-22).
 */
final class TfsSimulado implements AutoCloseable {

    static final String COLECCION = "/tfs/IMSS";
    /** Una consulta por proyecto: el GUID es fijo para que la URL sembrada sirva en cada arranque. */
    static final String GUID_HALLAZGOS = "5a1c0e00-0000-4000-8000-00000000d3e0";

    private final HttpServer servidor;

    private TfsSimulado(HttpServer servidor) {
        this.servidor = servidor;
    }

    /** URL de la consulta de hallazgos del proyecto de TFS {@code proyecto}, la que se pega en Datos de TFS. */
    static String urlConsulta(int puerto, String proyecto) {
        return "http://127.0.0.1:" + puerto + COLECCION + "/" + proyecto + "/_queries/query/" + GUID_HALLAZGOS + "/";
    }

    /** @param acepta usuario (tal como lo escribió la persona) y contraseña. */
    static TfsSimulado arrancar(InetAddress direccion, int puerto, BiPredicate<String, String> acepta) throws IOException {
        HttpServer s = HttpServer.create(new InetSocketAddress(direccion, puerto), 0);
        HttpContext ctx = s.createContext(COLECCION, TfsSimulado::atender);
        ctx.setAuthenticator(new BasicAuthenticator("TFS (demo)") {
            @Override
            public boolean checkCredentials(String usuario, String password) {
                boolean ok = acepta.test(usuario, password);
                if (!ok) Consola.paso("TFS simulado: rechazó la contraseña de «" + usuario + "» (como TFS cuando cambia la del mes).");
                return ok;
            }
        });
        s.start();
        return new TfsSimulado(s);
    }

    private static void atender(HttpExchange ex) throws IOException {
        try (ex) {
            String ruta = URLDecoder.decode(ex.getRequestURI().getRawPath(), StandardCharsets.UTF_8);
            String resto = ruta.substring(COLECCION.length());
            if (!ex.getRequestMethod().equals("GET")) {
                responder(ex, 405, "{\"message\":\"Solo lectura\"}");
            } else if (resto.contains("/_apis/wit/wiql/" + GUID_HALLAZGOS)) {
                String proyecto = resto.substring(1, resto.indexOf('/', 1));
                List<String> ids = new ArrayList<>();
                for (Item i : items(proyecto)) ids.add("{\"id\":" + i.id + "}");
                Consola.paso("TFS simulado: consulta de hallazgos de «" + proyecto + "» (" + ids.size() + " elementos).");
                responder(ex, 200, "{\"queryType\":\"flat\",\"workItems\":[" + String.join(",", ids) + "]}");
            } else if (resto.equals("/_apis/wit/workitems")) {
                List<String> pedidos = List.of(parametro(ex.getRequestURI().getRawQuery(), "ids").split(","));
                List<String> salida = new ArrayList<>();
                for (List<Item> lista : DATOS.values())
                    for (Item i : lista) if (pedidos.contains(Integer.toString(i.id))) salida.add(i.json());
                responder(ex, 200, "{\"count\":" + salida.size() + ",\"value\":[" + String.join(",", salida) + "]}");
            } else {
                responder(ex, 404, "{\"message\":\"No existe en el TFS simulado\"}");
            }
        }
    }

    private static List<Item> items(String proyecto) {
        String clave = proyecto.toLowerCase(Locale.ROOT);
        for (var e : DATOS.entrySet()) if (clave.contains(e.getKey())) return e.getValue();
        return List.of();
    }

    private static String parametro(String query, String nombre) {
        if (query == null) return "";
        for (String par : query.split("&")) {
            int i = par.indexOf('=');
            if (i > 0 && par.substring(0, i).equals(nombre)) return URLDecoder.decode(par.substring(i + 1), StandardCharsets.UTF_8);
        }
        return "";
    }

    private static void responder(HttpExchange ex, int estado, String json) throws IOException {
        byte[] b = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(estado, b.length);
        ex.getResponseBody().write(b);
    }

    @Override
    public void close() {
        servidor.stop(0);
    }

    private record Item(int id, String titulo, String estado, String asignado, String severidad, String area, String creado) {
        String json() {
            return "{\"id\":" + id + ",\"fields\":{\"System.Id\":" + id + ",\"System.Title\":\"" + titulo + "\",\"System.State\":\"" + estado
                    + "\",\"System.WorkItemType\":\"Bug\",\"System.AssignedTo\":" + (asignado.isEmpty() ? "null" : "{\"displayName\":\"" + asignado + "\"}")
                    + ",\"System.AreaPath\":\"" + area + "\",\"Microsoft.VSTS.Common.Severity\":\"" + severidad + "\",\"System.CreatedDate\":\""
                    + creado + "T16:00:00Z\",\"System.ChangedDate\":\"2026-12-22T16:00:00Z\"}}";
        }
    }

    /** Los hallazgos «en TFS»: los mismos de la carga inicial más los que se registraron después, para que se note que vienen de TFS. */
    private static final Map<String, List<Item>> DATOS = new LinkedHashMap<>();

    static {
        DATOS.put("cartillas", List.of(
                new Item(5101, "No guarda la cartilla al cambiar de pestaña (demo)", "Active", "Carlos Méndez (demo)", "2 - High", "Cartillas\\\\Consulta", "2026-12-08"),
                new Item(5102, "El calendario de vacunas no respeta el huso horario (demo)", "Resolved", "Carlos Méndez (demo)", "3 - Medium", "Cartillas\\\\Vacunas", "2026-12-09"),
                new Item(5103, "Texto cortado en la ficha del derechohabiente (demo)", "Active", "Laura Gómez (demo)", "4 - Low", "Cartillas\\\\Consulta", "2026-12-10"),
                new Item(5104, "Botón Descargar sin etiqueta para lector de pantalla (demo)", "Closed", "Laura Gómez (demo)", "3 - Medium", "Cartillas\\\\PDF", "2026-12-10"),
                new Item(5105, "Paginador de citas no avanza (demo)", "Closed", "Laura Gómez (demo)", "3 - Medium", "Cartillas\\\\Consulta", "2026-12-11"),
                new Item(5106, "Mensaje de error en inglés al vencer la sesión (demo)", "Closed", "Carlos Méndez (demo)", "4 - Low", "Cartillas\\\\Sesión", "2026-12-11"),
                new Item(5107, "La CURP acepta minúsculas (demo)", "Active", "Laura Gómez (demo)", "2 - High", "Cartillas\\\\Consulta", "2026-12-14"),
                new Item(5108, "Reporte PDF sin logotipo (demo)", "Closed", "Carlos Méndez (demo)", "4 - Low", "Cartillas\\\\PDF", "2026-12-15"),
                new Item(5109, "La agenda permite dos vacunas el mismo día (demo, registrado en TFS)", "New", "", "2 - High", "Cartillas\\\\Vacunas", "2026-12-21"),
                new Item(5110, "El contraste del botón Agendar no cumple 4.5:1 (demo, registrado en TFS)", "Active", "Laura Gómez (demo)", "3 - Medium", "Cartillas\\\\Vacunas", "2026-12-22")));
        DATOS.put("incapacidades", List.of(
                new Item(5301, "No calcula los días de incapacidad en año bisiesto (demo)", "Active", "Marta Silva (demo)", "1 - Critical", "Incapacidades\\\\Dictamen", "2026-12-07"),
                new Item(5302, "El folio se repite al dictaminar dos veces (demo)", "Resolved", "Jorge Díaz (demo)", "2 - High", "Incapacidades\\\\Folios", "2026-12-08"),
                new Item(5303, "Filtro por unidad médica vacío (demo)", "Closed", "Marta Silva (demo)", "3 - Medium", "Incapacidades\\\\Consulta", "2026-12-09"),
                new Item(5304, "Exportar a Excel sin encabezados (demo)", "Closed", "Jorge Díaz (demo)", "4 - Low", "Incapacidades\\\\Consulta", "2026-12-10"),
                new Item(5305, "Leyenda legal desactualizada (demo)", "Active", "Jorge Díaz (demo)", "4 - Low", "Incapacidades\\\\Dictamen", "2026-12-11"),
                new Item(5306, "El dictamen no muestra el médico que firmó (demo, registrado en TFS)", "New", "", "3 - Medium", "Incapacidades\\\\Dictamen", "2026-12-21")));
        DATOS.put("afiliacion", List.of(
                new Item(5201, "El NSS no valida el dígito verificador (demo)", "Active", "Pedro Ruiz (demo)", "2 - High", "Afiliación\\\\Alta", "2026-12-09"),
                new Item(5202, "Correo de confirmación sin acentos (demo)", "Closed", "Pedro Ruiz (demo)", "4 - Low", "Afiliación\\\\Alta", "2026-12-10"),
                new Item(5203, "Tiempo de respuesta mayor a 5 s en el alta (demo)", "Active", "Pedro Ruiz (demo)", "3 - Medium", "Afiliación\\\\Alta", "2026-12-15")));
        DATOS.put("citas", List.of(
                new Item(5401, "La cita se agenda en domingo (demo, registrado en TFS)", "New", "", "2 - High", "Citas\\\\Agenda", "2026-12-20"),
                new Item(5402, "El recordatorio llega con la hora en UTC (demo, registrado en TFS)", "Active", "Rosa Vega (demo)", "3 - Medium", "Citas\\\\Avisos", "2026-12-21")));
    }
}
