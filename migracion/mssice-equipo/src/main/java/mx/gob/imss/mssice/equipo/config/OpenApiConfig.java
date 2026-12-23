package mx.gob.imss.mssice.equipo.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

	@Value("${server.servlet.context-path:/mssice-equipo}")
	private String contextPath;

	@Bean
	public OpenAPI springOpenAPI() {
		return new OpenAPI()
				.info(new Info().title("SICE - Equipo").description("""
						Tablero del jefe de área: avance por operativo y proyecto, alertas de estatus sin actualizar, hallazgos abiertos del equipo, tendencia semanal y evaluaciones de las pantallas.
						""").version("1.0.0")
						.license(new License().name("Uso interno IMSS").url("https://www.imss.gob.mx")))
				.servers(List.of(new Server().url(contextPath).description("Servidor actual")))
				.addSecurityItem(new SecurityRequirement().addList("bearerAuth"))
				.components(new Components()
					.addSecuritySchemes("bearerAuth", new SecurityScheme()
						.type(SecurityScheme.Type.HTTP)
						.scheme("bearer")
						.bearerFormat("JWT")
						.description("Token JWT emitido por mssice-cuentas (POST /mssice-cuentas/api/v1/auth/login)")
					)
				);
	}
}
