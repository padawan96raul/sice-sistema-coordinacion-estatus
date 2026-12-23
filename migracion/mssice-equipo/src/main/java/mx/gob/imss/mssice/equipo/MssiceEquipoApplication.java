package mx.gob.imss.mssice.equipo;

import mx.gob.imss.mssice.equipo.config.EnvioPropiedades;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(EnvioPropiedades.class)
public class MssiceEquipoApplication {

    public static void main(String[] args) {
        SpringApplication.run(MssiceEquipoApplication.class, args);
    }

}
