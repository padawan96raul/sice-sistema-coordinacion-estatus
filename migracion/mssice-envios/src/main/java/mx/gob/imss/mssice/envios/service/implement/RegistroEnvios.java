package mx.gob.imss.mssice.envios.service.implement;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.envios.correo.CorreoArmado;
import mx.gob.imss.mssice.envios.correo.DatosCorreo;
import mx.gob.imss.mssice.envios.correo.Direccion;
import mx.gob.imss.mssice.envios.correo.TextoCorreo;
import mx.gob.imss.mssice.envios.entity.EnvioEntity;
import mx.gob.imss.mssice.envios.repository.CorreoRepository;
import mx.gob.imss.mssice.envios.repository.EnvioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lo que se guarda de un envío, en una sola transacción y fuera de la llamada al relay: el historial y, si el correo
 * salió a sus destinatarios, el último envío del proyecto, su huella y la foto semanal para el tablero del jefe. Si salió por el
 * relay y el proyecto tiene «limpiar concluidas», da de baja las actividades manuales concluidas que no se repiten.
 */
@Component
@RequiredArgsConstructor
class RegistroEnvios {

    private final EnvioRepository envioRepository;
    private final CorreoRepository correoRepository;

    @Value("${app.zona-horaria}")
    private String zonaHoraria;

    /**
     * @param completo el correo fue a sus destinatarios (no «Prueba a mí» ni un error): cuenta como el estatus de la semana
     * @return si el estatus salió sin cambios respecto al envío anterior
     */
    @Transactional
    public boolean registrar(CorreoPreparado c, String cveDisparo, String cveEstado, List<Direccion> para, List<Direccion> cc,
                             String detalle, Instant momento, String usuario, boolean completo) {
        boolean sinCambios = completo && c.sinCambios();
        EnvioEntity e = new EnvioEntity();
        e.setIdProyecto(c.proyecto().getIdProyecto());
        e.setNomProyecto(c.proyecto().getNomProyecto());
        e.setIdDisparoEnvio(correoRepository.idDisparo(cveDisparo).orElseThrow(() -> sinCatalogo("sicec_disparo_envio", cveDisparo)));
        e.setIdEstadoEnvio(correoRepository.idEstado(cveEstado).orElseThrow(() -> sinCatalogo("sicec_estado_envio", cveEstado)));
        e.setRefDestinatarios(recortar(destinatarios(para, cc), 4100));
        e.setDesAsunto(recortar(c.correo().asunto(), 300));
        e.setDesDetalle(recortar(detalle, 4000));
        e.setIndSinCambios(sinCambios);
        e.setStpEnvio(momento);
        e.setCveUsuarioAlta(usuario);
        e.setStpAlta(momento);
        envioRepository.save(e);

        if (completo) {
            LocalDate hoy = momento.atZone(ZoneId.of(zonaHoraria)).toLocalDate();
            String huella = c.huella();
            // Como la 4.13: solo cuando el correo salió (no con el .eml, que es un borrador) y si el proyecto lo pide. La huella se
            // guarda ya sin las concluidas, para que el siguiente envío no cuente la limpieza como un cambio de la persona.
            if ("enviado".equals(cveEstado) && Boolean.TRUE.equals(c.proyecto().getIndLimpiarConcluidas())
                    && correoRepository.limpiarConcluidas(c.proyecto().getIdProyecto(), momento, usuario) > 0)
                huella = PreparadorCorreo.huella(c.proyecto(), correoRepository.tareas(c.proyecto().getIdProyecto()),
                        correoRepository.casos(c.proyecto().getIdProyecto()));
            correoRepository.registrarUltimoEnvio(c.proyecto().getIdProyecto(), hoy, huella);
            CorreoArmado.Metricas m = c.correo().metricas();
            correoRepository.guardarSemana(c.proyecto().getIdProyecto(), TextoCorreo.lunesDe(hoy), momento,
                    m.cpIdentificados(), m.cpDisenados(), m.avanceCp(), m.hallazgosAbiertos(), m.hallazgosTotal(),
                    tareasJson(c.datos().tareas()), casosJson(c.datos().casos()), c.proyecto().getDesNota(), usuario);
        }
        return sinCambios;
    }

    /** @return true si este proceso tomó el envío de hoy del proyecto (ver CorreoRepository.tomarEnvioDelDia). */
    @Transactional
    public boolean tomarEnvioDelDia(Long idProyecto, LocalDate hoy) {
        return correoRepository.tomarEnvioDelDia(idProyecto, hoy) == 1;
    }

    /** «a, b | CC: c», como el historial de la 4.13. */
    static String destinatarios(List<Direccion> para, List<Direccion> cc) {
        String p = para.stream().map(Direccion::texto).collect(Collectors.joining(", "));
        return cc.isEmpty() ? p : p + " | CC: " + cc.stream().map(Direccion::texto).collect(Collectors.joining(", "));
    }

    static String tareasJson(List<DatosCorreo.Tarea> tareas) {
        return tareas.stream().map(t -> "{\"descripcion\":" + json(t.descripcion()) + ",\"estado\":" + json(t.estado())
                + ",\"observaciones\":" + json(t.observaciones()) + "}").collect(Collectors.joining(",", "[", "]"));
    }

    static String casosJson(List<DatosCorreo.Caso> casos) {
        return casos.stream().map(c -> "{\"nombre\":" + json(c.nombre()) + ",\"identificados\":" + c.identificados()
                + ",\"disenados\":" + c.disenados() + "}").collect(Collectors.joining(",", "[", "]"));
    }

    static String json(String s) {
        if (s == null) return "null";
        StringBuilder sb = new StringBuilder("\"");
        for (char ch : s.toCharArray()) {
            switch (ch) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (ch < 0x20) sb.append(String.format("\\u%04x", (int) ch));
                    else sb.append(ch);
                }
            }
        }
        return sb.append('"').toString();
    }

    private static String recortar(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private static IllegalStateException sinCatalogo(String tabla, String cve) {
        return new IllegalStateException("Falta la clave '" + cve + "' en " + tabla + " (semillas V2).");
    }
}
