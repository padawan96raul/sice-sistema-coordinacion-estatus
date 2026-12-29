package mx.gob.imss.mssice.proyectos.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import mx.gob.imss.mssice.proyectos.dto.ResponseServiceDto;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs/**",
                                "/docs/**",
                                // Las probes de OpenShift (liveness y readiness) cuelgan de /actuator/health.
                                "/actuator/health/**",
                                "/actuator/info")
                        .permitAll()
                        // metrics tambien esta expuesto (management.endpoints.web.exposure) y no debe ser publico.
                        .requestMatchers("/actuator/**").authenticated()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(convertidorDeRoles()))
                        .authenticationEntryPoint(customAuthenticationEntryPoint())
                        .accessDeniedHandler(customAccessDeniedHandler()))
                .exceptionHandling(manejo -> manejo.accessDeniedHandler(customAccessDeniedHandler()));

        return http.build();
    }

    /** Valida los tokens que firma mssice-cuentas (HS256 con el secreto compartido y el mismo emisor). */
    @Bean
    public JwtDecoder jwtDecoder(
            @Value("${app.seguridad.jwt.secret}") String secreto,
            @Value("${app.seguridad.jwt.issuer}") String emisor,
            ObjectProvider<JdbcTemplate> jdbc) {
        SecretKeySpec clave = new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(clave).macAlgorithm(MacAlgorithm.HS256).build();
        // Solo access: el refresh que emite mssice-cuentas (type=refresh) no debe servir para llamar a la API.
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(emisor),
                new JwtClaimValidator<String>("type", "access"::equals),
                // Una cuenta dada de baja pierde la sesión aquí también, sin esperar a que venza el access.
                new CuentaVigente(jdbc, Clock.systemUTC())));
        return decoder;
    }

    /** Los roles viajan en el claim "roles" ya con el prefijo ROLE_. */
    private JwtAuthenticationConverter convertidorDeRoles() {
        JwtGrantedAuthoritiesConverter autoridades = new JwtGrantedAuthoritiesConverter();
        autoridades.setAuthoritiesClaimName("roles");
        autoridades.setAuthorityPrefix("");
        JwtAuthenticationConverter convertidor = new JwtAuthenticationConverter();
        convertidor.setJwtGrantedAuthoritiesConverter(autoridades);
        return convertidor;
    }

    @Bean
    public AuthenticationEntryPoint customAuthenticationEntryPoint() {
        return (request, response, authException) ->
                escribir(response, HttpServletResponse.SC_UNAUTHORIZED, "El token ha expirado o es inválido.");
    }

    @Bean
    public AccessDeniedHandler customAccessDeniedHandler() {
        return (request, response, accessDeniedException) ->
                escribir(response, HttpServletResponse.SC_FORBIDDEN, "No tienes permiso para realizar esta acción.");
    }

    private void escribir(HttpServletResponse response, int codigo, String mensaje) throws IOException {
        response.setStatus(codigo);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        ResponseServiceDto responseDto = ResponseServiceDto.builder()
                .businessMessage(mensaje)
                .data(null)
                .success(false)
                .code(codigo)
                .errorCode(codigo == 401 ? "UNAUTHENTICATED" : "ACCESS_DENIED")
                .build();

        response.getWriter().write(new ObjectMapper().writeValueAsString(responseDto));
    }
}
