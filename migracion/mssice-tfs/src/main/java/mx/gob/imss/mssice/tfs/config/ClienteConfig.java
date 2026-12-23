package mx.gob.imss.mssice.tfs.config;

import java.net.http.HttpClient;
import java.time.Duration;
import mx.gob.imss.mssice.tfs.tfs.ClienteTfs;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
@EnableSpringDataWebSupport(pageSerializationMode = EnableSpringDataWebSupport.PageSerializationMode.VIA_DTO)
public class ClienteConfig {

    @Bean
    public RestClient restClient() {
        return RestClient.create();
    }

    /**
     * Cliente de TFS. No sigue redirecciones: el header Authorization con el token de la cuenta de servicio
     * viajaría al servidor al que redirija TFS, que puede no estar en la lista de hosts permitidos.
     */
    @Bean
    public ClienteTfs clienteTfs(TfsPropiedades propiedades) {
        Duration espera = Duration.ofMillis(propiedades.timeoutMs());
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(espera)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
        fabrica.setReadTimeout(espera);
        return new ClienteTfs(propiedades, RestClient.builder().requestFactory(fabrica));
    }
}
