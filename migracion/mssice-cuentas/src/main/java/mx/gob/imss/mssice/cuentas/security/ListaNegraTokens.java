package mx.gob.imss.mssice.cuentas.security;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Tokens revocados (logout y refresh ya usado), por jti, hasta que vencen.
 *
 * OJO, deuda conocida (la misma de GPIA): vive en memoria. Se pierde al reiniciar, no se comparte entre
 * replicas y los demas micros no la consultan, asi que aceptan un access revocado hasta que vence.
 * Por eso el access dura poco. Se resuelve con una tabla o cache compartida [POR DEFINIR].
 */
@Component
public class ListaNegraTokens {

    private final Map<String, Instant> revocados = new ConcurrentHashMap<>();

    /** @return false si ya estaba revocado: con eso el refresh solo sirve una vez aunque lleguen dos a la par. */
    public boolean revocar(String jti, Instant vence) {
        depurar();
        if (jti == null) return false;
        return revocados.putIfAbsent(jti, vence == null ? Instant.now() : vence) == null;
    }

    public boolean estaRevocado(String jti) {
        return jti != null && revocados.containsKey(jti);
    }

    private void depurar() {
        Instant ahora = Instant.now();
        revocados.entrySet().removeIf(e -> e.getValue().isBefore(ahora));
    }
}
