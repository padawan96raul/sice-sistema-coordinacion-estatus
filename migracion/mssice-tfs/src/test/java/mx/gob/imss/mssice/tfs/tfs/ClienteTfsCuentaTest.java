package mx.gob.imss.mssice.tfs.tfs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.BasicAuthenticator;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import mx.gob.imss.mssice.tfs.config.TfsPropiedades;
import mx.gob.imss.mssice.tfs.importacion.ElementoTfs;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/**
 * El conector con la cuenta del Instituto contra un TFS simulado en 127.0.0.1 que pide Basic (RN-22: nunca sale a la red).
 * NTLM y Negotiate los resuelve el mismo HttpURLConnection; aquí se prueba lo que es de SICE: a quién y cuántas veces se da
 * la contraseña y qué pasa cuando TFS la rechaza.
 */
class ClienteTfsCuentaTest {

    private static final String GUID = "0b1c2d3e-4f50-6172-8394-a5b6c7d8e9f0";
    private HttpServer tfs;
    private final AtomicInteger llamadas = new AtomicInteger();
    private String base;

    @BeforeEach
    void levantar() throws Exception {
        tfs = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        HttpContext ctx = tfs.createContext("/tfs/Coleccion", ex -> {
            String ruta = ex.getRequestURI().getPath();
            String cuerpo;
            if (ruta.contains("/_apis/wit/wiql/")) {
                cuerpo = "{\"workItems\":[{\"id\":21}]}";
            } else if (ruta.endsWith("/_apis/wit/workitems")) {
                cuerpo = "{\"value\":[{\"id\":21,\"fields\":{\"System.Title\":\"No guarda (demo)\",\"System.State\":\"Active\","
                        + "\"System.WorkItemType\":\"Bug\"}}]}";
            } else if (ruta.endsWith("/redirige")) {
                ex.getResponseHeaders().add("Location", "http://otro.ejemplo.mx/");
                ex.sendResponseHeaders(302, -1);
                ex.close();
                return;
            } else {
                ex.sendResponseHeaders(404, -1);
                ex.close();
                return;
            }
            byte[] b = cuerpo.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        ctx.setAuthenticator(new BasicAuthenticator("TFS demo") {
            @Override
            public Result authenticate(com.sun.net.httpserver.HttpExchange ex) {
                llamadas.incrementAndGet();
                return super.authenticate(ex);
            }

            @Override
            public boolean checkCredentials(String usuario, String password) {
                return "EJEMPLO\\ana.demo".equals(usuario) && "Demo-1234".equals(password);
            }
        });
        tfs.start();
        base = "http://127.0.0.1:" + tfs.getAddress().getPort() + "/tfs/Coleccion";
    }

    @AfterEach
    void bajar() {
        tfs.stop(0);
    }

    private ClienteTfs cliente(String token) {
        return new ClienteTfs(new TfsPropiedades(true, token, "5.0", "127.0.0.1", 3000), RestClient.builder());
    }

    private String consulta() {
        return base + "/Mi%20Proyecto/_queries/query/" + GUID + "/";
    }

    @Test
    void leeLaConsultaConLaCuentaDeLaPersona() {
        List<ElementoTfs> items = cliente("").consultar(consulta(), new CredencialTfs("EJEMPLO\\ana.demo", "Demo-1234"));
        assertThat(items).extracting(ElementoTfs::numItem).containsExactly(21);
        assertThat(items.get(0).titulo()).isEqualTo("No guarda (demo)");
    }

    @Test
    void unaContrasenaVencidaDiceQueSeActualiceYNoInsisteSinFin() {
        assertThatThrownBy(() -> cliente("").consultar(consulta(), new CredencialTfs("EJEMPLO\\ana.demo", "La-del-mes-pasado")))
                .isInstanceOf(ErrorTfs.class)
                .hasMessageContaining("Mi conexión")
                .extracting("errorCode").isEqualTo(ClienteTfs.RECHAZADA);
        // Primera petición sin credencial y a lo más tres intentos con ella.
        assertThat(llamadas.get()).isBetween(2, 4);
    }

    @Test
    void sinCuentaNiTokenPideCapturarLaContrasena() {
        assertThatThrownBy(() -> cliente("").consultar(consulta(), null))
                .isInstanceOf(ErrorTfs.class)
                .extracting("errorCode").isEqualTo("CONEXION_INSTITUCIONAL_REQUERIDA");
        assertThat(llamadas.get()).isZero();
    }

    @Test
    void laContrasenaSoloSeDaAlServidorDeLaConsulta() {
        AutenticadorTfs a = new AutenticadorTfs("tfs.ejemplo.mx", new CredencialTfs("ana.demo", "x"));
        assertThat(a.requestPasswordAuthenticationInstance("otro.ejemplo.mx", null, 443, "https", "", "basic", null,
                java.net.Authenticator.RequestorType.SERVER)).isNull();
        assertThat(a.requestPasswordAuthenticationInstance("tfs.ejemplo.mx", null, 443, "https", "", "basic", null,
                java.net.Authenticator.RequestorType.PROXY)).isNull();
        assertThat(a.requestPasswordAuthenticationInstance("TFS.ejemplo.mx", null, 443, "https", "", "basic", null,
                java.net.Authenticator.RequestorType.SERVER)).isNotNull();
    }

    @Test
    void noSigueRedirecciones() {
        ClienteTfs c = cliente("");
        assertThatThrownBy(() -> c.getComo(base + "/redirige", "127.0.0.1", new CredencialTfs("EJEMPLO\\ana.demo", "Demo-1234")))
                .isInstanceOf(ErrorTfs.class).hasMessageContaining("302");
    }
}
