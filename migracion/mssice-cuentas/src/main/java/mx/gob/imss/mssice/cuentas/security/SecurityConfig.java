package mx.gob.imss.mssice.cuentas.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import mx.gob.imss.mssice.cuentas.dto.ResponseServiceDto;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.io.IOException;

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
                        // Entrar y renovar no llevan access token; el refresh se valida en AuthServiceImpl.
                        .requestMatchers(HttpMethod.POST, "/v1/auth/login", "/v1/auth/refresh", "/v1/auth/registro").permitAll()
                        // Para que la pantalla de inicio sepa si mostrar «Crear cuenta» (modo local).
                        .requestMatchers(HttpMethod.GET, "/v1/auth/modo").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(convertidorDeRoles()))
                        .authenticationEntryPoint(customAuthenticationEntryPoint())
                        .accessDeniedHandler(customAccessDeniedHandler()))
                .exceptionHandling(manejo -> manejo.accessDeniedHandler(customAccessDeniedHandler()));

        return http.build();
    }

    /** Solo acepta access tokens vigentes y no revocados que firmo este mismo micro. */
    @Bean
    public JwtDecoder jwtDecoder(DecodificadorTokens decodificadores) {
        return decodificadores.access();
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
