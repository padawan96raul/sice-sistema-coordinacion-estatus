package mx.gob.imss.mssice.tfs;

import mx.gob.imss.mssice.tfs.config.TfsPropiedades;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({TfsPropiedades.class, mx.gob.imss.mssice.tfs.config.NfsPropiedades.class})
public class MssiceTfsApplication {

    public static void main(String[] args) {
        SpringApplication.run(MssiceTfsApplication.class, args);
    }

}
