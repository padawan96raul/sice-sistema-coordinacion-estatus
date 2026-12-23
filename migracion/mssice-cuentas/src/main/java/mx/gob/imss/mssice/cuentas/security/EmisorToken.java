package mx.gob.imss.mssice.cuentas.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import mx.gob.imss.mssice.cuentas.dto.TokenDto;
import mx.gob.imss.mssice.cuentas.projection.CuentaProjection;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

/**
 * Firma los tokens de SICE: HS256 con el secreto compartido por todos los micros (JWT_SECRET).
 * Claims: sub (usuario de red), jti, type (access o refresh), primer_acceso (true solo con contrasena temporal en modo local; antes: no hay
 * contrasena propia que cambiar), roles (solo el access) y datos para el encabezado del portal.
 */
@Component
public class EmisorToken {

    public static final String TIPO = "type";
    public static final String ACCESS = "access";
    public static final String REFRESH = "refresh";

    private final JwtEncoder encoder;
    private final String emisor;
    private final Duration vigenciaAccess;
    private final Duration vigenciaRefresh;

    public EmisorToken(
            @Value("${app.seguridad.jwt.secret}") String secreto,
            @Value("${app.seguridad.jwt.issuer}") String emisor,
            @Value("${app.seguridad.jwt.minutos-acceso}") long minutosAcceso,
            @Value("${app.seguridad.jwt.minutos-refresh}") long minutosRefresh) {
        byte[] bytes = secreto.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) throw new IllegalStateException("JWT_SECRET debe tener al menos 32 caracteres (HS256).");
        if (minutosAcceso < 1 || minutosRefresh <= minutosAcceso)
            throw new IllegalStateException("JWT_MINUTOS_REFRESH debe ser mayor que JWT_MINUTOS_ACCESO, y este al menos 1.");
        SecretKey clave = new SecretKeySpec(bytes, "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(clave));
        this.emisor = emisor;
        this.vigenciaAccess = Duration.ofMinutes(minutosAcceso);
        this.vigenciaRefresh = Duration.ofMinutes(minutosRefresh);
    }

    public TokenDto emitirPar(CuentaProjection cuenta) {
        return emitirPar(cuenta, false);
    }

    /**
     * @param primerAcceso la contrasena es temporal (modo local): el access sale SIN roles, asi que ningun micro deja
     *                     hacer nada con el salvo cambiar la contrasena (/v1/auth/contrasena solo pide estar autenticado).
     */
    public TokenDto emitirPar(CuentaProjection cuenta, boolean primerAcceso) {
        Instant ahora = Instant.now();
        return TokenDto.builder()
                .accessToken(firmar(cuenta, ACCESS, ahora, vigenciaAccess, primerAcceso))
                .refreshToken(firmar(cuenta, REFRESH, ahora, vigenciaRefresh, primerAcceso))
                .tokenType("Bearer")
                .expiresIn(vigenciaAccess.toSeconds())
                .primerAcceso(primerAcceso)
                .build();
    }

    private String firmar(CuentaProjection cuenta, String tipo, Instant ahora, Duration vigencia, boolean primerAcceso) {
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(emisor)
                .subject(cuenta.getCveCuenta())
                .id(UUID.randomUUID().toString())
                .issuedAt(ahora)
                .expiresAt(ahora.plus(vigencia))
                .claim(TIPO, tipo)
                .claim("primer_acceso", primerAcceso);
        // El refresh no lleva roles: si alguien lo presenta como access, ningun @PreAuthorize lo deja pasar.
        if (ACCESS.equals(tipo) && !primerAcceso) {
            Map<String, Object> datos = new LinkedHashMap<>();
            datos.put("usuario", cuenta.getCveCuenta());
            datos.put("nombreCompleto", cuenta.getNomCuenta());
            datos.put("cveRol", cuenta.getCveRol());
            datos.put("desRol", cuenta.getDesRol());
            claims.claim("roles", List.of("ROLE_" + cuenta.getCveRol().toUpperCase()))
                    .claim("datos", datos);
        }
        JwsHeader cabecera = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(cabecera, claims.build())).getTokenValue();
    }
}
