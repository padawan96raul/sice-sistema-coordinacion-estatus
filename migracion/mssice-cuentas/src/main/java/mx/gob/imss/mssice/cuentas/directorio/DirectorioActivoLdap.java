package mx.gob.imss.mssice.cuentas.directorio;

import java.util.Hashtable;
import javax.naming.AuthenticationException;
import javax.naming.Context;
import javax.naming.NamingException;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.cuentas.exception.IntentionalException;
import mx.gob.imss.mssice.cuentas.contrasena.ModoAutenticacion;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Valida usuario y contrasena con un bind LDAP simple contra el Directorio Activo.
 * Usa JNDI del JDK para no sumar dependencias. El usuario llega ya validado con
 * [a-z0-9._-], asi que no puede inyectar nada en el principal.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = ModoAutenticacion.PROPIEDAD, havingValue = ModoAutenticacion.DIRECTORIO)
public class DirectorioActivoLdap implements DirectorioActivo {

    static final String MARCADOR = "{usuario}";

    private final String url;
    private final String principal;
    private final int timeoutMs;

    public DirectorioActivoLdap(
            @Value("${app.directorio.url}") String url,
            @Value("${app.directorio.principal}") String principal,
            @Value("${app.directorio.exigir-tls}") boolean exigirTls,
            @Value("${app.directorio.timeout-ms}") int timeoutMs) {
        if (!principal.contains(MARCADOR))
            throw new IllegalStateException("AD_PRINCIPAL debe llevar el marcador " + MARCADOR + ", por ejemplo " + MARCADOR + "@<dominio>.");
        // La contrasena viaja en el bind: sin TLS iria en claro por la red.
        if (exigirTls && !url.toLowerCase().startsWith("ldaps://"))
            throw new IllegalStateException("AD_URL debe empezar con ldaps:// (AD_EXIGIR_TLS=true).");
        if (!exigirTls)
            log.warn("AD_EXIGIR_TLS=false: la contrasena viaja sin cifrar. Solo para una prueba local.");
        this.url = url;
        this.principal = principal;
        this.timeoutMs = timeoutMs;
    }

    @Override
    public ResultadoDirectorio autenticar(String usuario, String contrasena) throws IntentionalException {
        // Un bind con contrasena vacia es anonimo y LDAP lo acepta: nunca debe contar como valido.
        if (usuario == null || usuario.isBlank() || contrasena == null || contrasena.isBlank())
            return ResultadoDirectorio.INVALIDO;

        Hashtable<String, String> env = new Hashtable<>();
        env.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.ldap.LdapCtxFactory");
        env.put(Context.PROVIDER_URL, url);
        env.put(Context.SECURITY_AUTHENTICATION, "simple");
        env.put(Context.SECURITY_PRINCIPAL, principal.replace(MARCADOR, usuario));
        env.put(Context.SECURITY_CREDENTIALS, contrasena);
        env.put(Context.REFERRAL, "ignore");
        env.put("com.sun.jndi.ldap.connect.timeout", String.valueOf(timeoutMs));
        env.put("com.sun.jndi.ldap.read.timeout", String.valueOf(timeoutMs));

        DirContext contexto = null;
        try {
            contexto = new InitialDirContext(env);
            return ResultadoDirectorio.VALIDO;
        } catch (AuthenticationException e) {
            return clasificar(e.getMessage());
        } catch (NamingException e) {
            log.error("El Directorio Activo no respondio: {}", e.getClass().getSimpleName());
            throw new IntentionalException("El Directorio Activo no responde. Intenta de nuevo en unos minutos.",
                    e, HttpStatus.SERVICE_UNAVAILABLE, "DIRECTORIO_NO_DISPONIBLE");
        } finally {
            if (contexto != null) {
                try {
                    contexto.close();
                } catch (NamingException ignorada) {
                    // El bind ya respondio; cerrar es limpieza.
                }
            }
        }
    }

    /**
     * AD explica el rechazo en el mensaje: "... data 775, ..." (bloqueada), 532 (vencida) o 773 (debe cambiarla).
     * 532 y 773 solo salen con la contrasena correcta. 525 y 52e (no existe o es incorrecta) y 533 (deshabilitada)
     * se reportan igual, para no confirmar que una cuenta existe.
     */
    static ResultadoDirectorio clasificar(String mensaje) {
        String m = mensaje == null ? "" : mensaje.toLowerCase();
        if (m.contains("data 775")) return ResultadoDirectorio.BLOQUEADO;
        if (m.contains("data 532") || m.contains("data 773")) return ResultadoDirectorio.CONTRASENA_VENCIDA;
        return ResultadoDirectorio.INVALIDO;
    }
}
