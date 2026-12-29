package mx.gob.imss.mssice.cuentas.conexion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class CifradorConexionTest {

    private static String llave(int relleno) {
        byte[] b = new byte[32];
        java.util.Arrays.fill(b, (byte) relleno);
        return Base64.getEncoder().encodeToString(b);
    }

    @Test
    void cifraYDescifraSinDejarElTextoALaVista() {
        CifradorConexion c = new CifradorConexion(llave(7));
        String guardado = c.cifrar("Contraseña-demo-1");
        assertThat(guardado).startsWith("v1:").doesNotContain("demo");
        assertThat(c.descifrar(guardado)).isEqualTo("Contraseña-demo-1");
        // IV al azar: dos cifrados del mismo texto no se parecen.
        assertThat(c.cifrar("Contraseña-demo-1")).isNotEqualTo(guardado);
    }

    @Test
    void otraLlaveOTextoAlteradoNoDescifran() {
        String guardado = new CifradorConexion(llave(7)).cifrar("x");
        assertThatThrownBy(() -> new CifradorConexion(llave(8)).descifrar(guardado)).isInstanceOf(IllegalStateException.class);
        // Se cambia un bit de los bytes, no un carácter del Base64: el último carácter antes del «=» lleva bits de relleno que el
        // decodificador ignora, y cambiarlo a veces dejaba los mismos bytes (la prueba fallaba 1 de cada 16 corridas).
        byte[] bytes = Base64.getDecoder().decode(guardado.substring(3));
        bytes[bytes.length / 2] ^= 1;
        String alterado = "v1:" + Base64.getEncoder().encodeToString(bytes);
        assertThatThrownBy(() -> new CifradorConexion(llave(7)).descifrar(alterado)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void unaLlaveDeOtroTamanoDetieneElArranque() {
        assertThatThrownBy(() -> new CifradorConexion("YWJj")).hasMessageContaining("SICE_LLAVE_CREDENCIALES");
        assertThatThrownBy(() -> new CifradorConexion("no es base64!")).hasMessageContaining("SICE_LLAVE_CREDENCIALES");
    }
}
