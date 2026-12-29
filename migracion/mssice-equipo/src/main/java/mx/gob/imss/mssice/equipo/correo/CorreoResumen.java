package mx.gob.imss.mssice.equipo.correo;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.AlertaDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.KpiEquipoDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.ProyectoEquipoDto;
import mx.gob.imss.mssice.equipo.dto.EquipoDtos.ResumenEquipoDto;

/**
 * Correo del resumen del equipo al jefe. Port de templates/correo_equipo.html de la 4.13, con estilos en línea (RN-23) y el
 * HTML en ASCII con entidades, como el correo de estatus de mssice-envios.
 *
 * <p>Diferencia con la 4.13: allá cada proyecto traía análisis, diseño y ejecución desde la carpeta compartida
 * (estado.json); aquí el avance es el mismo del tablero de Equipo (HU cerradas, casos diseñados o tareas concluidas,
 * con su fuente), más el próximo envío. La línea «sin publicar su estatus en más de un día» no aplica: con una base
 * central no hay publicación.
 */
public final class CorreoResumen {

    public static final String NOMBRE_HISTORIAL = "Resumen del equipo";

    static final String[] MESES = {"enero", "febrero", "marzo", "abril", "mayo", "junio", "julio",
            "agosto", "septiembre", "octubre", "noviembre", "diciembre"};
    static final String[] DIAS = {"Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"};
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private static final String VERDE = "#006657";
    private static final String GRIS = "#5f6866";
    private static final String BORDE = "#e3e7e6";
    private static final String ROJO = "#b3261e";
    private static final String CELDA = "padding:6px 8px;border:1px solid " + BORDE;

    public record Armado(String asunto, String html, String texto) {
    }

    private CorreoResumen() {
    }

    public static Armado armar(ResumenEquipoDto r, LocalDateTime momento, ZoneId zona) {
        LocalDate hoy = momento.toLocalDate();
        String asunto = "Resumen de avance del equipo - Semana " + textoSemana(hoy);
        String fecha = fechaLarga(hoy) + ", " + momento.format(DateTimeFormatter.ofPattern("HH:mm"));
        List<ProyectoEquipoDto> activos = r.proyectos().stream().filter(ProyectoEquipoDto::indActivo).toList();
        return new Armado(asunto, htmlAscii(html(r, activos, asunto, fecha, zona)), texto(r, activos, fecha, zona));
    }

    // ------------------------------------------------------------------ HTML

    private static String html(ResumenEquipoDto r, List<ProyectoEquipoDto> activos, String asunto, String fecha, ZoneId zona) {
        KpiEquipoDto k = r.kpi();
        StringBuilder h = new StringBuilder();
        h.append("<!DOCTYPE html>\n<html lang=\"es\"><head><meta charset=\"utf-8\"><title>").append(escapar(asunto))
                .append("</title></head>\n<body style=\"margin:0;padding:0;background:#ffffff\">\n")
                .append("<div style=\"font-family:Calibri,Arial,sans-serif;font-size:14px;color:#1b1b1b;max-width:900px\">\n")
                .append("  <p style=\"margin:0 0 4px;font-size:18px;font-weight:bold;color:").append(VERDE).append("\">Resumen de avance del equipo</p>\n")
                .append("  <p style=\"margin:0 0 14px;color:").append(GRIS).append("\">").append(escapar(fecha)).append("</p>\n")
                .append("  <table cellpadding=\"0\" cellspacing=\"0\" style=\"border-collapse:collapse;margin-bottom:16px\">\n    <tr>\n");
        kpi(h, "OPERATIVOS", String.valueOf(k.numOperativos()), null);
        kpi(h, "PROYECTOS ACTIVOS", String.valueOf(k.numProyectosActivos()), null);
        kpi(h, "AVANCE DEL EQUIPO", k.porAvance() + "%", null);
        kpi(h, "HALLAZGOS ABIERTOS", String.valueOf(k.numHallazgosAbiertos()), k.numHallazgosAbiertos() > 0 ? ROJO : null);
        kpi(h, "CORREOS ESTA SEMANA", String.valueOf(k.numEnviosSemana()), null);
        h.append("    </tr>\n  </table>\n")
                .append("  <table cellpadding=\"0\" cellspacing=\"0\" style=\"border-collapse:collapse;width:100%;font-size:13px\">\n")
                .append("    <tr style=\"background:").append(VERDE).append(";color:#ffffff\">\n");
        for (String t : new String[]{"Operativo", "Proyecto", "Sprint / ciclo", "Avance", "Hallazgos abiertos", "Último estatus", "Próximo envío"}) {
            boolean izquierda = t.equals("Operativo") || t.equals("Proyecto") || t.equals("Sprint / ciclo");
            h.append("      <th style=\"padding:6px 8px;border:1px solid ").append(VERDE).append(izquierda ? ";text-align:left" : "")
                    .append("\">").append(escapar(t)).append("</th>\n");
        }
        h.append("    </tr>\n");
        int i = 0;
        for (ProyectoEquipoDto p : activos) {
            i++;
            h.append("    <tr style=\"background:").append(i % 2 == 0 ? "#f3f5f4" : "#ffffff").append("\">\n");
            celda(h, escapar(p.nomCuenta()), "");
            celda(h, "<b>" + escapar(p.nomProyecto()) + "</b>", "");
            celda(h, escapar(p.nomSprint()), "");
            celda(h, "<b>" + p.porAvance() + "%</b><br><span style=\"font-size:11px;color:" + GRIS + "\">"
                    + escapar(fuente(p)) + "</span>", ";text-align:center");
            celda(h, String.valueOf(p.numHallazgosAbiertos()), ";text-align:center" + (p.numHallazgosAbiertos() > 0 ? ";color:" + ROJO + ";font-weight:bold" : ""));
            celda(h, p.stpUltimoEnvio() == null ? "Sin enviar" : escapar(fechaHora(p.stpUltimoEnvio(), zona)), "");
            celda(h, escapar(proximo(p.stpProximoEnvio(), zona)), "");
            h.append("    </tr>\n");
        }
        if (activos.isEmpty())
            h.append("    <tr><td colspan=\"7\" style=\"").append(CELDA).append(";color:").append(GRIS).append("\">Sin proyectos activos.</td></tr>\n");
        h.append("  </table>\n");

        List<AlertaDto> enviados = r.alertas().sinCambios();
        List<AlertaDto> porEnviar = r.alertas().porEnviar();
        if (!enviados.isEmpty())
            h.append("  <p style=\"margin:14px 0 0;color:#a4262c\"><b>Correos enviados sin actualizar el avance:</b> ")
                    .append(enviados.stream().map(a -> escapar(a.nomProyecto() + " (" + a.nomCuenta() + ", " + fechaHora(a.stpEnvio(), zona) + ")"))
                            .collect(Collectors.joining("; "))).append(".</p>\n");
        if (!porEnviar.isEmpty())
            h.append("  <p style=\"margin:6px 0 0;color:#8a5a00\"><b>Se enviarán sin cambios si no se actualizan:</b> ")
                    .append(porEnviar.stream().map(a -> escapar(a.nomProyecto() + " (" + a.nomCuenta() + ", " + proximo(a.stpProximoEnvio(), zona) + ")"))
                            .collect(Collectors.joining("; "))).append(".</p>\n");
        if (!r.alertas().conexion().isEmpty())
            h.append("  <p style=\"margin:6px 0 0;color:#a4262c\"><b>Sin contraseña del Instituto vigente (su TFS y su envío automático no salen):</b> ")
                    .append(escapar(conexiones(r))).append(".</p>\n");
        if (!r.alertas().noSalieron().isEmpty())
            h.append("  <p style=\"margin:6px 0 0;color:#a4262c\"><b>Estatus que no salieron (revisar y enviar a mano):</b> ")
                    .append(escapar(noSalieron(r, zona))).append(".</p>\n");
        h.append("  <p style=\"margin:16px 0 0;color:").append(GRIS)
                .append(";font-size:12px\">Generado automáticamente por el Sistema de Coordinación de Estatus (SICE).</p>\n")
                .append("</div>\n</body></html>\n");
        return h.toString();
    }

    private static void kpi(StringBuilder h, String etiqueta, String valor, String color) {
        h.append("      <td style=\"padding:8px 16px;border:1px solid ").append(BORDE).append("\"><div style=\"font-size:11px;color:").append(GRIS)
                .append("\">").append(etiqueta).append("</div><div style=\"font-size:22px;font-weight:bold")
                .append(color == null ? "" : ";color:" + color).append("\">").append(escapar(valor)).append("</div></td>\n");
    }

    private static void celda(StringBuilder h, String contenido, String estilo) {
        h.append("      <td style=\"").append(CELDA).append(estilo).append("\">").append(contenido).append("</td>\n");
    }

    // ------------------------------------------------------------------ texto plano

    private static String texto(ResumenEquipoDto r, List<ProyectoEquipoDto> activos, String fecha, ZoneId zona) {
        KpiEquipoDto k = r.kpi();
        StringBuilder t = new StringBuilder("Resumen de avance del equipo\n").append(fecha).append("\n\n")
                .append("Operativos: ").append(k.numOperativos()).append(" | Proyectos activos: ").append(k.numProyectosActivos())
                .append(" | Avance del equipo: ").append(k.porAvance()).append("% | Hallazgos abiertos: ").append(k.numHallazgosAbiertos())
                .append(" | Correos esta semana: ").append(k.numEnviosSemana()).append("\n\n");
        for (ProyectoEquipoDto p : activos)
            t.append("- ").append(p.nomCuenta()).append(" · ").append(p.nomProyecto()).append(" (").append(p.nomSprint()).append("): ")
                    .append(p.porAvance()).append("% (").append(fuente(p)).append("), ").append(p.numHallazgosAbiertos())
                    .append(" hallazgos abiertos; último estatus: ")
                    .append(p.stpUltimoEnvio() == null ? "sin enviar" : fechaHora(p.stpUltimoEnvio(), zona))
                    .append("; próximo envío: ").append(proximo(p.stpProximoEnvio(), zona)).append("\n");
        if (activos.isEmpty()) t.append("Sin proyectos activos.\n");
        if (!r.alertas().sinCambios().isEmpty())
            t.append("\nCorreos enviados sin actualizar el avance: ").append(r.alertas().sinCambios().stream()
                    .map(a -> a.nomProyecto() + " (" + a.nomCuenta() + ", " + fechaHora(a.stpEnvio(), zona) + ")").collect(Collectors.joining("; "))).append(".\n");
        if (!r.alertas().porEnviar().isEmpty())
            t.append("\nSe enviarán sin cambios si no se actualizan: ").append(r.alertas().porEnviar().stream()
                    .map(a -> a.nomProyecto() + " (" + a.nomCuenta() + ", " + proximo(a.stpProximoEnvio(), zona) + ")").collect(Collectors.joining("; "))).append(".\n");
        if (!r.alertas().conexion().isEmpty())
            t.append("\nSin contraseña del Instituto vigente (su TFS y su envío automático no salen): ").append(conexiones(r)).append(".\n");
        if (!r.alertas().noSalieron().isEmpty())
            t.append("\nEstatus que no salieron (revisar y enviar a mano): ").append(noSalieron(r, zona)).append(".\n");
        return t.append("\nGenerado automáticamente por el Sistema de Coordinación de Estatus (SICE).\n").toString();
    }

    // ------------------------------------------------------------------ apoyo

    /** «Ana (demo): rechazada; Luis (demo): sin capturar». Nunca dice nada de la contraseña misma. */
    private static String conexiones(ResumenEquipoDto r) {
        return r.alertas().conexion().stream().map(c -> c.nomCuenta() + ": " + switch (c.cveEstado()) {
            case "rechazada" -> "rechazada";
            case "vencida" -> "por actualizar";
            default -> "sin capturar";
        }).collect(Collectors.joining("; "));
    }

    /**
     * «Portal (Ana (demo)): falló el 28/12 10:00; App (Luis (demo)): el programado de hoy 10:00 no quedó registrado». El detalle
     * técnico del error no va al correo: lo ve cada quien en su historial.
     */
    private static String noSalieron(ResumenEquipoDto r, java.time.ZoneId zona) {
        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm");
        return r.alertas().noSalieron().stream().map(n -> n.nomProyecto() + " (" + n.nomCuenta() + "): "
                + ("sin_registro".equals(n.cveMotivo()) || n.stpIntento() == null
                        ? "el programado de hoy " + n.refHoraEnvio() + " no quedó registrado"
                        : "falló el " + f.format(n.stpIntento().atZone(zona)))).collect(Collectors.joining("; "));
    }

    /** «3 de 4 HU cerradas»; sin elementos, «sin datos». */
    static String fuente(ProyectoEquipoDto p) {
        if (p.numAvanceTotal() == 0) return "sin datos";
        String que = switch (p.cveFuenteAvance() == null ? "" : p.cveFuenteAvance()) {
            case "hu" -> "HU cerradas";
            case "cp" -> "casos diseñados";
            default -> "tareas concluidas";
        };
        return p.numAvanceHechas() + " de " + p.numAvanceTotal() + " " + que;
    }

    static String fechaHora(Instant i, ZoneId zona) {
        return i == null ? "—" : FECHA_HORA.format(i.atZone(zona));
    }

    /** fecha_hora de la 4.13: «Viernes 18/12/2026 19:00»; sin próximo (pausado o sin días), «—». */
    static String proximo(OffsetDateTime o, ZoneId zona) {
        if (o == null) return "—";
        LocalDateTime l = o.atZoneSameInstant(zona).toLocalDateTime();
        return DIAS[l.getDayOfWeek().getValue() - 1] + " " + FECHA_HORA.format(l);
    }

    static String fechaLarga(LocalDate d) {
        return d.getDayOfMonth() + " de " + MESES[d.getMonthValue() - 1] + " de " + d.getYear();
    }

    /** «del 14 al 18 de diciembre» o «del 29 de diciembre al 2 de enero» (TextoCorreo.textoSemana de mssice-envios). */
    static String textoSemana(LocalDate d) {
        LocalDate lunes = d.with(DayOfWeek.MONDAY);
        LocalDate viernes = lunes.plusDays(4);
        if (lunes.getMonth() == viernes.getMonth())
            return "del " + lunes.getDayOfMonth() + " al " + viernes.getDayOfMonth() + " de " + MESES[viernes.getMonthValue() - 1];
        return "del " + lunes.getDayOfMonth() + " de " + MESES[lunes.getMonthValue() - 1] + " al "
                + viernes.getDayOfMonth() + " de " + MESES[viernes.getMonthValue() - 1];
    }

    static String escapar(String texto) {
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

    /** Acentos como entidades: el cuerpo viaja en ASCII (html_ascii de la 4.13). */
    static String htmlAscii(String html) {
        StringBuilder sb = new StringBuilder(html.length() + 64);
        html.codePoints().forEach(cp -> {
            if (cp < 128) sb.append((char) cp);
            else sb.append("&#").append(cp).append(';');
        });
        return sb.toString();
    }
}
