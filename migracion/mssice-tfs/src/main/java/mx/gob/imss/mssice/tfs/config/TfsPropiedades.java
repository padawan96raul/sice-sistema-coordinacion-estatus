package mx.gob.imss.mssice.tfs.config;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Conexion con TFS (app.tfs del application.yaml). Todo llega del ambiente, sin valores por omision.
 *
 * @param habilitado      false donde el pod no llega a TFS: sincronizar responde 503.
 * @param token           PAT de la cuenta de servicio. Credencial: solo del Secret, nunca se loguea.
 * @param apiVersion      version de la API REST de work items ([POR DEFINIR], DU-07).
 * @param hostsPermitidos hosts separados por coma a los que se puede mandar el token.
 * @param timeoutMs       espera maxima de cada llamada.
 */
@ConfigurationProperties("app.tfs")
public record TfsPropiedades(boolean habilitado, String token, String apiVersion, String hostsPermitidos, int timeoutMs) {

    public Set<String> hosts() {
        if (hostsPermitidos == null) return Set.of();
        return Arrays.stream(hostsPermitidos.split(","))
                .map(h -> h.trim().toLowerCase(Locale.ROOT))
                .filter(h -> !h.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Sin el token en el texto: un toString por omision lo mandaria a cualquier log. */
    @Override
    public String toString() {
        return "TfsPropiedades[habilitado=" + habilitado + ", apiVersion=" + apiVersion + ", hosts=" + hosts() + "]";
    }
}
