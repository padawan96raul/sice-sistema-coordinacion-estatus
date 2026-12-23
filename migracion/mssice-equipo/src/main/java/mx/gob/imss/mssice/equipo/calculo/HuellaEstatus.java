package mx.gob.imss.mssice.equipo.calculo;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * Huella de lo que captura el operativo: avance, nota y tareas manuales (huella_estatus de la 4.13) y casos manuales. Los casos
 * van al final y solo si hay: un proyecto sin casos manuales conserva la huella que ya tenía guardada.
 *
 * OJO: es copia exacta de PreparadorCorreo.huella de mssice-envios, que guarda la huella al enviar; aquí se compara con
 * la actual. No se puede calcular en SQL: separa los campos con NUL, que un texto de PostgreSQL no admite. Las dos copias
 * se prueban con el mismo vector (HuellaEstatusTest y PreparadorCorreoTest); si cambia una, cambia la otra en el mismo commit.
 */
public final class HuellaEstatus {

    /** Una tarea manual, en el orden de num_orden e id_tarea. */
    public record Tarea(String descripcion, String estado, String observacion) {
    }

    /** Un caso de prueba manual, en el orden de num_orden e id_avance_caso_area. */
    public record Caso(String area, Integer identificados, Integer disenados) {
    }

    private HuellaEstatus() {
    }

    public static String calcular(String refAvance, String nota, List<Tarea> tareasManuales) {
        return calcular(refAvance, nota, tareasManuales, List.of());
    }

    public static String calcular(String refAvance, String nota, List<Tarea> tareasManuales, List<Caso> casosManuales) {
        StringBuilder base = new StringBuilder();
        base.append(refAvance == null ? "" : refAvance).append('\u0000')
                .append(nota == null ? "" : nota.strip()).append('\u0000');
        tareasManuales.forEach(t -> base
                .append(nz(t.descripcion())).append('\u0001').append(nz(t.estado())).append('\u0001')
                .append(nz(t.observacion())).append('\u0002'));
        if (!casosManuales.isEmpty()) {
            base.append('\u0003');
            casosManuales.forEach(c -> base.append(nz(c.area())).append('\u0001').append(n(c.identificados())).append('\u0001')
                    .append(n(c.disenados())).append('\u0002'));
        }
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(base.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h).substring(0, 20);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int n(Integer v) {
        return v == null ? 0 : v;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
