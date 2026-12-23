package mx.gob.imss.mssice.tfs.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * La sincronización automática con TFS solo existe con PROGRAMADOR_HABILITADO=true. Apagada, los datos de TFS se
 * actualizan cuando una persona pulsa «Sincronizar» o carga un archivo en el portal.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "app.programador", name = "habilitado", havingValue = "true")
public class ProgramadorConfig {
}
