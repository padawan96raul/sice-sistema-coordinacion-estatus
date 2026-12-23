package mx.gob.imss.mssice.cuentas.directorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.unboundid.ldap.listener.InMemoryDirectoryServer;
import com.unboundid.ldap.listener.InMemoryDirectoryServerConfig;
import com.unboundid.ldap.listener.InMemoryListenerConfig;
import mx.gob.imss.mssice.cuentas.exception.IntentionalException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** El bind LDAP real contra un directorio en memoria con una persona ficticia. */
class DirectorioActivoLdapTest {

    private static final String PRINCIPAL = "uid={usuario},ou=personas,dc=ejemplo,dc=mx";
    private static InMemoryDirectoryServer servidor;
    private static DirectorioActivoLdap directorio;

    @BeforeAll
    static void levantar() throws Exception {
        InMemoryDirectoryServerConfig config = new InMemoryDirectoryServerConfig("dc=ejemplo,dc=mx");
        config.setListenerConfigs(InMemoryListenerConfig.createLDAPConfig("prueba", 0));
        config.setSchema(null);
        servidor = new InMemoryDirectoryServer(config);
        servidor.add("dn: dc=ejemplo,dc=mx", "objectClass: domain", "dc: ejemplo");
        servidor.add("dn: ou=personas,dc=ejemplo,dc=mx", "objectClass: organizationalUnit", "ou: personas");
        servidor.add("dn: uid=ana.demo,ou=personas,dc=ejemplo,dc=mx", "objectClass: inetOrgPerson",
                "uid: ana.demo", "cn: Ana (demo)", "sn: Demo", "userPassword: clave-de-prueba-demo");
        servidor.startListening();
        directorio = new DirectorioActivoLdap("ldap://127.0.0.1:" + servidor.getListenPort(), PRINCIPAL, false, 2000);
    }

    @AfterAll
    static void detener() {
        servidor.shutDown(true);
    }

    @Test
    void conLaContrasenaCorrectaEsValido() throws Exception {
        assertThat(directorio.autenticar("ana.demo", "clave-de-prueba-demo")).isEqualTo(ResultadoDirectorio.VALIDO);
    }

    @Test
    void conOtraContrasenaEsInvalido() throws Exception {
        assertThat(directorio.autenticar("ana.demo", "otra")).isEqualTo(ResultadoDirectorio.INVALIDO);
    }

    @Test
    void conContrasenaVaciaNoHaceBindAnonimo() throws Exception {
        assertThat(directorio.autenticar("ana.demo", "")).isEqualTo(ResultadoDirectorio.INVALIDO);
    }

    @Test
    void siElDirectorioNoRespondeEs503() {
        DirectorioActivoLdap caido = new DirectorioActivoLdap("ldap://127.0.0.1:1", PRINCIPAL, false, 1000);
        assertThatThrownBy(() -> caido.autenticar("ana.demo", "clave-de-prueba-demo"))
                .isInstanceOf(IntentionalException.class)
                .extracting(e -> ((IntentionalException) e).getStatus().value()).isEqualTo(503);
    }

    @Test
    void exigeLdapsCuandoSePideTls() {
        assertThatThrownBy(() -> new DirectorioActivoLdap("ldap://ad.ejemplo.mx", PRINCIPAL, true, 1000))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void reconoceLosCodigosDeRechazoDelDirectorioActivo() {
        assertThat(DirectorioActivoLdap.clasificar("[LDAP: error code 49 - 80090308: LdapErr: DSID-0C09042F, comment: AcceptSecurityContext error, data 775, v2580"))
                .isEqualTo(ResultadoDirectorio.BLOQUEADO);
        assertThat(DirectorioActivoLdap.clasificar("... data 532, v2580")).isEqualTo(ResultadoDirectorio.CONTRASENA_VENCIDA);
        assertThat(DirectorioActivoLdap.clasificar("... data 773, v2580")).isEqualTo(ResultadoDirectorio.CONTRASENA_VENCIDA);
        assertThat(DirectorioActivoLdap.clasificar("... data 52e, v2580")).isEqualTo(ResultadoDirectorio.INVALIDO);
        assertThat(DirectorioActivoLdap.clasificar("... data 533, v2580")).isEqualTo(ResultadoDirectorio.INVALIDO);
    }
}
