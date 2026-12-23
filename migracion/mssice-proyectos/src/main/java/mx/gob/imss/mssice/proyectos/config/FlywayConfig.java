package mx.gob.imss.mssice.proyectos.config;

import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Que hace Flyway al arrancar, segun el ambiente (FLYWAY_MODO):
 * <ul>
 *   <li>{@code migrar}: aplica las migraciones pendientes. Para DS y para la base local.</li>
 *   <li>{@code validar}: no cambia la base; si le falta o le sobra una migracion, o una aplicada
 *       cambio, el servicio no arranca. Para QA y PR, donde el DBA aplica los scripts.</li>
 *   <li>{@code apagado}: no toca la base.</li>
 * </ul>
 * Cualquier otro valor detiene el arranque: un error de dedo no debe migrar produccion.
 */
@Configuration
public class FlywayConfig {

    @Bean
    public FlywayMigrationStrategy estrategiaFlyway(@Value("${app.flyway.modo}") String modo) {
        return switch (modo.trim().toLowerCase()) {
            case "migrar" -> Flyway::migrate;
            case "validar" -> Flyway::validate;
            case "apagado" -> flyway -> { };
            default -> throw new IllegalStateException(
                    "FLYWAY_MODO debe ser migrar, validar o apagado; llego: " + modo);
        };
    }
}
