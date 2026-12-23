package mx.gob.imss.mssice.envios.correo;

import static mx.gob.imss.mssice.envios.correo.TextoCorreo.aHtml;
import static mx.gob.imss.mssice.envios.correo.TextoCorreo.escapar;
import static mx.gob.imss.mssice.envios.correo.TextoCorreo.porcentaje;
import static mx.gob.imss.mssice.envios.correo.TextoCorreo.rellenar;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import mx.gob.imss.mssice.envios.correo.DatosCorreo.Caso;
import mx.gob.imss.mssice.envios.correo.DatosCorreo.Hallazgo;
import mx.gob.imss.mssice.envios.correo.DatosCorreo.Tarea;

/**
 * Arma el correo de estatus. Port de templates/correo.html, correo.txt y datos_correo() de la 4.13.
 * Los estilos van en línea (RN-23): Outlook ignora las hojas de estilo.
 *
 * Las tablas de avance (ejecución, resumen de actividades y enlaces, ref_avance) son el port de avance.py.
 * El anexo de TFS lleva, como la 4.13, el gráfico de asignación (estado × responsable), la dona de estado en PNG
 * ({@link GraficaHallazgos}), los hallazgos abiertos y las capturas del NFS (consulta de TFS y dashboards), citadas como cid:.
 */
public final class ArmadorCorreo {

    public static final String ASUNTO_DEFAULT = "Estatus del proyecto {proyecto} - Semana {semana}";
    public static final String TITULO_CP_DEFAULT = "HU / CU / Módulo / Funcionalidad";
    static final String TITULO_CP_ANTERIOR = "Nombre del (de la) < HU / CU / Módulo / Funcionalidad >";
    static final int MAX_ABIERTOS = 10;
    static final String CID_TFS = "estatus_tfs";

    private static final String FUENTE = "font-family:Arial, Helvetica, sans-serif;font-size:10pt;";
    private static final String TABLA = "<table cellspacing=\"0\" cellpadding=\"0\" style=\"border-collapse:collapse;" + FUENTE + "max-width:640px;width:100%;\">";
    private static final String TH = "background:#002060;color:#ffffff;border:1px solid #000000;padding:5px 8px;";
    private static final String TD = "border:1px solid #000000;padding:5px 8px;";

    private ArmadorCorreo() {
    }

    public static CorreoArmado armar(DatosCorreo d) {
        int cpI = d.casos().stream().mapToInt(Caso::identificados).sum();
        int cpD = d.casos().stream().mapToInt(Caso::disenados).sum();
        List<Hallazgo> abiertos = d.hallazgos().stream()
                .filter(h -> !d.estadosCerrados().contains(normal(h.estado())))
                .sorted(Comparator.comparingInt((Hallazgo h) -> TextoCorreo.ordenSeveridad(h.severidad()))
                        .thenComparingLong(h -> h.id() == null ? Long.MAX_VALUE : h.id()))
                .toList();
        CorreoArmado.Metricas m = new CorreoArmado.Metricas(cpI, cpD, porcentaje(cpD, cpI), d.hallazgos().size(), abiertos.size(),
                d.hallazgos().size() - abiertos.size());
        Map<String, String> ctx = contexto(d, m);
        boolean anexo = d.incluirHallazgos() && (m.hallazgosTotal() > 0 || !d.capturas().isEmpty());
        GraficaHallazgos graf = anexo ? GraficaHallazgos.de(d.hallazgos(), d.estadosCerrados()) : null;
        String asunto = rellenar(d.asunto() == null || d.asunto().isBlank() ? ASUNTO_DEFAULT : d.asunto(), ctx).strip();
        String tituloCp = d.tituloCp() != null && !d.tituloCp().isBlank() && !d.tituloCp().equals(TITULO_CP_ANTERIOR)
                ? d.tituloCp() : TITULO_CP_DEFAULT;
        String saludo = TextoCorreo.saludo(d.cveSaludo(), d.momento());
        AvanceCalculado av = AvanceCalculado.de(d.avance() == null ? Avance.leer(null) : d.avance());
        String html = TextoCorreo.htmlAscii(html(d, m, ctx, saludo, tituloCp, abiertos, anexo, av, graf));
        String texto = texto(d, m, ctx, saludo, tituloCp, abiertos, anexo, av, graf);
        return new CorreoArmado(asunto, html, texto, m, imagenes(d, anexo, graf));
    }

    /** Lo que el HTML cita como cid: (incrustadas de datos_correo en la 4.13). */
    static List<CorreoArmado.Imagen> imagenes(DatosCorreo d, boolean anexo, GraficaHallazgos graf) {
        List<CorreoArmado.Imagen> r = new java.util.ArrayList<>();
        if (graf != null) r.add(new CorreoArmado.Imagen(GraficaHallazgos.CID_DONA, "estado_hallazgos.png", "image/png", graf.dona(), false));
        if (!anexo) return r;
        int n = 0;
        for (DatosCorreo.Captura c : d.capturas()) {
            String ext = c.mime().endsWith("jpeg") ? ".jpg" : ".png";
            if (DatosCorreo.Captura.IMAGEN_TFS.equals(c.tipo()))
                r.add(new CorreoArmado.Imagen(CID_TFS, "Anexo_estatus_TFS" + ext, c.mime(), c.contenido(), true));
            else
                r.add(new CorreoArmado.Imagen("dashboard_tfs_" + (++n), nombreArchivo("Dashboard_TFS_" + n(c.titulo())) + ext, c.mime(),
                        c.contenido(), true));
        }
        return List.copyOf(r);
    }

    static String nombreArchivo(String t) {
        String limpio = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replaceAll("[^A-Za-z0-9_-]+", "_").replaceAll("^_+|_+$", "");
        return limpio.length() > 80 ? limpio.substring(0, 80) : limpio;
    }

    static Map<String, String> contexto(DatosCorreo d, CorreoArmado.Metricas m) {
        Map<String, Long> porEstado = new LinkedHashMap<>();
        d.tareas().forEach(t -> porEstado.merge(t.estado() == null ? "" : t.estado(), 1L, Long::sum));
        Map<String, String> ctx = new LinkedHashMap<>();
        ctx.put("destinatario", n(d.nombreDestinatario()));
        ctx.put("proyecto", n(d.nombreProyecto()));
        ctx.put("horario", n(d.horario()));
        ctx.put("dias_daily", TextoCorreo.textoDiasDaily(d.diasDaily()));
        ctx.put("fecha", TextoCorreo.fechaLarga(d.momento().toLocalDate()));
        ctx.put("semana", TextoCorreo.textoSemana(d.momento().toLocalDate()));
        ctx.put("remitente", n(d.nombreRemitente()));
        ctx.put("cp_identificados", String.valueOf(m.cpIdentificados()));
        ctx.put("cp_disenados", String.valueOf(m.cpDisenados()));
        ctx.put("avance_cp", String.valueOf(m.avanceCp()));
        ctx.put("hallazgos_total", String.valueOf(m.hallazgosTotal()));
        ctx.put("hallazgos_abiertos", String.valueOf(m.hallazgosAbiertos()));
        ctx.put("hallazgos_cerrados", String.valueOf(m.hallazgosCerrados()));
        ctx.put("tareas_concluidas", String.valueOf(porEstado.getOrDefault("Concluido", 0L)));
        ctx.put("tareas_en_proceso", String.valueOf(porEstado.getOrDefault("En proceso", 0L)));
        return ctx;
    }

    private static String html(DatosCorreo d, CorreoArmado.Metricas m, Map<String, String> ctx, String saludo, String tituloCp,
                               List<Hallazgo> abiertos, boolean anexo, AvanceCalculado av, GraficaHallazgos graf) {
        StringBuilder h = new StringBuilder(8192);
        h.append("<!DOCTYPE html>\n<html lang=\"es\">\n<head><meta charset=\"utf-8\"><title>").append(escapar(d.nombreProyecto()))
                .append("</title></head>\n<body style=\"margin:0;padding:0;\">\n")
                .append("<div style=\"font-family:Arial, Helvetica, sans-serif;font-size:11pt;color:#000000;line-height:1.35;max-width:680px;\">\n\n");
        String dest = ctx.get("destinatario");
        h.append("<p style=\"margin:0 0 14px 0;\">").append(escapar(saludo)).append(dest.isEmpty() ? "" : " " + escapar(dest)).append(",</p>\n\n");
        h.append("<p style=\"margin:0 0 14px 0;\">").append(aHtml(d.intro(), ctx)).append("</p>\n\n");
        h.append("<p style=\"margin:0 0 6px 0;\"><b>Avance de Tareas</b></p>\n\n");

        if (!d.tareas().isEmpty()) {
            h.append(TABLA).append("\n  <tr>\n")
                    .append("    <th align=\"left\" style=\"").append(TH).append("font-weight:bold;text-align:left;width:34%;\">Descripción</th>\n")
                    .append("    <th align=\"left\" style=\"").append(TH).append("font-weight:bold;text-align:left;width:18%;\">Estado</th>\n")
                    .append("    <th align=\"left\" style=\"").append(TH).append("font-weight:bold;text-align:left;\">Observaciones</th>\n  </tr>\n");
            for (Tarea t : d.tareas()) {
                h.append("  <tr>\n")
                        .append("    <td valign=\"top\" style=\"").append(TD).append("\">").append(aHtml(t.descripcion(), ctx)).append("</td>\n")
                        .append("    <td valign=\"top\" style=\"").append(TD).append("\">").append(aHtml(t.estado(), ctx)).append("</td>\n")
                        .append("    <td valign=\"top\" style=\"").append(TD).append("\">").append(aHtml(t.observaciones(), ctx)).append("</td>\n")
                        .append("  </tr>\n");
            }
            h.append("</table>\n");
        }

        if (!d.casos().isEmpty()) {
            h.append("\n<br>\n").append(TABLA).append("\n  <tr>\n")
                    .append("    <th style=\"").append(TH).append("text-align:left;width:40%;\">").append(escapar(tituloCp)).append("</th>\n")
                    .append("    <th style=\"").append(TH).append("text-align:center;width:20%;\">CP Identificados</th>\n")
                    .append("    <th style=\"").append(TH).append("text-align:center;width:20%;\">CP Diseñados</th>\n")
                    .append("    <th style=\"").append(TH).append("text-align:center;width:20%;\">% Avance</th>\n  </tr>\n");
            for (Caso c : d.casos()) {
                h.append("  <tr>\n")
                        .append("    <td style=\"").append(TD).append("text-align:left;\">").append(escapar(c.nombre())).append("</td>\n")
                        .append("    <td style=\"").append(TD).append("text-align:center;\">").append(c.identificados()).append("</td>\n")
                        .append("    <td style=\"").append(TD).append("text-align:center;\">").append(c.disenados()).append("</td>\n")
                        .append("    <td style=\"").append(TD).append("text-align:center;\">").append(porcentaje(c.disenados(), c.identificados())).append("%</td>\n")
                        .append("  </tr>\n");
            }
            String tot = TH + "font-weight:bold;text-align:center;";
            h.append("  <tr>\n    <td style=\"border:none;padding:5px 8px;\"></td>\n")
                    .append("    <td style=\"").append(tot).append("\">").append(m.cpIdentificados()).append("</td>\n")
                    .append("    <td style=\"").append(tot).append("\">").append(m.cpDisenados()).append("</td>\n")
                    .append("    <td style=\"").append(tot).append("\">").append(m.avanceCp()).append("%</td>\n  </tr>\n</table>\n");
        }

        htmlEjecucion(h, av);
        htmlResumen(h, av);

        if (anexo) {
            h.append("\n<br>\n<p style=\"margin:0 0 4px 0;\"><b>Anexo: estatus del TFS</b></p>\n");
        }
        if (anexo && m.hallazgosTotal() > 0) {
            h.append("<p style=\"margin:0 0 8px 0;font-size:10pt;\">").append(m.hallazgosTotal()).append(" hallazgos registrados · ")
                    .append(m.hallazgosAbiertos()).append(" abiertos · ").append(m.hallazgosCerrados()).append(" cerrados (")
                    .append(porcentaje(m.hallazgosCerrados(), m.hallazgosTotal())).append("%)</p>\n");
            if (graf != null) htmlGrafica(h, graf);
            if (!abiertos.isEmpty()) {
                h.append("<br>\n").append(TABLA).append("\n  <tr>\n")
                        .append("    <th style=\"").append(TH).append("text-align:center;width:10%;\">ID</th>\n")
                        .append("    <th style=\"").append(TH).append("text-align:left;\">Hallazgo abierto</th>\n")
                        .append("    <th style=\"").append(TH).append("text-align:left;width:14%;\">Estado</th>\n")
                        .append("    <th style=\"").append(TH).append("text-align:left;width:22%;\">Asignado a</th>\n  </tr>\n");
                for (Hallazgo x : abiertos.subList(0, Math.min(MAX_ABIERTOS, abiertos.size()))) {
                    String id = x.id() == null ? "—" : String.valueOf(x.id());
                    String celdaId = x.url() != null && !x.url().isBlank() && esHttp(x.url())
                            ? "<a href=\"" + escapar(x.url()) + "\" style=\"color:#1f3a75;\">" + id + "</a>" : id;
                    h.append("  <tr>\n")
                            .append("    <td style=\"").append(TD).append("text-align:center;\">").append(celdaId).append("</td>\n")
                            .append("    <td style=\"").append(TD).append("\">").append(escapar(x.titulo())).append("</td>\n")
                            .append("    <td style=\"").append(TD).append("\">").append(escapar(vacio(x.estado(), "—"))).append("</td>\n")
                            .append("    <td style=\"").append(TD).append("\">").append(escapar(vacio(x.asignado(), "Sin asignar"))).append("</td>\n")
                            .append("  </tr>\n");
                }
                h.append("</table>\n");
                if (abiertos.size() > MAX_ABIERTOS)
                    h.append("<p style=\"margin:4px 0 0 0;font-size:10pt;\">… y ").append(abiertos.size() - MAX_ABIERTOS)
                            .append(" hallazgos abiertos más en TFS.</p>\n");
            } else {
                h.append("<p style=\"margin:0;font-size:10pt;\">Sin hallazgos abiertos.</p>\n");
            }
        }
        if (anexo) htmlCapturas(h, d);

        if (d.nota() != null && !d.nota().isBlank())
            h.append("\n<p style=\"margin:18px 0 14px 0;\"><b>Nota:</b> ").append(aHtml(d.nota(), ctx)).append("</p>\n");
        else
            h.append("\n<br>\n");
        htmlEnlaces(h, av, ctx);
        if (d.cierre() != null && !d.cierre().isBlank())
            h.append("\n<p style=\"margin:0 0 14px 0;\">").append(aHtml(d.cierre(), ctx)).append("</p>\n");
        h.append("\n<p style=\"margin:0;\">").append(aHtml(d.firma(), ctx)).append("</p>\n\n</div>\n</body>\n</html>");
        return h.toString();
    }

    private static String texto(DatosCorreo d, CorreoArmado.Metricas m, Map<String, String> ctx, String saludo, String tituloCp,
                                List<Hallazgo> abiertos, boolean anexo, AvanceCalculado av, GraficaHallazgos graf) {
        StringBuilder t = new StringBuilder(2048);
        String dest = ctx.get("destinatario");
        t.append(saludo).append(dest.isEmpty() ? "" : " " + dest).append(",\n\n");
        t.append(rellenar(d.intro(), ctx)).append("\n\nAVANCE DE TAREAS\n");
        for (Tarea x : d.tareas()) {
            t.append("- ").append(rellenar(x.descripcion(), ctx)).append(" | ").append(rellenar(x.estado(), ctx)).append('\n');
            String obs = rellenar(x.observaciones(), ctx);
            if (!obs.isBlank()) t.append("  ").append(obs.replace("\n", "\n  ")).append('\n');
        }
        if (!d.casos().isEmpty()) {
            t.append('\n').append(tituloCp).append(" | CP Identificados | CP Diseñados | % Avance\n");
            for (Caso c : d.casos())
                t.append(n(c.nombre())).append(" | ").append(c.identificados()).append(" | ").append(c.disenados()).append(" | ")
                        .append(porcentaje(c.disenados(), c.identificados())).append("%\n");
            t.append("TOTAL | ").append(m.cpIdentificados()).append(" | ").append(m.cpDisenados()).append(" | ").append(m.avanceCp()).append("%\n");
        }
        textoAvance(t, av);
        if (anexo) t.append("\nANEXO: ESTATUS DEL TFS\n");
        if (anexo && m.hallazgosTotal() > 0) {
            t.append(m.hallazgosTotal()).append(" hallazgos · ").append(m.hallazgosAbiertos())
                    .append(" abiertos · ").append(m.hallazgosCerrados()).append(" cerrados (")
                    .append(porcentaje(m.hallazgosCerrados(), m.hallazgosTotal())).append("%)\n");
            if (graf != null) {
                t.append("Asignación:\n");
                for (GraficaHallazgos.Fila f : graf.filas()) {
                    t.append("  ").append(f.estado()).append(": ");
                    for (int i = 0; i < graf.columnas().size(); i++)
                        t.append(i > 0 ? ", " : "").append(graf.columnas().get(i).nombre()).append(' ').append(f.valores().get(i));
                    t.append(" (total ").append(f.total()).append(")\n");
                }
            }
            for (Hallazgo x : abiertos.subList(0, Math.min(MAX_ABIERTOS, abiertos.size())))
                t.append("  #").append(x.id() == null ? "" : x.id()).append(' ').append(n(x.titulo())).append(" | ")
                        .append(n(x.estado())).append(" | ").append(vacio(x.asignado(), "Sin asignar")).append('\n');
        }
        if (anexo) {
            for (DatosCorreo.Captura c : d.capturas())
                if (DatosCorreo.Captura.DASHBOARD.equals(c.tipo()))
                    t.append("Se adjunta el dashboard de TFS «").append(n(c.titulo())).append("»: ").append(n(c.url())).append('\n');
            if (d.capturas().stream().anyMatch(c -> DatosCorreo.Captura.IMAGEN_TFS.equals(c.tipo())))
                t.append("Se adjunta la imagen de la consulta de TFS.\n");
        }
        if (d.nota() != null && !d.nota().isBlank()) t.append("\nNota: ").append(rellenar(d.nota(), ctx)).append('\n');
        if (av.enlaces().mostrar()) {
            t.append('\n');
            int i = 1;
            for (AvanceCalculado.EnlaceCalculado l : av.enlaces().lista())
                t.append(i++).append(". ").append(l.antes()).append(l.url().isEmpty() ? "" : " " + l.url())
                        .append(l.despues().isEmpty() ? "" : " " + l.despues()).append(" **\n");
            t.append(av.enlaces().recordatorio()).append('\n');
        }
        t.append('\n').append(rellenar(d.cierre(), ctx)).append("\n\n").append(rellenar(d.firma(), ctx)).append('\n');
        return t.toString();
    }

    private static void htmlEjecucion(StringBuilder h, AvanceCalculado av) {
        AvanceCalculado.Ejecucion e = av.ejecucion();
        if (!e.mostrar()) return;
        h.append("\n<br>\n");
        if (!av.titulo().isBlank()) h.append("<p style=\"margin:0 0 6px 0;\"><b>").append(escapar(av.titulo())).append("</b></p>\n");
        h.append(TABLA).append("\n  <tr>\n")
                .append("    <th style=\"").append(TH).append("text-align:left;width:22%;\">HU / CU / Módulo / Funcionalidad</th>\n")
                .append("    <th style=\"").append(TH).append("text-align:center;width:9%;\">Total CP</th>\n")
                .append("    <th style=\"").append(TH).append("text-align:center;width:10%;\">% Ejecución</th>\n")
                .append("    <th style=\"").append(TH).append("text-align:center;width:9%;\">Exitosos</th>\n")
                .append("    <th style=\"").append(TH).append("text-align:center;width:9%;\">Fallidos</th>\n")
                .append("    <th style=\"").append(TH).append("text-align:center;width:10%;\">Pendientes</th>\n")
                .append("    <th style=\"").append(TH).append("text-align:left;\">Observaciones</th>\n  </tr>\n");
        String c = TD + "text-align:center;";
        for (AvanceCalculado.FilaCalculada f : e.filas()) {
            h.append("  <tr>\n")
                    .append("    <td style=\"").append(TD).append("\">").append(escapar(f.nombre())).append("</td>\n")
                    .append("    <td style=\"").append(c).append("\">").append(f.total()).append("</td>\n")
                    // Lo que falta por ejecutar se marca en amarillo, como en la 4.13.
                    .append("    <td style=\"").append(c).append(f.pct() < 100 ? "background:#fff2cc;" : "").append("\">").append(f.pct()).append("%</td>\n")
                    .append("    <td style=\"").append(c).append("\">").append(f.exitosos()).append("</td>\n")
                    .append("    <td style=\"").append(c).append("\">").append(f.fallidos()).append("</td>\n")
                    .append("    <td style=\"").append(c).append("\">").append(f.pendientes()).append("</td>\n")
                    .append("    <td style=\"").append(TD).append("\">").append(escapar(f.obs())).append("</td>\n")
                    .append("  </tr>\n");
        }
        String tot = TH + "text-align:center;font-weight:bold;";
        AvanceCalculado.Totales t = e.tot();
        h.append("  <tr>\n    <td style=\"border:none;padding:5px 8px;\"></td>\n")
                .append("    <td style=\"").append(tot).append("\">").append(t.total()).append("</td>\n")
                .append("    <td style=\"").append(tot).append("\">").append(t.pct()).append("%</td>\n")
                .append("    <td style=\"").append(tot).append("\">").append(t.exitosos()).append("</td>\n")
                .append("    <td style=\"").append(tot).append("\">").append(t.fallidos()).append("</td>\n")
                .append("    <td style=\"").append(tot).append("\">").append(t.pendientes()).append("</td>\n")
                .append("    <td style=\"border:none;padding:5px 8px;\"></td>\n  </tr>\n</table>\n");
    }

    private static void htmlResumen(StringBuilder h, AvanceCalculado av) {
        AvanceCalculado.Resumen r = av.resumen();
        if (!r.mostrar()) return;
        h.append("\n<br>\n<p style=\"margin:0 0 2px 0;\"><b>").append(escapar(r.titulo())).append("</b></p>\n");
        if (!av.titulo().isBlank()) h.append("<p style=\"margin:0 0 6px 0;\">").append(escapar(av.titulo())).append("</p>\n");
        h.append("<table cellspacing=\"0\" cellpadding=\"0\" style=\"border-collapse:collapse;").append(FUENTE)
                .append("max-width:480px;width:100%;\">\n  <tr>\n")
                .append("    <th style=\"").append(TH).append("text-align:center;width:10%;\">N°</th>\n")
                .append("    <th style=\"").append(TH).append("text-align:left;\">Actividad</th>\n")
                .append("    <th style=\"").append(TH).append("text-align:center;width:22%;\">Avance (%)</th>\n  </tr>\n");
        int i = 1;
        for (AvanceCalculado.ActividadCalculada a : r.actividades()) {
            h.append("  <tr>\n")
                    .append("    <td style=\"").append(TD).append("text-align:center;\">").append(i++).append("</td>\n")
                    .append("    <td style=\"").append(TD).append("\">").append(escapar(a.nombre())).append("</td>\n")
                    .append("    <td style=\"").append(TD).append("text-align:center;\">").append(AvanceCalculado.fmtPct(a.avance())).append("</td>\n")
                    .append("  </tr>\n");
        }
        h.append("  <tr>\n    <td style=\"border:none;\"></td>\n")
                .append("    <td style=\"").append(TH).append("font-weight:bold;\">% Total a reportar</td>\n")
                .append("    <td style=\"").append(TH).append("text-align:center;font-weight:bold;\">")
                .append(AvanceCalculado.dosDecimales(r.total())).append("</td>\n  </tr>\n</table>\n");
    }

    private static void htmlEnlaces(StringBuilder h, AvanceCalculado av, Map<String, String> ctx) {
        AvanceCalculado.Enlaces e = av.enlaces();
        if (!e.mostrar()) return;
        h.append('\n');
        int i = 1;
        for (AvanceCalculado.EnlaceCalculado l : e.lista()) {
            h.append("<p style=\"margin:0 0 8px 0;\">").append(i++).append(". ").append(escapar(l.antes()));
            if (!l.url().isEmpty())
                h.append(' ').append(esHttp(l.url())
                        ? "<a href=\"" + escapar(l.url()) + "\" style=\"color:#1f3a75;\">" + escapar(l.url()) + "</a>" : escapar(l.url()));
            if (!l.despues().isEmpty()) h.append(' ').append(escapar(l.despues()));
            h.append(" **</p>\n");
        }
        if (!e.recordatorio().isBlank())
            h.append("<div style=\"margin:12px 0 14px 0;font-size:10pt;\">")
                    .append(aHtml(e.recordatorio().replaceAll("(?m)^\\*\\s+", "- "), ctx)).append("</div>\n");
    }

    private static void textoAvance(StringBuilder t, AvanceCalculado av) {
        AvanceCalculado.Ejecucion e = av.ejecucion();
        if (e.mostrar()) {
            t.append('\n');
            if (!av.titulo().isBlank()) t.append(av.titulo()).append('\n');
            t.append("HU / CU / Módulo | Total CP | % Ejecución | Exitosos | Fallidos | Pendientes | Observaciones\n");
            for (AvanceCalculado.FilaCalculada f : e.filas())
                t.append(f.nombre()).append(" | ").append(f.total()).append(" | ").append(f.pct()).append("% | ").append(f.exitosos())
                        .append(" | ").append(f.fallidos()).append(" | ").append(f.pendientes()).append(" | ").append(f.obs()).append('\n');
            AvanceCalculado.Totales x = e.tot();
            t.append("TOTAL | ").append(x.total()).append(" | ").append(x.pct()).append("% | ").append(x.exitosos()).append(" | ")
                    .append(x.fallidos()).append(" | ").append(x.pendientes()).append('\n');
        }
        AvanceCalculado.Resumen r = av.resumen();
        if (r.mostrar()) {
            t.append('\n').append(r.titulo()).append('\n');
            int i = 1;
            for (AvanceCalculado.ActividadCalculada a : r.actividades())
                t.append(i++).append(". ").append(a.nombre()).append(": ").append(AvanceCalculado.fmtPct(a.avance())).append('\n');
            t.append("% Total a reportar: ").append(AvanceCalculado.dosDecimales(r.total())).append('\n');
        }
    }

    /** Un enlace del correo solo puede ser http(s): un «javascript:» importado de un archivo no se vuelve enlace. */
    private static boolean esHttp(String url) {
        String u = url.strip().toLowerCase(Locale.ROOT);
        return u.startsWith("http://") || u.startsWith("https://");
    }

    private static String normal(String estado) {
        return estado == null ? "" : estado.strip().toLowerCase(Locale.ROOT);
    }

    private static String n(String s) {
        return s == null ? "" : s;
    }

    private static String vacio(String s, String siVacio) {
        return s == null || s.isBlank() ? siVacio : s;
    }

    private static final String TH_G = "background:#002060;color:#ffffff;border:1px solid #000000;padding:5px 8px;";
    private static final String TD_G = "border:1px solid #000000;padding:6px;";

    /** «Gráfico asignación» y «Gráfico estado» del anexo (correo.html de la 4.13). */
    static void htmlGrafica(StringBuilder h, GraficaHallazgos g) {
        String tabla = "<table cellspacing=\"0\" cellpadding=\"0\" style=\"border-collapse:collapse;" + FUENTE + "\">";
        h.append("<p style=\"margin:0 0 4px 0;font-size:10pt;\"><b>Gráfico asignación</b></p>\n").append(tabla).append("\n  <tr>\n")
                .append("    <th style=\"").append(TH_G).append("text-align:left;\">Estado</th>\n    ");
        for (GraficaHallazgos.Columna c : g.columnas())
            h.append("<th style=\"").append(TH_G).append("text-align:center;min-width:64px;\" title=\"").append(escapar(c.completo())).append("\">")
                    .append(escapar(c.nombre())).append("</th>");
        h.append("\n    <th style=\"").append(TH_G).append("text-align:center;\">Total</th>\n  </tr>\n");
        for (GraficaHallazgos.Fila f : g.filas()) {
            h.append("  <tr>\n    <td style=\"").append(TD_G).append("\">").append(escapar(f.estado())).append("</td>\n    ");
            for (int i = 0; i < f.valores().size(); i++) {
                int v = f.valores().get(i);
                h.append("<td style=\"").append(TD_G).append("text-align:center;").append(v > 0 ? "background:" + g.columnas().get(i).color() + ";" : "")
                        .append("\">").append(v).append("</td>");
            }
            h.append("\n    <td style=\"").append(TD_G).append("text-align:center;font-weight:bold;\">").append(f.total()).append("</td>\n  </tr>\n");
        }
        h.append("  <tr>\n    <td style=\"").append(TH_G).append("font-weight:bold;\">Total</td>\n    ");
        for (int t : g.totales()) h.append("<td style=\"").append(TH_G).append("text-align:center;font-weight:bold;\">").append(t).append("</td>");
        h.append("\n    <td style=\"").append(TH_G).append("text-align:center;font-weight:bold;\">").append(g.total()).append("</td>\n  </tr>\n</table>\n<br>\n")
                .append("<p style=\"margin:0 0 4px 0;font-size:10pt;\"><b>Gráfico estado</b></p>\n").append(tabla).append("\n  <tr>\n")
                .append("    <td style=\"padding:0 18px 0 0;vertical-align:middle;\"><img src=\"cid:").append(GraficaHallazgos.CID_DONA)
                .append("\" width=\"150\" height=\"150\" alt=\"Hallazgos por estado: ").append(g.total())
                .append("\" style=\"display:block;width:150px;height:150px;\"></td>\n    <td style=\"vertical-align:middle;\">\n      ").append(tabla).append("\n");
        for (GraficaHallazgos.SegmentoEstado s : g.segmentos())
            h.append("        <tr>\n          <td style=\"padding:3px 6px 3px 0;\"><span style=\"display:inline-block;width:10px;height:10px;background:")
                    .append(s.color()).append(";\">&nbsp;</span></td>\n          <td style=\"padding:3px 14px 3px 0;\">").append(escapar(s.etiqueta()))
                    .append("</td>\n          <td style=\"padding:3px 8px 3px 0;text-align:right;\"><b>").append(s.valor())
                    .append("</b></td>\n          <td style=\"padding:3px 0;color:#555555;\">").append(s.pct()).append("%</td>\n        </tr>\n");
        h.append("      </table>\n    </td>\n  </tr>\n</table>\n");
    }

    /** Imagen de la consulta de TFS y dashboards, al final del anexo. */
    static void htmlCapturas(StringBuilder h, DatosCorreo d) {
        int n = 0;
        for (DatosCorreo.Captura c : d.capturas()) {
            int ancho = c.ancho() <= 0 ? 640 : Math.min(640, c.ancho());
            String img;
            if (DatosCorreo.Captura.IMAGEN_TFS.equals(c.tipo())) {
                h.append("<p style=\"margin:10px 0 4px 0;font-size:10pt;\">Consulta de TFS").append(c.fecha() == null ? "" : " al " + c.fecha()).append(":</p>\n");
                img = "<img src=\"cid:" + CID_TFS + "\" alt=\"Anexo: estatus del TFS\"";
            } else {
                n++;
                h.append("<p style=\"margin:12px 0 4px 0;font-size:10pt;\"><b>").append(escapar(n(c.titulo()))).append("</b>")
                        .append(c.fecha() == null ? "" : " (dashboard de TFS al " + c.fecha() + ")");
                if (c.url() != null && esHttp(c.url()))
                    h.append(" · <a href=\"").append(escapar(c.url())).append("\" style=\"color:#1f3a75;\">Ver en TFS</a>");
                h.append("</p>\n");
                img = "<img src=\"cid:dashboard_tfs_" + n + "\" alt=\"" + escapar(n(c.titulo())) + "\"";
            }
            h.append(img).append(" width=\"").append(ancho).append("\" style=\"display:block;max-width:640px;width:").append(ancho)
                    .append("px;height:auto;border:1px solid #000000;\">\n");
        }
    }
}
