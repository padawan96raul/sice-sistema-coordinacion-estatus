package mx.gob.imss.mssice.cuentas.service.implement;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Instant;
import mx.gob.imss.mssice.cuentas.contrasena.ContrasenasLocales;
import mx.gob.imss.mssice.cuentas.contrasena.ModoAutenticacion;
import mx.gob.imss.mssice.cuentas.directorio.DirectorioActivo;
import mx.gob.imss.mssice.cuentas.dto.CambioContrasenaDto;
import mx.gob.imss.mssice.cuentas.dto.ModoDto;
import mx.gob.imss.mssice.cuentas.dto.RegistroSolicitudDto;
import mx.gob.imss.mssice.cuentas.entity.CuentaEntity;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.support.TransactionTemplate;
import mx.gob.imss.mssice.cuentas.directorio.ResultadoDirectorio;
import mx.gob.imss.mssice.cuentas.dto.LoginSolicitudDto;
import mx.gob.imss.mssice.cuentas.dto.PerfilDto;
import mx.gob.imss.mssice.cuentas.dto.RespuestaLoginDto;
import mx.gob.imss.mssice.cuentas.dto.TokenDto;
import mx.gob.imss.mssice.cuentas.exception.IntentionalException;
import mx.gob.imss.mssice.cuentas.projection.CuentaProjection;
import mx.gob.imss.mssice.cuentas.repository.ConexionRepository;
import mx.gob.imss.mssice.cuentas.repository.CuentaRepository;
import mx.gob.imss.mssice.cuentas.security.DecodificadorTokens;
import mx.gob.imss.mssice.cuentas.security.EmisorToken;
import mx.gob.imss.mssice.cuentas.security.ListaNegraTokens;
import mx.gob.imss.mssice.cuentas.service.AuthService;
import mx.gob.imss.mssice.cuentas.util.TokenUtil;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;

/**
 * Login con Directorio Activo (modo directorio) o con contrasena de SICE (modo local, servidor del equipo). El directorio solo autentica; la cuenta y el rol son de SICE (sicet_cuenta).
 * Sin @Transactional a proposito: el bind LDAP puede tardar y no debe tener tomada una conexion a la base.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class AuthServiceImpl implements AuthService {

    /** Usuario de red sin dominio. Tambien impide inyectar algo en el principal LDAP. */
    static final Pattern USUARIO = Pattern.compile("^[a-z0-9][a-z0-9._-]{0,49}$");
    static final String MSG_TOKEN_INVALIDO = "El token ha expirado o es inválido.";

    static final String ROL_REGISTRO = "operativo";

    private final ObjectProvider<DirectorioActivo> directorio;
    private final ModoAutenticacion modo;
    private final ContrasenasLocales contrasenas;
    private final TransactionTemplate transaccion;
    private final CuentaRepository cuentaRepository;
    private final ConexionRepository conexionRepository;
    private final EmisorToken emisor;
    private final DecodificadorTokens decodificadores;
    private final ListaNegraTokens listaNegra;

    @Override
    public RespuestaLoginDto<TokenDto> iniciarSesion(LoginSolicitudDto solicitud) {
        try {
            String usuario = normalizar(solicitud == null ? null : solicitud.getUsuario());
            String contrasena = solicitud.getPassword();
            if (contrasena == null || contrasena.isBlank())
                throw IntentionalException.badRequest("Escribe tu contraseña de red.");

            if (modo.isLocal()) return iniciarSesionLocal(usuario, contrasena);
            ResultadoDirectorio resultado = directorio.getObject().autenticar(usuario, contrasena);
            switch (resultado) {
                case VALIDO -> { }
                case BLOQUEADO -> throw new IntentionalException(
                        "Tu usuario de red está bloqueado. Pide el desbloqueo a Mesa de Servicio.", HttpStatus.UNAUTHORIZED, "USUARIO_BLOQUEADO");
                case CONTRASENA_VENCIDA -> throw new IntentionalException(
                        "Tu contraseña de red venció. Cámbiala en Windows y vuelve a entrar.", HttpStatus.UNAUTHORIZED, "CONTRASENA_VENCIDA");
                default -> throw new IntentionalException(
                        "Usuario o contraseña incorrectos.", HttpStatus.UNAUTHORIZED, "CREDENCIALES_INVALIDAS");
            }

            // La cuenta se busca despues del directorio: sin contrasena valida no se revela si alguien tiene cuenta.
            CuentaProjection cuenta = cuentaQuePuedeEntrar(usuario);
            cuentaRepository.registrarAcceso(cuenta.getIdCuenta());
            log.info("Inicio de sesion de {}", usuario);
            return exito("Inicio de sesión exitoso.", emisor.emitirPar(cuenta));
        } catch (IntentionalException ie) {
            return error(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "No fue posible iniciar sesión. Intenta más tarde.");
        }
    }

    @Override
    public RespuestaLoginDto<TokenDto> renovar(String refreshToken) {
        try {
            if (refreshToken == null || refreshToken.isBlank())
                throw new IntentionalException(MSG_TOKEN_INVALIDO, HttpStatus.UNAUTHORIZED, "TOKEN_INVALIDO");
            Jwt jwt;
            try {
                jwt = decodificadores.refresh().decode(refreshToken);
            } catch (JwtException e) {
                throw new IntentionalException(MSG_TOKEN_INVALIDO, HttpStatus.UNAUTHORIZED, "TOKEN_INVALIDO");
            }
            // Rotacion: el refresh usado se revoca; si ya lo estaba, otro lo uso primero.
            if (!listaNegra.revocar(jwt.getId(), jwt.getExpiresAt()))
                throw new IntentionalException(MSG_TOKEN_INVALIDO, HttpStatus.UNAUTHORIZED, "TOKEN_INVALIDO");
            // Se relee la cuenta: una baja o un cambio de rol aplican en la siguiente renovacion.
            CuentaProjection cuenta;
            try {
                cuenta = cuentaQuePuedeEntrar(jwt.getSubject());
            } catch (IntentionalException sinCuenta) {
                throw new IntentionalException(MSG_TOKEN_INVALIDO, HttpStatus.UNAUTHORIZED, "TOKEN_INVALIDO");
            }
            return exito("Sesión renovada.", emisor.emitirPar(cuenta, debeCambiar(cuenta)));
        } catch (IntentionalException ie) {
            return error(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "No fue posible renovar la sesión.");
        }
    }

    @Override
    public RespuestaLoginDto<Void> cerrarSesion() {
        Jwt jwt = TokenUtil.obtenerTokenActual();
        if (jwt != null) listaNegra.revocar(jwt.getId(), jwt.getExpiresAt());
        return exito("Sesión cerrada.", null);
    }

    @Override
    public RespuestaLoginDto<PerfilDto> consultarPerfil() {
        try {
            CuentaProjection c = cuentaQuePuedeEntrar(TokenUtil.obtenerUsuarioDelToken());
            return exito("Consulta exitosa.", PerfilDto.builder()
                    .usuario(c.getCveCuenta()).nombreCompleto(c.getNomCuenta()).correo(c.getRefCorreo())
                    .cveRol(c.getCveRol()).desRol(c.getDesRol()).build());
        } catch (IntentionalException ie) {
            return error(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "No fue posible consultar el perfil.");
        }
    }

    @Override
    public RespuestaLoginDto<ModoDto> consultarModo() {
        return exito("Consulta exitosa.", new ModoDto(modo.valor(), modo.isLocal()));
    }

    @Override
    public RespuestaLoginDto<Void> registrar(RegistroSolicitudDto solicitud) {
        try {
            soloLocal();
            if (solicitud == null) throw IntentionalException.badRequest("Faltan tus datos.");
            String usuario = normalizarCuenta(solicitud.getUsuario());
            String nombre = solicitud.getNombreCompleto() == null ? "" : solicitud.getNombreCompleto().trim();
            if (nombre.isEmpty() || nombre.length() > 150) throw IntentionalException.badRequest("Escribe tu nombre completo (hasta 150 caracteres).");
            String correo = CuentaServiceImpl.normalizarCorreo(solicitud.getCorreo());
            ContrasenasLocales.validarPolitica(solicitud.getPassword());
            Integer idRol = cuentaRepository.idRolVigente(ROL_REGISTRO).orElseThrow();
            transaccion.executeWithoutResult(estado -> {
                CuentaEntity c = cuentaRepository.findByCveCuenta(usuario).orElse(null);
                Instant ahora = Instant.now();
                if (c != null && c.getStpBaja() == null)
                    throw new RegistroRechazado(IntentionalException.conflict("Ya existe una cuenta con ese usuario. Si no recuerdas tu contraseña, pide a tu jefe de área que la restablezca."));
                boolean reactivada = c != null;
                if (c == null) {
                    c = new CuentaEntity();
                    c.setCveCuenta(usuario);
                    c.setCveUsuarioAlta(usuario);
                    c.setStpAlta(ahora);
                } else {
                    c.setStpBaja(null);
                    c.setCveUsuarioBaja(null);
                    c.setStpModifica(ahora);
                    c.setCveUsuarioModifica(usuario);
                }
                c.setNomCuenta(nombre);
                c.setRefCorreo(correo);
                c.setIdRol(idRol);
                c.setIndPendiente(true);
                Long id = cuentaRepository.saveAndFlush(c).getIdCuenta();
                // Igual que el alta del jefe: la cuenta reactivada no hereda una contraseña del Instituto.
                if (reactivada) conexionRepository.darDeBajaPorCuenta(id, usuario, ahora);
                try {
                    contrasenas.establecer(id, solicitud.getPassword(), false, usuario);
                } catch (IntentionalException e) {
                    throw new RegistroRechazado(e);
                }
            });
            log.info("Solicitud de cuenta de {}", usuario);
            return exito("Tu solicitud quedó registrada. Tu jefe de área debe aprobarla en Cuentas; después entra con tu usuario y tu contraseña.", null);
        } catch (RegistroRechazado r) {
            return error(r.causa);
        } catch (IntentionalException ie) {
            return error(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "No fue posible registrar tu solicitud. Intenta más tarde.");
        }
    }

    @Override
    public RespuestaLoginDto<TokenDto> cambiarContrasena(CambioContrasenaDto solicitud) {
        try {
            soloLocal();
            if (solicitud == null || solicitud.getPasswordActual() == null || solicitud.getPasswordActual().isBlank())
                throw IntentionalException.badRequest("Escribe tu contraseña actual.");
            ContrasenasLocales.validarPolitica(solicitud.getPasswordNueva());
            if (solicitud.getPasswordNueva().equals(solicitud.getPasswordActual()))
                throw IntentionalException.badRequest("La contraseña nueva debe ser distinta de la actual.");
            CuentaProjection cuenta = cuentaQuePuedeEntrar(TokenUtil.obtenerUsuarioDelToken());
            ContrasenasLocales.Verificacion v = contrasenas.verificar(cuenta.getIdCuenta(), solicitud.getPasswordActual());
            if (v.resultado() == ContrasenasLocales.Resultado.BLOQUEADO)
                throw new IntentionalException("Tu cuenta se bloqueó por intentos fallidos. Espera 15 minutos o pide a tu jefe de área que restablezca tu contraseña.",
                        HttpStatus.UNAUTHORIZED, "USUARIO_BLOQUEADO");
            if (v.resultado() != ContrasenasLocales.Resultado.VALIDO)
                throw new IntentionalException("La contraseña actual no es correcta.", HttpStatus.BAD_REQUEST, "CONTRASENA_ACTUAL_INVALIDA");
            transaccion.executeWithoutResult(estado -> {
                try {
                    contrasenas.establecer(cuenta.getIdCuenta(), solicitud.getPasswordNueva(), false, cuenta.getCveCuenta());
                } catch (IntentionalException e) {
                    throw new RegistroRechazado(e);
                }
            });
            // El token con que llego (quiza sin roles por ser temporal) se revoca; el nuevo ya trae roles.
            Jwt jwt = TokenUtil.obtenerTokenActual();
            if (jwt != null) listaNegra.revocar(jwt.getId(), jwt.getExpiresAt());
            log.info("Cambio de contrasena de {}", cuenta.getCveCuenta());
            return exito("Tu contraseña se cambió.", emisor.emitirPar(cuenta, false));
        } catch (RegistroRechazado r) {
            return error(r.causa);
        } catch (IntentionalException ie) {
            return error(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "No fue posible cambiar tu contraseña. Intenta más tarde.");
        }
    }

    private RespuestaLoginDto<TokenDto> iniciarSesionLocal(String usuario, String contrasena) throws IntentionalException {
        Optional<CuentaProjection> encontrada = cuentaRepository.consultarPorUsuario(usuario);
        ContrasenasLocales.Verificacion v = contrasenas.verificar(encontrada.map(CuentaProjection::getIdCuenta).orElse(null), contrasena);
        switch (v.resultado()) {
            case VALIDO -> { }
            case BLOQUEADO -> throw new IntentionalException(
                    "Tu cuenta se bloqueó por " + ContrasenasLocales.MAX_INTENTOS + " intentos fallidos. Espera 15 minutos o pide a tu jefe de área que restablezca tu contraseña.",
                    HttpStatus.UNAUTHORIZED, "USUARIO_BLOQUEADO");
            default -> throw new IntentionalException("Usuario o contraseña incorrectos.", HttpStatus.UNAUTHORIZED, "CREDENCIALES_INVALIDAS");
        }
        CuentaProjection cuenta = cuentaQuePuedeEntrar(usuario);
        cuentaRepository.registrarAcceso(cuenta.getIdCuenta());
        log.info("Inicio de sesion de {}{}", usuario, v.debeCambiar() ? " (contrasena temporal)" : "");
        return exito(v.debeCambiar() ? "Cambia tu contraseña temporal para continuar." : "Inicio de sesión exitoso.",
                emisor.emitirPar(cuenta, v.debeCambiar()));
    }

    /** En el modo local, si la contrasena sigue siendo temporal (alta o restablecimiento). */
    private boolean debeCambiar(CuentaProjection cuenta) {
        return modo.isLocal() && contrasenas.debeCambiar(cuenta.getIdCuenta());
    }

    private void soloLocal() throws IntentionalException {
        if (!modo.isLocal())
            throw new IntentionalException("SICE usa tu cuenta de red: la contraseña la administra Mesa de Servicio.", HttpStatus.NOT_FOUND, "NO_DISPONIBLE");
    }

    /** Para salir de un TransactionTemplate con un error de negocio y que la transaccion se revierta. */
    private static final class RegistroRechazado extends RuntimeException {
        private final transient IntentionalException causa;

        RegistroRechazado(IntentionalException causa) {
            super(causa.getMessage(), null, false, false);
            this.causa = causa;
        }
    }

    /** Minusculas y sin dominio. Rechaza DOMINIO\\usuario y usuario@dominio con un mensaje que explica que escribir. */
    /** Para el registro local: el usuario no tiene por que ser de red, pero sigue la misma forma. */
    static String normalizarCuenta(String usuario) throws IntentionalException {
        String u = usuario == null ? "" : usuario.trim().toLowerCase(Locale.ROOT);
        if (!USUARIO.matcher(u).matches())
            throw IntentionalException.badRequest("El usuario admite minúsculas, números, punto, guion y guion bajo, por ejemplo nombre.apellido.");
        return u;
    }

    static String normalizar(String usuario) throws IntentionalException {
        String u = usuario == null ? "" : usuario.trim().toLowerCase(Locale.ROOT);
        if (!USUARIO.matcher(u).matches())
            throw IntentionalException.badRequest("Escribe tu usuario de red sin dominio, por ejemplo nombre.apellido.");
        return u;
    }

    private CuentaProjection cuentaQuePuedeEntrar(String usuario) throws IntentionalException {
        Optional<CuentaProjection> cuenta = usuario == null ? Optional.empty() : cuentaRepository.consultarPorUsuario(usuario);
        if (cuenta.isEmpty())
            throw new IntentionalException("Tu usuario de red no tiene cuenta en SICE. Pide el alta a tu jefe de área.",
                    HttpStatus.FORBIDDEN, "CUENTA_NO_REGISTRADA");
        if (Boolean.TRUE.equals(cuenta.get().getIndPendiente()))
            throw new IntentionalException("Tu cuenta de SICE espera la aprobación de tu jefe de área.",
                    HttpStatus.FORBIDDEN, "CUENTA_PENDIENTE");
        return cuenta.get();
    }

    private static <T> RespuestaLoginDto<T> exito(String mensaje, T respuesta) {
        return RespuestaLoginDto.<T>builder().mensaje(mensaje).respuesta(respuesta).estatus(true).code(200).build();
    }

    private static <T> RespuestaLoginDto<T> error(IntentionalException ie) {
        return error(ie.getStatus(), ie.getMessage());
    }

    private static <T> RespuestaLoginDto<T> error(HttpStatus status, String mensaje) {
        return RespuestaLoginDto.<T>builder().mensaje(mensaje).respuesta(null).estatus(false).code(status.value()).build();
    }
}
