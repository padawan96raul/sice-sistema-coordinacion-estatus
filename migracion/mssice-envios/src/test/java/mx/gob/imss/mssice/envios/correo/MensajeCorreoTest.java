package mx.gob.imss.mssice.envios.correo;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;

class MensajeCorreoTest {

    private final CorreoArmado correo = new CorreoArmado("Estatus Cartillas · semana", "<p>Dise&#241;ados</p>", "Diseñados",
            new CorreoArmado.Metricas(0, 0, 0, 0, 0, 0));

    @Test
    void elEmlAbreComoBorradorConTextoYHtmlEnBase64() throws Exception {
        MimeMessage msg = MensajeCorreo.armar(null, correo, new Direccion("Ana (demo)", "Ana.Demo@Ejemplo.mx"), null,
                List.of(new Direccion(null, "lider.demo@ejemplo.mx")), List.of(new Direccion("Jefa (demo)", "jefa.demo@ejemplo.mx")),
                new Date(), true);
        byte[] eml = MensajeCorreo.eml(msg);
        String crudo = new String(eml, StandardCharsets.US_ASCII);
        assertThat(crudo).contains("X-Unsent: 1").contains("Content-Transfer-Encoding: base64").contains("\r\n");

        MimeMessage leido = new MimeMessage(Session.getInstance(new Properties()), new ByteArrayInputStream(eml));
        assertThat(leido.getSubject()).isEqualTo("Estatus Cartillas · semana");
        assertThat(leido.getFrom()[0].toString()).contains("ana.demo@ejemplo.mx");
        assertThat(leido.getRecipients(Message.RecipientType.TO)[0].toString()).isEqualTo("lider.demo@ejemplo.mx");
        assertThat(leido.getRecipients(Message.RecipientType.CC)[0].toString()).contains("jefa.demo@ejemplo.mx");
        MimeMultipart partes = (MimeMultipart) leido.getContent();
        assertThat(partes.getContentType()).startsWith("multipart/alternative");
        assertThat(partes.getBodyPart(0).getContent()).isEqualTo("Diseñados");
        assertThat(partes.getBodyPart(1).getContent()).isEqualTo("<p>Dise&#241;ados</p>");
    }

    @Test
    void porElRelaySaleDeLaCuentaDeServicioYLaRespuestaVaALaPersona() throws Exception {
        MimeMessage msg = MensajeCorreo.armar(null, correo, new Direccion("SICE · Ana", "sice.demo@ejemplo.mx"),
                new Direccion("Ana (demo)", "ana.demo@ejemplo.mx"), List.of(new Direccion(null, "lider.demo@ejemplo.mx")), List.of(),
                new Date(), false);
        assertThat(msg.getHeader("X-Unsent")).isNull();
        assertThat(msg.getFrom()[0].toString()).contains("sice.demo@ejemplo.mx");
        assertThat(msg.getReplyTo()[0].toString()).contains("ana.demo@ejemplo.mx");
        assertThat(msg.getRecipients(Message.RecipientType.CC)).isNull();
    }
}
