package mx.gob.imss.mssice.cuentas.contrasena;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import mx.gob.imss.mssice.cuentas.entity.CredencialEntity;
import mx.gob.imss.mssice.cuentas.exception.IntentionalException;
import mx.gob.imss.mssice.cuentas.repository.CredencialRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Contrasenas propias de SICE (modo servidor del equipo). Solo se guarda el hash BCrypt.
 * Cinco intentos fallidos seguidos bloquean la cuenta 15 minutos; el jefe la desbloquea al restablecerla.
 */
@Component
@RequiredArgsConstructor
public class ContrasenasLocales {

    public static final int MAX_INTENTOS = 5;
    public static final Duration BLOQUEO = Duration.ofMinutes(15);
    static final Pattern POLITICA = Pattern.compile("^(?=.*[A-Za-zÁÉÍÓÚÜÑáéíóúüñ])(?=.*\\d).{8,72}$");
    /** Sin letras ni numeros que se confunden al dictarla (0/O, 1/l/I). */
    private static final String ALFABETO = "ABCDEFGHJKMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789";
    private static final SecureRandom AZAR = new SecureRandom();
    private static final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder(12);
    /** Para comparar aunque no haya cuenta: asi tarda lo mismo y no revela quien tiene cuenta. */
    private static final String HASH_SIN_CUENTA = BCRYPT.encode("sin-cuenta-" + AZAR.nextLong());

    private final CredencialRepository repositorio;

    public enum Resultado { VALIDO, INVALIDO, BLOQUEADO }

    public record Verificacion(Resultado resultado, boolean debeCambiar) { }

    /**
     * En una transaccion propia: el contador de intentos se guarda aunque el login termine en error.
     * @param idCuenta null si el usuario no tiene cuenta (se compara igual contra un hash cualquiera)
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Verificacion verificar(Long idCuenta, String contrasena) {
        Optional<CredencialEntity> cred = idCuenta == null ? Optional.empty() : repositorio.findByIdCuenta(idCuenta);
        if (cred.isEmpty()) {
            BCRYPT.matches(contrasena, HASH_SIN_CUENTA);
            return new Verificacion(Resultado.INVALIDO, false);
        }
        CredencialEntity c = cred.get();
        Instant ahora = Instant.now();
        if (c.getStpBloqueo() != null && c.getStpBloqueo().isAfter(ahora))
            return new Verificacion(Resultado.BLOQUEADO, false);
        if (BCRYPT.matches(contrasena, c.getRefHash())) {
            if (c.getNumIntentos() != 0 || c.getStpBloqueo() != null) {
                c.setNumIntentos((short) 0);
                c.setStpBloqueo(null);
                repositorio.save(c);
            }
            return new Verificacion(Resultado.VALIDO, Boolean.TRUE.equals(c.getIndCambiar()));
        }
        int intentos = c.getNumIntentos() + 1;
        if (intentos >= MAX_INTENTOS) {
            c.setNumIntentos((short) 0);
            c.setStpBloqueo(ahora.plus(BLOQUEO));
            repositorio.save(c);
            return new Verificacion(Resultado.BLOQUEADO, false);
        }
        c.setNumIntentos((short) intentos);
        c.setStpBloqueo(null);
        repositorio.save(c);
        return new Verificacion(Resultado.INVALIDO, false);
    }

    /** Fija la contrasena (la valida contra la politica) y la desbloquea. Va en la transaccion de quien llama. */
    public void establecer(Long idCuenta, String contrasena, boolean temporal, String quien) throws IntentionalException {
        validarPolitica(contrasena);
        Instant ahora = Instant.now();
        CredencialEntity c = repositorio.findByIdCuenta(idCuenta).orElse(null);
        if (c == null) {
            c = new CredencialEntity();
            c.setIdCuenta(idCuenta);
            c.setCveUsuarioAlta(quien);
            c.setStpAlta(ahora);
        } else {
            c.setCveUsuarioModifica(quien);
            c.setStpModifica(ahora);
        }
        c.setRefHash(BCRYPT.encode(contrasena));
        c.setIndCambiar(temporal);
        c.setNumIntentos((short) 0);
        c.setStpBloqueo(null);
        repositorio.save(c);
    }

    /** Si la contrasena sigue siendo temporal. */
    @Transactional(readOnly = true)
    public boolean debeCambiar(Long idCuenta) {
        return repositorio.findByIdCuenta(idCuenta).map(c -> Boolean.TRUE.equals(c.getIndCambiar())).orElse(false);
    }

    /** Contrasena temporal de 10 caracteres que cumple la politica. */
    public static String generarTemporal() {
        StringBuilder sb;
        do {
            sb = new StringBuilder();
            for (int i = 0; i < 10; i++) sb.append(ALFABETO.charAt(AZAR.nextInt(ALFABETO.length())));
        } while (!POLITICA.matcher(sb).matches());
        return sb.toString();
    }

    public static void validarPolitica(String contrasena) throws IntentionalException {
        if (contrasena == null || !POLITICA.matcher(contrasena).matches())
            throw IntentionalException.badRequest("La contraseña debe tener de 8 a 72 caracteres, con al menos una letra y un número.");
    }
}
