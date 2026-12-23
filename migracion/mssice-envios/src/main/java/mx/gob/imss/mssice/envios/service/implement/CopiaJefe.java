package mx.gob.imss.mssice.envios.service.implement;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import mx.gob.imss.mssice.envios.correo.Direccion;
import mx.gob.imss.mssice.envios.exception.IntentionalException;
import mx.gob.imss.mssice.envios.repository.CorreoRepository;
import org.springframework.http.HttpStatus;

/**
 * Copia de cada estatus al jefe de área (cc_con_jefe de la 4.13). En la 4.13 cada PC tenía su «Correo de mi jefe de área»; aquí es
 * una configuración del equipo que guarda el jefe (decisión del 22/12/2026) en sicep_parametro:
 * <ul>
 *   <li>{@code copia_jefe_activa}: «1» o «0». Sin fila, encendida: así lo pidió el responsable.</li>
 *   <li>{@code copia_jefe_para}: correos separados por coma. Vacío o sin fila: los jefes vigentes con correo en su cuenta.</li>
 * </ul>
 */
final class CopiaJefe {

    static final String ACTIVA = "copia_jefe_activa";
    static final String PARA = "copia_jefe_para";
    static final int MAX_DESTINATARIOS = 20;
    private static final String PATRON = "^[a-z0-9._%+'-]+@[a-z0-9.-]+\\.[a-z]{2,}$";

    /** Lo guardado. {@code para} null = los jefes con correo. */
    record Config(boolean activa, String para) {
    }

    private CopiaJefe() {
    }

    static Config leer(CorreoRepository repositorio) {
        boolean activa = repositorio.parametro(ACTIVA).map(v -> !"0".equals(v.strip())).orElse(true);
        String para = repositorio.parametro(PARA).filter(v -> !v.isBlank()).orElse(null);
        return new Config(activa, para);
    }

    /** A quién va la copia, sin mirar si está encendida. */
    static List<Direccion> destinatarios(CorreoRepository repositorio, Config cfg) {
        if (cfg.para() != null)
            return Arrays.stream(cfg.para().split("[,;\\s]+")).filter(c -> c.contains("@")).map(c -> new Direccion(null, c)).toList();
        return repositorio.correosJefes().stream().map(f -> new Direccion(f.getNomDestinatario(), f.getRefCorreo())).toList();
    }

    /**
     * Correos separados por coma, punto y coma o espacio → «a@x, b@y» en minúsculas y sin repetidos; vacío → null. Un dominio fuera
     * de ENVIO_DOMINIOS_PERMITIDOS sí se guarda (la lista cambia por ambiente); la consulta lo avisa y el envío lo detiene.
     */
    static String normalizar(String texto) throws IntentionalException {
        if (texto == null || texto.isBlank()) return null;
        List<String> correos = Arrays.stream(texto.split("[,;\\s]+")).map(String::strip).filter(c -> !c.isEmpty())
                .map(c -> c.toLowerCase(Locale.ROOT)).distinct().toList();
        List<String> malos = correos.stream().filter(c -> !c.matches(PATRON)).toList();
        if (!malos.isEmpty())
            throw new IntentionalException("No son correos válidos: " + String.join(", ", malos) + ".", HttpStatus.BAD_REQUEST, "CORREO_INVALIDO");
        if (correos.size() > MAX_DESTINATARIOS)
            throw new IntentionalException("La copia va a " + MAX_DESTINATARIOS + " destinatarios como máximo.", HttpStatus.BAD_REQUEST,
                    "DEMASIADOS_DESTINATARIOS");
        return String.join(", ", correos);
    }
}
