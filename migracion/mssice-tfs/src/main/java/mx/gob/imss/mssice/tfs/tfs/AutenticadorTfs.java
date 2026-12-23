package mx.gob.imss.mssice.tfs.tfs;

import java.net.Authenticator;
import java.net.PasswordAuthentication;
import java.util.Locale;

/**
 * Entrega la cuenta del Instituto solo al servidor de TFS al que va la consulta (nunca a un proxy ni a otro host) y solo
 * unas cuantas veces: Basic, NTLM o Negotiate, lo que pida TFS. Si el servidor la rechaza, la conexión termina en 401 en
 * lugar de reintentar sin fin, y así SICE puede decir «TFS rechazó tu contraseña».
 */
final class AutenticadorTfs extends Authenticator {

    /** Un intento por esquema (Negotiate puede fallar sin Kerberos y caer a NTLM); más sería insistir con la misma contraseña. */
    private static final int INTENTOS = 3;
    private final String host;
    private final CredencialTfs credencial;
    private int intentos;

    AutenticadorTfs(String host, CredencialTfs credencial) {
        this.host = host.toLowerCase(Locale.ROOT);
        this.credencial = credencial;
    }

    @Override
    protected synchronized PasswordAuthentication getPasswordAuthentication() {
        if (getRequestorType() != RequestorType.SERVER) return null;
        String pide = getRequestingHost();
        if (pide == null || !pide.toLowerCase(Locale.ROOT).equals(host)) return null;
        if (intentos++ >= INTENTOS) return null;
        return new PasswordAuthentication(credencial.usuario(), credencial.password().toCharArray());
    }

    synchronized int intentos() {
        return intentos;
    }
}
