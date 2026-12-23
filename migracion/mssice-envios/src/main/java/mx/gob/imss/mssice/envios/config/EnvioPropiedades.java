package mx.gob.imss.mssice.envios.config;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Canal de correo (app.envio). Todas llegan de variables de ambiente sin valor por omisión.
 * {@code smtpUsuario} y {@code smtpPassword} son credenciales de la cuenta de servicio: van en el Secret de OpenShift.
 */
@ConfigurationProperties(prefix = "app.envio")
public record EnvioPropiedades(
        boolean smtpHabilitado,
        String smtpHost,
        int smtpPuerto,
        String smtpUsuario,
        String smtpPassword,
        boolean smtpStarttls,
        int timeoutMs,
        String remitente,
        String dominiosPermitidos) {

    /** Dominios en minúsculas, sin espacios ni vacíos. */
    public Set<String> dominios() {
        if (dominiosPermitidos == null) return Set.of();
        return Arrays.stream(dominiosPermitidos.split(","))
                .map(d -> d.trim().toLowerCase(Locale.ROOT))
                .filter(d -> !d.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Sin la contraseña: este registro puede terminar en una bitácora. */
    @Override
    public String toString() {
        return "EnvioPropiedades[smtpHabilitado=" + smtpHabilitado + ", smtpHost=" + smtpHost + ", smtpPuerto=" + smtpPuerto
                + ", smtpUsuario=" + (smtpUsuario == null || smtpUsuario.isBlank() ? "(sin usuario)" : "(definido)")
                + ", smtpStarttls=" + smtpStarttls + ", timeoutMs=" + timeoutMs + ", remitente=" + remitente
                + ", dominiosPermitidos=" + dominiosPermitidos + "]";
    }
}
