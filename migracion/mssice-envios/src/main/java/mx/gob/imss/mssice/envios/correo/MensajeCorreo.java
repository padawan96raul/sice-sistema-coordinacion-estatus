package mx.gob.imss.mssice.envios.correo;

import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Properties;

/**
 * El mensaje MIME del estatus (armar_mensaje de la 4.13): texto plano y HTML como alternativas, en base64 para que ningún
 * cliente deje signos «=» sueltos; con imágenes, dentro de un multipart/related con una parte por cid. El mismo mensaje sirve para el .eml y para el relay SMTP.
 */
public final class MensajeCorreo {

    /** Sesión sin servidor: solo arma mensajes. */
    private static final Session SIN_RED = Session.getInstance(new Properties());

    private MensajeCorreo() {
    }

    /**
     * @param remitente quien aparece en «De»: la persona en el .eml; la cuenta de servicio en el relay
     * @param responderA a quién van las respuestas (la persona) cuando el remitente es la cuenta de servicio; null si no aplica
     * @param borrador true para el .eml: Outlook lo abre como mensaje sin enviar, listo para revisar y mandar (X-Unsent)
     */
    public static MimeMessage armar(Session sesion, CorreoArmado correo, Direccion remitente, Direccion responderA,
                                    List<Direccion> para, List<Direccion> cc, Date fecha, boolean borrador) throws MessagingException {
        MimeMessage msg = new MimeMessage(sesion == null ? SIN_RED : sesion);
        msg.setFrom(direccion(remitente));
        if (responderA != null) msg.setReplyTo(new InternetAddress[]{direccion(responderA)});
        msg.setRecipients(Message.RecipientType.TO, direcciones(para));
        if (!cc.isEmpty()) msg.setRecipients(Message.RecipientType.CC, direcciones(cc));
        msg.setSubject(correo.asunto(), StandardCharsets.UTF_8.name());
        msg.setSentDate(fecha);
        if (borrador) msg.setHeader("X-Unsent", "1");

        MimeBodyPart texto = new MimeBodyPart();
        texto.setText(correo.texto(), StandardCharsets.UTF_8.name());
        texto.setHeader("Content-Transfer-Encoding", "base64");
        MimeBodyPart html = new MimeBodyPart();
        html.setContent(correo.html(), "text/html; charset=UTF-8");
        html.setHeader("Content-Transfer-Encoding", "base64");
        MimeMultipart alternativas = new MimeMultipart("alternative");
        alternativas.addBodyPart(texto);
        alternativas.addBodyPart(html);
        if (correo.imagenes().isEmpty()) {
            msg.setContent(alternativas);
        } else {
            // multipart/related: el HTML cita cada imagen por su Content-ID (cid:), como el correo de la 4.13.
            MimeMultipart relacionado = new MimeMultipart("related");
            MimeBodyPart cuerpo = new MimeBodyPart();
            cuerpo.setContent(alternativas);
            relacionado.addBodyPart(cuerpo);
            for (CorreoArmado.Imagen i : correo.imagenes()) {
                MimeBodyPart parte = new MimeBodyPart();
                parte.setDataHandler(new jakarta.activation.DataHandler(new jakarta.mail.util.ByteArrayDataSource(i.contenido(), i.mime())));
                parte.setContentID("<" + i.cid() + ">");
                parte.setDisposition(MimeBodyPart.INLINE);
                if (i.adjunto()) parte.setFileName(i.nombre());
                parte.setHeader("Content-Transfer-Encoding", "base64");
                relacionado.addBodyPart(parte);
            }
            msg.setContent(relacionado);
        }
        msg.saveChanges();
        return msg;
    }

    /** El archivo .eml (CRLF, como lo esperan Outlook y los servidores). */
    public static byte[] eml(MimeMessage msg) throws MessagingException, IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        msg.writeTo(salida);
        return salida.toByteArray();
    }

    private static InternetAddress direccion(Direccion d) throws MessagingException {
        try {
            InternetAddress a = d.nombre() == null ? new InternetAddress(d.correo(), true)
                    : new InternetAddress(d.correo(), d.nombre(), StandardCharsets.UTF_8.name());
            a.validate();
            return a;
        } catch (UnsupportedEncodingException e) {
            throw new MessagingException("Codificación no disponible", e);
        }
    }

    private static InternetAddress[] direcciones(List<Direccion> lista) throws MessagingException {
        InternetAddress[] r = new InternetAddress[lista.size()];
        for (int i = 0; i < lista.size(); i++) r[i] = direccion(lista.get(i));
        return r;
    }
}
