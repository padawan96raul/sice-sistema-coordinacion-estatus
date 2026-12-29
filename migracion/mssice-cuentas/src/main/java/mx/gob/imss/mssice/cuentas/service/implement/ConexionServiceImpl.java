package mx.gob.imss.mssice.cuentas.service.implement;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.cuentas.conexion.CifradorConexion;
import mx.gob.imss.mssice.cuentas.dto.ConexionDto;
import mx.gob.imss.mssice.cuentas.dto.ConexionSolicitudDto;
import mx.gob.imss.mssice.cuentas.dto.ResponseServiceDto;
import mx.gob.imss.mssice.cuentas.entity.ConexionEntity;
import mx.gob.imss.mssice.cuentas.exception.IntentionalException;
import mx.gob.imss.mssice.cuentas.helpers.HelpersResponseService;
import mx.gob.imss.mssice.cuentas.projection.CuentaProjection;
import mx.gob.imss.mssice.cuentas.repository.ConexionRepository;
import mx.gob.imss.mssice.cuentas.repository.CuentaRepository;
import mx.gob.imss.mssice.cuentas.service.ConexionService;
import mx.gob.imss.mssice.cuentas.util.TokenUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

/**
 * Guarda cifrada la contraseña del Instituto (decisión del 22/12/2026) y dice cuándo pedirla otra vez: sin capturar, cuando TFS
 * o el correo la rechazaron (lo marcan mssice-tfs y mssice-envios) o a los 30 días, porque en el Instituto cambia cada mes.
 */
@Slf4j
@Service
public class ConexionServiceImpl implements ConexionService {

    static final int DIAS_VIGENCIA = 30;
    /** DOMINIO\\usuario o usuario; sin espacios ni caracteres que rompan un encabezado de autenticación. */
    private static final Pattern USUARIO = Pattern.compile("^([A-Za-z0-9._-]{1,50}\\\\)?[A-Za-z0-9._@-]{1,100}$");

    private final ConexionRepository conexiones;
    private final CuentaRepository cuentas;
    private final CifradorConexion cifrador;
    private final HelpersResponseService helpers;
    private final Clock reloj;

    @Autowired
    public ConexionServiceImpl(ConexionRepository conexiones, CuentaRepository cuentas, CifradorConexion cifrador,
                               HelpersResponseService helpers) {
        this(conexiones, cuentas, cifrador, helpers, Clock.systemUTC());
    }

    ConexionServiceImpl(ConexionRepository conexiones, CuentaRepository cuentas, CifradorConexion cifrador,
                        HelpersResponseService helpers, Clock reloj) {
        this.conexiones = conexiones;
        this.cuentas = cuentas;
        this.cifrador = cifrador;
        this.helpers = helpers;
        this.reloj = reloj;
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto consultar() {
        try {
            CuentaProjection c = cuenta();
            // Una conexión dada de baja (cuenta reactivada) ya no tiene contraseña: se pide como si nunca la hubiera capturado.
            ConexionDto dto = conexiones.findByIdCuenta(c.getIdCuenta()).filter(e -> e.getStpBaja() == null).map(this::estado)
                    .orElseGet(() -> sinCapturar(c));
            return helpers.buildExito("Consulta exitosa.", dto);
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError("No se pudo consultar tu conexión.");
        }
    }

    @Override
    @Transactional
    public ResponseServiceDto guardar(ConexionSolicitudDto s) {
        try {
            CuentaProjection c = cuenta();
            if (s == null || s.getPassword() == null || s.getPassword().isEmpty()) {
                throw new IntentionalException("Escribe tu contraseña del Instituto.", HttpStatus.BAD_REQUEST);
            }
            if (s.getPassword().length() > 256) {
                throw new IntentionalException("La contraseña admite hasta 256 caracteres.", HttpStatus.BAD_REQUEST);
            }
            String usuario = s.getRefUsuario() == null || s.getRefUsuario().isBlank() ? c.getCveCuenta() : s.getRefUsuario().trim();
            if (!USUARIO.matcher(usuario).matches()) {
                throw new IntentionalException("El usuario va como usuario o DOMINIO\\usuario, sin espacios.", HttpStatus.BAD_REQUEST);
            }
            Instant ahora = reloj.instant();
            String yo = c.getCveCuenta();
            ConexionEntity e = conexiones.findByIdCuenta(c.getIdCuenta()).orElseGet(() -> {
                ConexionEntity n = new ConexionEntity();
                n.setIdCuenta(c.getIdCuenta());
                n.setStpAlta(ahora);
                n.setCveUsuarioAlta(yo);
                return n;
            });
            if (e.getIdConexionInstitucional() != null) {
                e.setStpModifica(ahora);
                e.setCveUsuarioModifica(yo);
            }
            // Capturarla de nuevo reactiva la conexión dada de baja (la fila es única por cuenta).
            e.setStpBaja(null);
            e.setCveUsuarioBaja(null);
            e.setStpCaptura(ahora);
            e.setRefUsuario(usuario);
            e.setRefCifrado(cifrador.cifrar(s.getPassword()));
            // Contraseña nueva: lo que rechazaron TFS o el correo ya no aplica.
            e.setStpRechazoTfs(null);
            e.setStpRechazoCorreo(null);
            conexiones.saveAndFlush(e);
            return helpers.buildExito("Se guardó tu contraseña del Instituto. SICE la usará para TFS y para tu correo.", estado(e));
        } catch (IntentionalException ie) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error("No se pudo guardar la conexión ({})", e.getClass().getSimpleName());
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpers.buildError("No se pudo guardar tu contraseña.");
        }
    }

    @Override
    @Transactional
    public ResponseServiceDto quitar() {
        try {
            CuentaProjection c = cuenta();
            // Mismo protocolo que la baja de la cuenta: la conexión se da de baja y el secreto queda en NULL (V5, CHECK).
            int quitadas = conexiones.darDeBajaPorCuenta(c.getIdCuenta(), c.getCveCuenta(), reloj.instant());
            ConexionDto dto = sinCapturar(c);
            return helpers.buildExito(quitadas > 0
                    ? "Se quitó tu contraseña del Instituto. SICE ya no consultará TFS ni enviará tu correo hasta que la vuelvas a capturar."
                    : "No tenías una contraseña del Instituto guardada.", dto);
        } catch (IntentionalException ie) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error("No se pudo quitar la conexión ({})", e.getClass().getSimpleName());
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpers.buildError("No se pudo quitar tu contraseña.");
        }
    }

    private static ConexionDto sinCapturar(CuentaProjection c) {
        return ConexionDto.builder().refUsuario(c.getCveCuenta()).indCapturada(false).indPedir(true)
                .desMotivo("Captura tu contraseña del Instituto para que SICE consulte TFS y envíe tu correo.").build();
    }

    ConexionDto estado(ConexionEntity e) {
        Instant actualizada = e.getStpCaptura() != null ? e.getStpCaptura() : e.getStpAlta();
        int dias = actualizada == null ? 0 : (int) Duration.between(actualizada, reloj.instant()).toDays();
        boolean vencida = dias >= DIAS_VIGENCIA;
        String motivo = null;
        if (e.getStpRechazoTfs() != null && e.getStpRechazoCorreo() != null) {
            motivo = "TFS y el correo rechazaron tu contraseña. Si ya la cambiaste en el Instituto, escribe la nueva.";
        } else if (e.getStpRechazoTfs() != null) {
            motivo = "TFS rechazó tu contraseña. Si ya la cambiaste en el Instituto, escribe la nueva.";
        } else if (e.getStpRechazoCorreo() != null) {
            motivo = "El correo rechazó tu contraseña. Si ya la cambiaste en el Instituto, escribe la nueva.";
        } else if (vencida) {
            motivo = "Tu contraseña del Instituto cambia cada mes y la capturaste hace " + dias + " días. Si ya la cambiaste, actualízala.";
        }
        return ConexionDto.builder().refUsuario(e.getRefUsuario()).indCapturada(true).stpActualizada(actualizada).numDias(dias)
                .indVencida(vencida).stpRechazoTfs(e.getStpRechazoTfs()).stpRechazoCorreo(e.getStpRechazoCorreo())
                .indPedir(motivo != null).desMotivo(motivo).build();
    }

    private CuentaProjection cuenta() throws IntentionalException {
        String sub = TokenUtil.obtenerUsuarioDelToken();
        if (sub == null || sub.isBlank()) throw new IntentionalException("El token no trae el usuario.", HttpStatus.FORBIDDEN);
        return cuentas.consultarPorUsuario(sub.trim().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new IntentionalException("Tu usuario no tiene cuenta vigente en SICE.", HttpStatus.FORBIDDEN));
    }
}
