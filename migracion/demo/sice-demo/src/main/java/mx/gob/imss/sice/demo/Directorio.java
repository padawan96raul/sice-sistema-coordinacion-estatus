package mx.gob.imss.sice.demo;

import com.unboundid.ldap.listener.InMemoryDirectoryServer;
import com.unboundid.ldap.listener.InMemoryDirectoryServerConfig;
import com.unboundid.ldap.listener.InMemoryListenerConfig;
import com.unboundid.ldap.sdk.Entry;
import com.unboundid.ldap.sdk.LDAPException;
import java.net.InetAddress;
import java.util.List;

/**
 * Directorio de prueba en memoria que hace las veces del Directorio Activo: solo las personas «(demo)» y una sola clave para
 * todas, generada en cada arranque (se muestra en la ventana; no se guarda en ningún archivo). En la PC escucha en 127.0.0.1; en Compose,
 * dentro de la red de los contenedores.
 */
final class Directorio implements AutoCloseable {

    static final String BASE = "dc=ejemplo,dc=mx";
    static final String PRINCIPAL = "uid={usuario},ou=personas," + BASE;
    private final InMemoryDirectoryServer servidor;

    private Directorio(InMemoryDirectoryServer servidor) {
        this.servidor = servidor;
    }

    static Directorio arrancar(InetAddress direccion, int puerto, List<String> usuarios, String clave) throws LDAPException, com.unboundid.ldif.LDIFException, java.net.UnknownHostException {
        InMemoryDirectoryServerConfig config = new InMemoryDirectoryServerConfig(BASE);
        config.setListenerConfigs(InMemoryListenerConfig.createLDAPConfig("demo", direccion, puerto, null));
        config.setSchema(null);
        InMemoryDirectoryServer s = new InMemoryDirectoryServer(config);
        s.add(new Entry("dn: " + BASE, "objectClass: domain", "dc: ejemplo"));
        s.add(new Entry("dn: ou=personas," + BASE, "objectClass: organizationalUnit", "ou: personas"));
        for (String u : usuarios)
            s.add(new Entry("dn: uid=" + u + ",ou=personas," + BASE, "objectClass: inetOrgPerson", "uid: " + u, "cn: " + u, "sn: Demo",
                    "userPassword: " + clave));
        s.startListening();
        return new Directorio(s);
    }

    @Override
    public void close() {
        servidor.shutDown(true);
    }
}
