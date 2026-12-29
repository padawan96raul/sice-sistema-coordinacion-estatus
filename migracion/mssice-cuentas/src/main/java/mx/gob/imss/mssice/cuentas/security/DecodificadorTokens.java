package mx.gob.imss.mssice.cuentas.security;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

/**
 * Dos decodificadores con la misma llave: uno solo acepta access (las peticiones normales) y otro solo
 * refresh (POST /v1/auth/refresh). Los dos rechazan un jti revocado. El access además rechaza el token de
 * una cuenta dada de baja ({@link CuentaVigente}); el refresh no lo necesita porque al renovar se relee la cuenta.
 */
@Component
public class DecodificadorTokens {

    private final JwtDecoder access;
    private final JwtDecoder refresh;

    public DecodificadorTokens(
            @Value("${app.seguridad.jwt.secret}") String secreto,
            @Value("${app.seguridad.jwt.issuer}") String emisor,
            ListaNegraTokens listaNegra,
            ObjectProvider<JdbcTemplate> jdbc) {
        this.access = crear(secreto, emisor, EmisorToken.ACCESS, listaNegra, new CuentaVigente(jdbc, Clock.systemUTC()));
        this.refresh = crear(secreto, emisor, EmisorToken.REFRESH, listaNegra, jwt -> OAuth2TokenValidatorResult.success());
    }

    public JwtDecoder access() {
        return access;
    }

    public JwtDecoder refresh() {
        return refresh;
    }

    private static JwtDecoder crear(String secreto, String emisor, String tipo, ListaNegraTokens listaNegra, OAuth2TokenValidator<Jwt> extra) {
        SecretKeySpec clave = new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(clave).macAlgorithm(MacAlgorithm.HS256).build();
        OAuth2TokenValidator<Jwt> noRevocado = jwt -> listaNegra.estaRevocado(jwt.getId())
                ? OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Token revocado.", null))
                : OAuth2TokenValidatorResult.success();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(emisor),
                new JwtClaimValidator<String>(EmisorToken.TIPO, tipo::equals),
                noRevocado,
                extra));
        return decoder;
    }
}
