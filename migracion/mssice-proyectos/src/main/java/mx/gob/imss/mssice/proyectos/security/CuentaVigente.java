package mx.gob.imss.mssice.proyectos.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rechaza el token de una cuenta dada de baja (o que ya no existe), aunque su firma y su vigencia sigan
 * siendo buenas: así una baja cierra la sesión en todos los micros en a lo más {@link #RECUERDO}, en vez
 * de esperar a que venza el access (15 minutos). Solo se recuerda el «vigente», por usuario y ese tiempo,
 * para no consultar la base en cada petición; el «no vigente» no se recuerda, así una cuenta reactivada
 * entra al momento.
 *
 * <p>Falla cerrado: si no hay base o la consulta truena, el token no pasa (401) y se loguea la causa.
 * Copia idéntica en los cinco micros, cambiando solo el paquete.
 */
public class CuentaVigente implements OAuth2TokenValidator<Jwt> {

    private static final Logger LOG = LoggerFactory.getLogger(CuentaVigente.class);
    static final Duration RECUERDO = Duration.ofSeconds(30);
    private static final int MAXIMO_RECORDADOS = 2_000;
    private static final String CONSULTA =
            "SELECT EXISTS (SELECT 1 FROM sicet_cuenta WHERE cve_cuenta = ? AND stp_baja IS NULL)";
    private static final OAuth2Error DE_BAJA =
            new OAuth2Error("invalid_token", "La cuenta ya no está vigente en SICE.", null);

    private record Recuerdo(Instant hasta) {
    }

    private final ObjectProvider<JdbcTemplate> jdbc;
    private final Clock reloj;
    private final Map<String, Recuerdo> recordados = new ConcurrentHashMap<>();

    public CuentaVigente(ObjectProvider<JdbcTemplate> jdbc, Clock reloj) {
        this.jdbc = jdbc;
        this.reloj = reloj;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        String usuario = token.getSubject();
        if (usuario == null || usuario.isBlank()) return OAuth2TokenValidatorResult.failure(DE_BAJA);
        Instant ahora = reloj.instant();
        Recuerdo r = recordados.get(usuario);
        if (r != null && ahora.isBefore(r.hasta())) return OAuth2TokenValidatorResult.success();
        Boolean vigente;
        try {
            vigente = jdbc.getObject().queryForObject(CONSULTA, Boolean.class, usuario);
        } catch (RuntimeException e) {
            LOG.error("No se pudo comprobar si la cuenta del token sigue vigente; se rechaza: {}", e.getMessage());
            return OAuth2TokenValidatorResult.failure(DE_BAJA);
        }
        if (!Boolean.TRUE.equals(vigente)) {
            recordados.remove(usuario);
            return OAuth2TokenValidatorResult.failure(DE_BAJA);
        }
        if (recordados.size() >= MAXIMO_RECORDADOS) recordados.clear();
        recordados.put(usuario, new Recuerdo(ahora.plus(RECUERDO)));
        return OAuth2TokenValidatorResult.success();
    }
}
