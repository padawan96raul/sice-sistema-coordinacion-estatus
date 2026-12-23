package mx.gob.imss.mssice.envios.service.implement;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import mx.gob.imss.mssice.envios.dto.AvanceDto;
import mx.gob.imss.mssice.envios.exception.IntentionalException;
import org.springframework.http.HttpStatus;

/**
 * Actividades de la semana y casos que captura el operativo, con las reglas de guardar_tareas_casos de la 4.13: una actividad sin
 * descripción ni observaciones no se guarda, y un caso sin nombre tampoco. Los renglones marcados como {@code tfs} se ignoran.
 * Lo demás que no cumpla responde 400 AVANCE_INVALIDO con el renglón que falla, igual que el resto del avance.
 */
final class ValidadorActividades {

    static final int MAX_TAREAS = 100;
    static final int MAX_CASOS = 300;
    static final int MAX_CONTEO = 100_000;

    private ValidadorActividades() {
    }

    record Tarea(String descripcion, String cveEstado, String observacion, boolean recurrente) {
    }

    record Caso(String area, int identificados, int disenados) {
    }

    /** @param estados claves vigentes de sicec_estado_tarea */
    static List<Tarea> tareas(List<AvanceDto.Tarea> dto, Set<String> estados) throws IntentionalException {
        if (dto == null) return null;
        if (dto.size() > MAX_TAREAS) throw invalido("Las actividades de la semana admiten hasta " + MAX_TAREAS + " renglones.");
        List<Tarea> salida = new ArrayList<>();
        int n = 0;
        for (AvanceDto.Tarea t : dto) {
            n++;
            if (t == null || esTfs(t.cveOrigen())) continue;
            String r = "Actividad de la semana " + n + ": ";
            String desc = texto(t.desTarea(), 1000, r + "la descripción").strip();
            String obs = texto(t.desObservacion(), 2000, r + "las observaciones").strip();
            if (desc.isEmpty() && obs.isEmpty()) continue; // como la 4.13: el renglón vacío no se guarda
            String estado = t.cveEstadoTarea() == null ? "" : t.cveEstadoTarea().strip().toLowerCase(Locale.ROOT);
            if (estado.isEmpty()) throw invalido(r + "elige el estado.");
            if (!estados.contains(estado)) throw invalido(r + "el estado «" + recortar(t.cveEstadoTarea()) + "» no existe.");
            salida.add(new Tarea(desc, estado, obs, Boolean.TRUE.equals(t.indRecurrente())));
        }
        return List.copyOf(salida);
    }

    static List<Caso> casos(List<AvanceDto.Caso> dto) throws IntentionalException {
        if (dto == null) return null;
        if (dto.size() > MAX_CASOS) throw invalido("Los casos de prueba admiten hasta " + MAX_CASOS + " renglones.");
        List<Caso> salida = new ArrayList<>();
        int n = 0;
        for (AvanceDto.Caso c : dto) {
            n++;
            if (c == null || esTfs(c.cveOrigen())) continue;
            String r = "Caso de prueba " + n + ": ";
            String area = texto(c.nomArea(), 300, r + "el módulo o funcionalidad").strip();
            int ident = c.numIdentificados() == null ? 0 : conteo(c.numIdentificados(), r + "los CP identificados");
            int dis = c.numDisenados() == null ? 0 : conteo(c.numDisenados(), r + "los CP diseñados");
            if (area.isEmpty()) {
                if (ident == 0 && dis == 0) continue; // vacío: no se guarda
                throw invalido(r + "escribe el módulo o funcionalidad.");
            }
            salida.add(new Caso(area, ident, dis));
        }
        return List.copyOf(salida);
    }

    private static boolean esTfs(String origen) {
        return origen != null && "tfs".equalsIgnoreCase(origen.strip());
    }

    private static String texto(String v, int max, String campo) throws IntentionalException {
        String s = v == null ? "" : v;
        if (s.length() > max) throw invalido(campo + " admite hasta " + max + " caracteres.");
        return s;
    }

    private static int conteo(BigDecimal v, String campo) throws IntentionalException {
        if (v.signum() < 0 || v.stripTrailingZeros().scale() > 0 || v.compareTo(BigDecimal.valueOf(MAX_CONTEO)) > 0)
            throw invalido(campo + " es un número entero de 0 a " + MAX_CONTEO + ".");
        return v.intValueExact();
    }

    /** El valor rechazado se repite corto: el mensaje es para la persona, no un eco del cuerpo. */
    private static String recortar(String s) {
        String v = s.strip();
        return v.length() > 30 ? v.substring(0, 30) + "…" : v;
    }

    private static IntentionalException invalido(String mensaje) {
        return new IntentionalException(mensaje, HttpStatus.BAD_REQUEST, ValidadorAvance.CODIGO);
    }
}
