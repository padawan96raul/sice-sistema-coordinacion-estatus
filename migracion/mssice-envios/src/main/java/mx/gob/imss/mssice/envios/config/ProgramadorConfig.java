package mx.gob.imss.mssice.envios.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * El programador de envíos solo existe con PROGRAMADOR_HABILITADO=true. Apagado, ningún correo sale sin que una persona
 * lo pida desde el portal.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "app.programador", name = "habilitado", havingValue = "true")
public class ProgramadorConfig {
}
