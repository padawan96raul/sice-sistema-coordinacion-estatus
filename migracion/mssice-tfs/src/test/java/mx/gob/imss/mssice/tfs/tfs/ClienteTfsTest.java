package mx.gob.imss.mssice.tfs.tfs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import mx.gob.imss.mssice.tfs.config.TfsPropiedades;
import mx.gob.imss.mssice.tfs.importacion.ElementoTfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** El conector contra un TFS simulado: la prueba nunca sale a la red (RN-22). */
class ClienteTfsTest {

    private static final String GUID = "0b1c2d3e-4f50-6172-8394-a5b6c7d8e9f0";
    private static final String CONSULTA = "https://tfs.ejemplo.mx/tfs/Coleccion/Mi%20Proyecto/_queries/query/" + GUID + "/";
    private static final String BASE = "https://tfs.ejemplo.mx/tfs/Coleccion";
    private static final String TOKEN = "token-de-prueba";

    private MockRestServiceServer tfs;
    private ClienteTfs cliente;

    @BeforeEach
    void preparar() {
        RestClient.Builder builder = RestClient.builder();
        tfs = MockRestServiceServer.bindTo(builder).build();
        cliente = new ClienteTfs(new TfsPropiedades(true, TOKEN, "5.0", "tfs.ejemplo.mx, otro.ejemplo.mx", 1000), builder);
    }

    @Test
    void leeLaConsultaGuardadaConLaCuentaDeServicio() {
        String basic = "Basic " + Base64.getEncoder().encodeToString((":" + TOKEN).getBytes(StandardCharsets.UTF_8));
        tfs.expect(requestTo(BASE + "/Mi%20Proyecto/_apis/wit/wiql/" + GUID + "?api-version=5.0"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", basic))
                .andRespond(withSuccess("{\"workItems\":[{\"id\":11},{\"id\":12}]}", MediaType.APPLICATION_JSON));
        tfs.expect(request -> assertThat(request.getURI().toString()).startsWith(BASE + "/_apis/wit/workitems?ids=11,12&fields=")
                        .contains("Microsoft.VSTS.Common.Severity"))
                .andRespond(withSuccess("""
                        {"value":[
                          {"id":11,"fields":{"System.Title":"No guarda (demo)","System.State":"Active","System.WorkItemType":"Bug",
                            "System.AssignedTo":{"displayName":"Luis (demo)","uniqueName":"EJEMPLO\\\\luis.demo"},
                            "System.AreaPath":"Mi Proyecto\\\\Login","Microsoft.VSTS.Common.Severity":"2 - High",
                            "System.CreatedDate":"2026-12-01T15:30:00.123Z"}},
                          {"id":12,"fields":{"System.Title":"Texto cortado (demo)","System.State":"Closed",
                            "System.AssignedTo":"Ana (demo) <EJEMPLO\\\\ana.demo>"}}
                        ]}""", MediaType.APPLICATION_JSON));

        List<ElementoTfs> items = cliente.consultar(CONSULTA);

        tfs.verify();
        assertThat(items).hasSize(2);
        ElementoTfs h = items.get(0);
        assertThat(h.numItem()).isEqualTo(11);
        assertThat(h.asignado()).isEqualTo("Luis (demo)");
        assertThat(h.areaCorta()).isEqualTo("Login");
        assertThat(h.severidad()).isEqualTo("2 - High");
        assertThat(h.creado()).isNotNull();
        assertThat(h.url()).isEqualTo(BASE + "/Mi%20Proyecto/_workitems/edit/11");
        assertThat(items.get(1).asignado()).isEqualTo("Ana (demo)");
    }

    @Test
    void siElProcesoNoTieneSeveridadRepiteSinEsosCampos() {
        tfs.expect(requestTo(BASE + "/Mi%20Proyecto/_apis/wit/wiql/" + GUID + "?api-version=5.0"))
                .andRespond(withSuccess("{\"workItems\":[{\"id\":5}]}", MediaType.APPLICATION_JSON));
        tfs.expect(request -> assertThat(request.getURI().toString()).contains("Severity"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).body("{\"message\":\"campo\"}"));
        tfs.expect(request -> assertThat(request.getURI().toString()).doesNotContain("Severity"))
                .andRespond(withSuccess("{\"value\":[{\"id\":5,\"fields\":{\"System.Title\":\"Uno\"}}]}", MediaType.APPLICATION_JSON));

        assertThat(cliente.consultar(CONSULTA)).extracting(ElementoTfs::numItem).containsExactly(5);
        tfs.verify();
    }

    @Test
    void unServidorQueNoEstaEnLaListaNoRecibeElToken() {
        tfs.expect(ExpectedCount.never(), request -> { });
        assertThatThrownBy(() -> cliente.consultar("https://malicioso.ejemplo.com/tfs/Col/Proy/_queries/query/" + GUID))
                .isInstanceOf(ErrorTfs.class)
                .hasMessageContaining("malicioso.ejemplo.com")
                .extracting("status").isEqualTo(HttpStatus.BAD_REQUEST);
        tfs.verify();
    }

    @Test
    void accesoRechazadoYPaginaWebDanMensajesClaros() {
        tfs.expect(requestTo(BASE + "/Mi%20Proyecto/_apis/wit/wiql/" + GUID + "?api-version=5.0"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        assertThatThrownBy(() -> cliente.consultar(CONSULTA)).isInstanceOf(ErrorTfs.class)
                .hasMessageContaining("rechazó el acceso").extracting("status").isEqualTo(HttpStatus.BAD_GATEWAY);

        tfs.reset();
        tfs.expect(requestTo(BASE + "/Mi%20Proyecto/_apis/wit/wiql/" + GUID + "?api-version=5.0"))
                .andRespond(withSuccess("<html><body>Inicia sesión</body></html>", MediaType.TEXT_HTML));
        assertThatThrownBy(() -> cliente.consultar(CONSULTA)).hasMessageContaining("página web en lugar de datos");
    }

    @Test
    void validaLaFormaDeLaUrl() {
        assertThatThrownBy(() -> UrlTfs.de("ftp://tfs.ejemplo.mx/tfs/Col/Proy")).hasMessageContaining("http:// o https://");
        assertThatThrownBy(() -> UrlTfs.de("https://tfs.ejemplo.mx/tfs/Col/_queries")).hasMessageContaining("colección y el proyecto");
        assertThatThrownBy(() -> UrlTfs.de("https://tfs.ejemplo.mx/tfs/Col/Proy/_queries")).hasMessageContaining("identificador de la consulta");
        assertThatThrownBy(() -> UrlTfs.de("https://usuario:clave@tfs.ejemplo.mx/tfs/Col/Proy/_queries/query/" + GUID))
                .hasMessageContaining("usuario ni contraseña");

        UrlTfs u = UrlTfs.de("http://tfs.ejemplo.mx:8080/tfs/Coleccion/Mi%20Proyecto/_queries/query/" + GUID + "/");
        assertThat(u.coleccion()).isEqualTo("http://tfs.ejemplo.mx:8080/tfs/Coleccion");
        assertThat(u.proyecto()).isEqualTo("Mi Proyecto");
        assertThat(u.guid()).isEqualTo(GUID);
        // Sin el prefijo /tfs (Azure DevOps Server nuevo) y con el GUID en la query string.
        UrlTfs v = UrlTfs.de("https://tfs.ejemplo.mx/Coleccion/Proy/_queries?id=" + GUID);
        assertThat(v.coleccion()).isEqualTo("https://tfs.ejemplo.mx/Coleccion");
        assertThat(v.guid()).isEqualTo(GUID);
    }

    @Test
    void elTokenNoApareceEnElTextoDeLasPropiedades() {
        assertThat(new TfsPropiedades(true, TOKEN, "5.0", "tfs.ejemplo.mx", 10).toString()).doesNotContain(TOKEN);
    }
}
