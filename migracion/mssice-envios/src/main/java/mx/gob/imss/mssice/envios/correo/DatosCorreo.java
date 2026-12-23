package mx.gob.imss.mssice.envios.correo;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/** Todo lo que el correo necesita, ya leído de la base. Sin acceso a datos: el armado es puro y se prueba sin BD. */
public record DatosCorreo(
        String nombreProyecto,
        String nombreDestinatario,
        String asunto,
        String cveSaludo,
        String intro,
        String horario,
        String tituloCp,
        String nota,
        String cierre,
        boolean incluirHallazgos,
        String nombreRemitente,
        String firma,
        List<Tarea> tareas,
        List<Caso> casos,
        List<Hallazgo> hallazgos,
        /** Estados de TFS que cuentan como cerrados, en minúsculas. */
        Set<String> estadosCerrados,
        List<Integer> diasDaily,
        /** Hora local del envío (zona de app.zona-horaria). */
        LocalDateTime momento,
        /** Tablas de ejecución, resumen y enlaces (ref_avance). */
        Avance avance,
        /** Imagen de la consulta de TFS y dashboards (del NFS), en el orden en que van en el anexo. */
        List<Captura> capturas) {

    public DatosCorreo {
        capturas = capturas == null ? List.of() : List.copyOf(capturas);
    }

    /** Sin capturas de TFS. */
    public DatosCorreo(String nombreProyecto, String nombreDestinatario, String asunto, String cveSaludo, String intro, String horario,
                       String tituloCp, String nota, String cierre, boolean incluirHallazgos, String nombreRemitente, String firma,
                       List<Tarea> tareas, List<Caso> casos, List<Hallazgo> hallazgos, Set<String> estadosCerrados,
                       List<Integer> diasDaily, LocalDateTime momento, Avance avance) {
        this(nombreProyecto, nombreDestinatario, asunto, cveSaludo, intro, horario, tituloCp, nota, cierre, incluirHallazgos,
                nombreRemitente, firma, tareas, casos, hallazgos, estadosCerrados, diasDaily, momento, avance, List.of());
    }

    /** Sin avance capturado. */
    public DatosCorreo(String nombreProyecto, String nombreDestinatario, String asunto, String cveSaludo, String intro, String horario,
                       String tituloCp, String nota, String cierre, boolean incluirHallazgos, String nombreRemitente, String firma,
                       List<Tarea> tareas, List<Caso> casos, List<Hallazgo> hallazgos, Set<String> estadosCerrados,
                       List<Integer> diasDaily, LocalDateTime momento) {
        this(nombreProyecto, nombreDestinatario, asunto, cveSaludo, intro, horario, tituloCp, nota, cierre, incluirHallazgos,
                nombreRemitente, firma, tareas, casos, hallazgos, estadosCerrados, diasDaily, momento, Avance.leer(null), List.of());
    }

    /**
     * Una captura del anexo: {@code imagen_tfs} (la consulta de TFS, una por proyecto) o {@code dashboard} (con título y liga).
     * {@code ancho} es el de la imagen en píxeles, hasta 640; {@code fecha} «dd/MM/yyyy» o null.
     */
    public record Captura(String tipo, String titulo, String url, String fecha, String mime, byte[] contenido, int ancho) {
        public static final String IMAGEN_TFS = "imagen_tfs";
        public static final String DASHBOARD = "dashboard";
    }

    public record Tarea(String descripcion, String estado, String observaciones) {
    }

    public record Caso(String nombre, int identificados, int disenados) {
    }

    public record Hallazgo(Integer id, String titulo, String estado, String asignado, String severidad, String url) {
    }
}
