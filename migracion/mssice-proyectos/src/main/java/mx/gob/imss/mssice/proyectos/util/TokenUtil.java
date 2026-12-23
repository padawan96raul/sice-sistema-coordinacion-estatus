package mx.gob.imss.mssice.proyectos.util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
public class TokenUtil {

    public static Jwt obtenerTokenActual() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Jwt) {
            return (Jwt) authentication.getPrincipal();
        }
        return null;
    }

    public static String obtenerClaimDelToken(String claimName) {
        Jwt token = obtenerTokenActual();
        if (token != null) {
            Object claim = token.getClaims().get(claimName);
            return claim != null ? claim.toString() : null;
        }
        log.warn("Token no disponible en el contexto");
        return null;
    }

    /** Roles del claim {@code roles} que emite mssice-cuentas (ej. ROLE_OAD). */
    public static List<String> obtenerRoles() {
        Jwt token = obtenerTokenActual();
        if (token != null && token.getClaims().get("roles") instanceof List<?> roles) {
            return roles.stream().map(String::valueOf).toList();
        }
        return List.of();
    }

    public static String obtenerUsuarioDelToken() {
        Jwt token = obtenerTokenActual();
        if (token != null) {
            return token.getSubject();
        }
        return null;
    }

}
