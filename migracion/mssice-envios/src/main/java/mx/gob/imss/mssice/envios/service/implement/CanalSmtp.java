package mx.gob.imss.mssice.envios.service.implement;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.envios.conexion.CifradorConexion;
import mx.gob.imss.mssice.envios.config.EnvioPropiedades;
import mx.gob.imss.mssice.envios.correo.Direccion;
import mx.gob.imss.mssice.envios.correo.MensajeCorreo;
import mx.gob.imss.mssice.envios.projection.ConexionCorreoProjection;
import mx.gob.imss.mssice.envios.repository.ConexionCorreoRepository;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

/**
 * Por dónde sale un correo por SMTP (manual, «prueba a mí» y programado):
 * <ol>
 *   <li>si la persona dueña del proyecto capturó su cuenta del Instituto en «Mi conexión» (decisión del 22/12/2026), desde su
 *       propio buzón y autenticado con ella, como lo mandaba su Outlook en la 4.13;</li>
 *   <li>si no, por el relay con la cuenta de servicio: remitente «SICE · persona» y Reply-To la persona.</li>
 * </ol>
 * Cuando el servidor rechaza la contraseña de la persona, lo marca para que SICE se la pida otra vez.
 */
@Slf4j
@Component
public class CanalSmtp {

    /** errorCode con que el portal pide la contraseña otra vez. */
    public static final String RECHAZADA = "CONTRASENA_INSTITUCIONAL_RECHAZADA";

    private final JavaMailSender relay;
    private final EnvioPropiedades propiedades;
    private final ConexionCorreoRepository conexiones;
    private final CifradorConexion cifrador;

    public CanalSmtp(JavaMailSender relay, EnvioPropiedades propiedades, ConexionCorreoRepository conexiones, CifradorConexion cifrador) {
        this.relay = relay;
        this.propiedades = propiedades;
        this.conexiones = conexiones;
        this.cifrador = cifrador;
    }

    /** La contraseña de la persona no sirvió (cambió en el Instituto o no se pudo leer). */
    public static class ContrasenaRechazada extends MailAuthenticationException {
        public ContrasenaRechazada(String mensaje) {
            super(mensaje);
        }
    }

    /**
     * @return cómo salió, para el historial.
     * @throws org.springframework.mail.MailException si el servidor no lo aceptó; {@link ContrasenaRechazada} si fue la contraseña.
     */
    public String enviar(CorreoPreparado c, List<Direccion> para, List<Direccion> cc, Instant ahora) throws MessagingException {
        String cuenta = c.proyecto().getCveCuenta();
        Optional<ConexionCorreoProjection> conexion = conexiones.deCuenta(cuenta);
        if (conexion.isEmpty()) {
            Direccion remitente = new Direccion("SICE · " + EnvioServiceImpl.nombreOVacio(c.persona()), propiedades.remitente());
            relay.send(MensajeCorreo.armar(null, c.correo(), remitente, c.persona(), para, cc, Date.from(ahora), false));
            return "Relay SMTP institucional.";
        }
        String cifrado = conexion.get().getRefCifrado();
        if (Boolean.TRUE.equals(conexion.get().getIndRechazada())) {
            // TFS o el correo ya la rechazaron: probarla otra vez (el envío semanal, la prueba) sumaría intentos fallidos y el
            // Directorio Activo puede bloquear la cuenta. Tampoco sale por el relay: la persona espera que salga de su buzón.
            throw new ContrasenaRechazada("Tu contraseña del Instituto fue rechazada y no la has actualizado. Escríbela otra vez en "
                    + "«Mi conexión»; mientras tanto SICE no la vuelve a probar, para no bloquear tu cuenta. No se envió; quedó en el historial.");
        }
        String password;
        try {
            password = cifrador.descifrar(cifrado);
        } catch (IllegalStateException e) {
            log.warn("No se pudo descifrar la conexión de una cuenta: {}", e.getMessage());
            conexiones.marcarRechazo(cuenta, cifrado, ahora);
            throw new ContrasenaRechazada("SICE no pudo leer tu contraseña guardada. Escríbela otra vez en «Mi conexión».");
        }
        JavaMailSenderImpl propio = comoPersona(conexion.get().getRefUsuario(), password);
        MimeMessage msg = MensajeCorreo.armar(null, c.correo(), c.persona(), null, para, cc, Date.from(ahora), false);
        try {
            propio.send(msg);
        } catch (MailAuthenticationException e) {
            conexiones.marcarRechazo(cuenta, cifrado, ahora);
            throw new ContrasenaRechazada("El servidor de correo rechazó tu contraseña del Instituto. "
                    + "Si ya la cambiaste, actualízala en «Mi conexión». No se envió; quedó en el historial.");
        }
        conexiones.marcarUso(cuenta, ahora);
        return "Desde el buzón de " + conexion.get().getRefUsuario() + ".";
    }

    /** El mismo servidor y las mismas reglas de TLS y tiempos que el relay, autenticado como la persona. */
    JavaMailSenderImpl comoPersona(String usuario, String password) {
        JavaMailSenderImpl s = new JavaMailSenderImpl();
        s.setHost(propiedades.smtpHost());
        s.setPort(propiedades.smtpPuerto());
        s.setDefaultEncoding("UTF-8");
        s.setUsername(usuario);
        s.setPassword(password);
        Properties props = s.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", String.valueOf(propiedades.smtpStarttls()));
        props.put("mail.smtp.starttls.required", String.valueOf(propiedades.smtpStarttls()));
        props.put("mail.smtp.connectiontimeout", String.valueOf(propiedades.timeoutMs()));
        props.put("mail.smtp.timeout", String.valueOf(propiedades.timeoutMs()));
        props.put("mail.smtp.writetimeout", String.valueOf(propiedades.timeoutMs()));
        return s;
    }
}
