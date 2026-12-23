package mx.gob.imss.mssice.envios;

import mx.gob.imss.mssice.envios.config.EnvioPropiedades;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({EnvioPropiedades.class, mx.gob.imss.mssice.envios.config.NfsPropiedades.class})
public class MssiceEnviosApplication {

    public static void main(String[] args) {
        SpringApplication.run(MssiceEnviosApplication.class, args);
    }

}
