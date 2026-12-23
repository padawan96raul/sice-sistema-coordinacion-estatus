package mx.gob.imss.mssice.equipo.config;

import java.util.Properties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * Mismas variables ENVIO_SMTP_* que mssice-envios (el mismo relay y el mismo Secret).
 * El cliente SMTP se arma con app.envio y no con spring.mail: así no existe ninguna conexión configurada
 * hasta que Arquitectura entregue el relay y se prenda ENVIO_SMTP_HABILITADO. Con el canal apagado el bean
 * existe pero el servicio nunca llama a {@code send}.
 */
@Configuration
public class CorreoConfig {

    @Bean
    public JavaMailSender clienteCorreo(EnvioPropiedades p) {
        JavaMailSenderImpl cliente = new JavaMailSenderImpl();
        cliente.setHost(p.smtpHost());
        cliente.setPort(p.smtpPuerto());
        cliente.setDefaultEncoding("UTF-8");
        boolean conCuenta = p.smtpUsuario() != null && !p.smtpUsuario().isBlank();
        if (conCuenta) {
            cliente.setUsername(p.smtpUsuario());
            cliente.setPassword(p.smtpPassword());
        }
        Properties props = cliente.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", String.valueOf(conCuenta));
        props.put("mail.smtp.starttls.enable", String.valueOf(p.smtpStarttls()));
        // Con STARTTLS pedido, no se manda nada en claro si el servidor no lo ofrece.
        props.put("mail.smtp.starttls.required", String.valueOf(p.smtpStarttls()));
        props.put("mail.smtp.connectiontimeout", String.valueOf(p.timeoutMs()));
        props.put("mail.smtp.timeout", String.valueOf(p.timeoutMs()));
        props.put("mail.smtp.writetimeout", String.valueOf(p.timeoutMs()));
        return cliente;
    }
}
