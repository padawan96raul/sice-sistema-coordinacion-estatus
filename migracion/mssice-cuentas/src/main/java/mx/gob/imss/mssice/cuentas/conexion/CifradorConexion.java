package mx.gob.imss.mssice.cuentas.conexion;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cifra la contraseña del Instituto de cada persona (sicet_conexion_institucional, decisión del 22/12/2026) con AES-256-GCM.
 * Formato: {@code v1:} + Base64(iv de 12 bytes || cifrado || etiqueta de 16 bytes). La llave no está en la base.
 * Copia idéntica en mssice-tfs y mssice-envios (no hay librería común entre micros): si se cambia una, se cambian las tres.
 */
@Component
public class CifradorConexion {

    private static final String PREFIJO = "v1:";
    private static final int IV = 12;
    private static final int ETIQUETA_BITS = 128;
    private final SecretKeySpec llave;
    private final SecureRandom azar = new SecureRandom();

    public CifradorConexion(@Value("${app.conexion.llave}") String llaveBase64) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(llaveBase64 == null ? "" : llaveBase64.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("SICE_LLAVE_CREDENCIALES no es Base64 válido.");
        }
        if (bytes.length != 32) {
            throw new IllegalStateException("SICE_LLAVE_CREDENCIALES debe ser de 32 bytes en Base64 (openssl rand -base64 32).");
        }
        this.llave = new SecretKeySpec(bytes, "AES");
    }

    public String cifrar(String claro) {
        try {
            byte[] iv = new byte[IV];
            azar.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, llave, new GCMParameterSpec(ETIQUETA_BITS, iv));
            byte[] cifrado = c.doFinal(claro.getBytes(StandardCharsets.UTF_8));
            return PREFIJO + Base64.getEncoder().encodeToString(ByteBuffer.allocate(IV + cifrado.length).put(iv).put(cifrado).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar la contraseña.", e);
        }
    }

    /** @throws IllegalStateException si el texto no es de esta llave (otra llave, texto alterado o formato desconocido). */
    public String descifrar(String guardado) {
        if (guardado == null || !guardado.startsWith(PREFIJO)) throw new IllegalStateException("Formato de cifrado desconocido.");
        try {
            byte[] todo = Base64.getDecoder().decode(guardado.substring(PREFIJO.length()));
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, llave, new GCMParameterSpec(ETIQUETA_BITS, todo, 0, IV));
            return new String(c.doFinal(todo, IV, todo.length - IV), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            // Sin el detalle: no debe aparecer nada del contenido en los logs.
            throw new IllegalStateException("No se pudo descifrar la contraseña guardada (¿cambió SICE_LLAVE_CREDENCIALES?).");
        }
    }
}
