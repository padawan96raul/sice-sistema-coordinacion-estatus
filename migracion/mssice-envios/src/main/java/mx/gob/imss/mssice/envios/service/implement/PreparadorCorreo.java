package mx.gob.imss.mssice.envios.service.implement;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.envios.correo.ArmadorCorreo;
import mx.gob.imss.mssice.envios.correo.Avance;
import mx.gob.imss.mssice.envios.correo.CorreoArmado;
import mx.gob.imss.mssice.envios.correo.DatosCorreo;
import mx.gob.imss.mssice.envios.correo.Direccion;
import mx.gob.imss.mssice.envios.projection.CasoCorreoProjection;
import mx.gob.imss.mssice.envios.projection.DestinatarioProjection;
import mx.gob.imss.mssice.envios.projection.ProyectoCorreoProjection;
import mx.gob.imss.mssice.envios.projection.TareaCorreoProjection;
import mx.gob.imss.mssice.envios.repository.CorreoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Lee de la base todo lo que lleva el correo de un proyecto y lo arma (datos_correo de la 4.13). */
@Component
@RequiredArgsConstructor
class PreparadorCorreo {

    /** tfs_estados_cerrados de la 4.13 (sice/ajustes.py). Se usa si no hay parámetro en sicep_parametro. */
    static final String ESTADOS_CERRADOS_DEFAULT = "Closed, Done, Resolved, Removed, Cerrado, Resuelto, Terminado, Eliminado, "
            + "Atendido, Corregido, Solucionado, Validado, Concluido, Rechazado";

    private final CorreoRepository repositorio;
    private final mx.gob.imss.mssice.envios.config.NfsPropiedades nfs;

    @Value("${app.zona-horaria}")
    private String zonaHoraria;

    @Transactional(readOnly = true)
    public CorreoPreparado preparar(ProyectoCorreoProjection p, Instant ahora) {
        Long id = p.getIdProyecto();
        List<TareaCorreoProjection> tareas = repositorio.tareas(id);
        List<CasoCorreoProjection> casos = repositorio.casos(id);
        ZoneId zona = ZoneId.of(zonaHoraria);
        mx.gob.imss.mssice.envios.correo.LectorCapturas.Resultado capturas = Boolean.TRUE.equals(p.getIndIncluirHallazgos())
                ? mx.gob.imss.mssice.envios.correo.LectorCapturas.leer(java.nio.file.Path.of(nfs.ruta()), repositorio.capturas(id),
                        repositorio.dashboards(id).orElse(null), zona)
                : new mx.gob.imss.mssice.envios.correo.LectorCapturas.Resultado(List.of(), List.of());
        DatosCorreo datos = new DatosCorreo(
                p.getNomProyecto(), p.getNomDestinatario(), p.getDesAsunto(), p.getCveSaludo(), p.getDesIntro(), p.getDesHorario(),
                p.getDesTituloCp(), p.getDesNota(), p.getDesCierre(), Boolean.TRUE.equals(p.getIndIncluirHallazgos()),
                p.getNomCuenta(), p.getDesFirma(),
                tareas.stream().map(t -> new DatosCorreo.Tarea(t.getDesTarea(), t.getDesEstado(), t.getDesObservacion())).toList(),
                casos.stream().map(c -> new DatosCorreo.Caso(c.getNomArea(),
                        c.getNumIdentificados() == null ? 0 : c.getNumIdentificados(),
                        c.getNumDisenados() == null ? 0 : c.getNumDisenados())).toList(),
                repositorio.hallazgos(id).stream().map(h -> new DatosCorreo.Hallazgo(h.getNumItemTfs(), h.getDesTitulo(),
                        h.getNomEstadoTfs(), h.getNomAsignado(), h.getNomSeveridad(), h.getRefUrl())).toList(),
                estadosCerrados(),
                repositorio.diasDaily(id),
                ahora.atZone(zona).toLocalDateTime(),
                Avance.leer(p.getRefAvance()),
                capturas.capturas());
        CorreoArmado correo = ArmadorCorreo.armar(datos);

        Direccion persona = p.getRefCorreoCuenta() == null || p.getRefCorreoCuenta().isBlank()
                ? null : new Direccion(p.getNomCuenta(), p.getRefCorreoCuenta());
        List<Direccion> para = new ArrayList<>();
        List<Direccion> cc = new ArrayList<>();
        CopiaJefe.Config copia = CopiaJefe.leer(repositorio);
        List<Direccion> jefes = copia.activa() ? CopiaJefe.destinatarios(repositorio, copia) : List.of();
        repartir(repositorio.destinatarios(id), persona, para, cc, jefes);

        String huella = huella(p, tareas, casos);
        boolean sinCambios = p.getCveHuellaEnvio() != null && p.getCveHuellaEnvio().equals(huella);

        List<String> avisos = new ArrayList<>();
        if (para.isEmpty()) avisos.add("El proyecto no tiene destinatarios «Para»: agrégalos en Proyectos antes de enviar.");
        if (copia.activa() && jefes.isEmpty())
            avisos.add("La copia al jefe de área está encendida, pero ningún jefe tiene correo en su cuenta: sale sin esa copia.");
        if (persona == null) avisos.add("Tu cuenta no tiene correo registrado: pídele al jefe de área que lo capture en Cuentas.");
        if (p.getDesFirma() == null || p.getDesFirma().isBlank()) avisos.add("Tu cuenta no tiene firma: el correo termina sin ella.");
        if (sinCambios) avisos.add("El estatus no cambió desde el envío anterior (avance, nota, tareas y casos manuales).");
        if (!datos.avance().capturado())
            avisos.add("No has capturado el avance de ejecución ni el resumen de actividades: el correo sale sin esas tablas.");
        avisos.addAll(capturas.avisos());
        return new CorreoPreparado(p, datos, correo, List.copyOf(para), List.copyOf(cc), persona, huella, sinCambios, List.copyOf(avisos));
    }

    static void repartir(List<DestinatarioProjection> filas, Direccion persona, List<Direccion> para, List<Direccion> cc) {
        repartir(filas, persona, para, cc, List.of());
    }

    /**
     * Para y CC sin repetidos; los integrantes en copia se agregan a CC si no están ya ni son la persona
     * (cc_con_integrantes de la 4.13) y al final la copia al jefe de área (cc_con_jefe), con la misma regla.
     */
    static void repartir(List<DestinatarioProjection> filas, Direccion persona, List<Direccion> para, List<Direccion> cc,
                         List<Direccion> jefes) {
        Set<String> ya = new HashSet<>();
        for (DestinatarioProjection f : filas) {
            if ("para".equals(f.getCveTipo())) agregar(para, ya, f);
        }
        for (DestinatarioProjection f : filas) {
            if ("cc".equals(f.getCveTipo())) agregar(cc, ya, f);
        }
        if (persona != null) ya.add(persona.correo());
        for (DestinatarioProjection f : filas) {
            if ("integrante".equals(f.getCveTipo())) agregar(cc, ya, f);
        }
        for (Direccion j : jefes) {
            if (!j.correo().isEmpty() && ya.add(j.correo())) cc.add(j);
        }
    }

    private static void agregar(List<Direccion> lista, Set<String> ya, DestinatarioProjection f) {
        Direccion d = new Direccion(f.getNomDestinatario(), f.getRefCorreo());
        if (!d.correo().isEmpty() && ya.add(d.correo())) lista.add(d);
    }

    private Set<String> estadosCerrados() {
        String valor = repositorio.parametro("tfs_estados_cerrados").filter(v -> !v.isBlank()).orElse(ESTADOS_CERRADOS_DEFAULT);
        return Arrays.stream(valor.split(",")).map(s -> s.strip().toLowerCase(Locale.ROOT)).filter(s -> !s.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Huella de lo que captura el operativo: avance, nota, tareas manuales (huella_estatus de la 4.13) y casos manuales. Los casos
     * van al final y solo si hay: así un proyecto sin casos manuales conserva la huella que ya tenía guardada.
     */
    static String huella(ProyectoCorreoProjection p, List<TareaCorreoProjection> tareas, List<CasoCorreoProjection> casos) {
        StringBuilder base = new StringBuilder();
        base.append(p.getRefAvance() == null ? "" : p.getRefAvance()).append('\u0000')
                .append(p.getDesNota() == null ? "" : p.getDesNota().strip()).append('\u0000');
        tareas.stream().filter(t -> !"tfs".equals(t.getCveOrigen())).forEach(t -> base
                .append(nz(t.getDesTarea())).append('\u0001').append(nz(t.getDesEstado())).append('\u0001')
                .append(nz(t.getDesObservacion())).append('\u0002'));
        List<CasoCorreoProjection> manuales = casos.stream().filter(c -> !"tfs".equals(c.getCveOrigen())).toList();
        if (!manuales.isEmpty()) {
            base.append('\u0003');
            manuales.forEach(c -> base.append(nz(c.getNomArea())).append('\u0001').append(n(c.getNumIdentificados())).append('\u0001')
                    .append(n(c.getNumDisenados())).append('\u0002'));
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
