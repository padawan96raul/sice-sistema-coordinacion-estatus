package mx.gob.imss.mssice.tfs.service.implement;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.tfs.conexion.CifradorConexion;
import mx.gob.imss.mssice.tfs.dto.ResultadoCargaDto;
import mx.gob.imss.mssice.tfs.importacion.ElementoTfs;
import mx.gob.imss.mssice.tfs.projection.ConexionTfsProjection;
import mx.gob.imss.mssice.tfs.projection.ProyectoTfsProjection;
import mx.gob.imss.mssice.tfs.repository.ConexionTfsRepository;
import mx.gob.imss.mssice.tfs.tfs.ClienteTfs;
import mx.gob.imss.mssice.tfs.tfs.CredencialTfs;
import mx.gob.imss.mssice.tfs.tfs.ErrorTfs;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Lee la consulta de hallazgos de TFS y la guarda. Lo usan el botón «Sincronizar» (con el usuario del token) y el
 * programador (con el usuario «programador»). Sin transacción: la llamada a TFS puede tardar; lo que se guarda va en
 * AplicadorItems, y un error de la consulta queda en des_error_sync sin tocar los elementos anteriores.
 *
 * <p>Entra a TFS con la cuenta del Instituto de la persona dueña del proyecto, si la capturó en «Mi conexión» (decisión
 * del 22/12/2026); si no, con el token de la cuenta de servicio. Cuando TFS rechaza la contraseña, lo marca para que
 * SICE se la pida otra vez (en el Instituto cambia cada mes).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SincronizadorTfs {

    private final ClienteTfs clienteTfs;
    private final AplicadorItems aplicador;
    private final ConexionTfsRepository conexiones;
    private final CifradorConexion cifrador;

    public ResultadoCargaDto sincronizar(ProyectoTfsProjection p, String usuario) throws ErrorTfs {
        List<ElementoTfs> items;
        Optional<ConexionTfsProjection> guardada = conexiones.deCuenta(p.getCveCuenta());
        CredencialTfs credencial = null;
        try {
            credencial = credencial(guardada);
            items = clienteTfs.consultar(p.getRefConsultaUrl(), credencial);
        } catch (ErrorTfs e) {
            // Solo si se acaba de probar: una ya marcada no se vuelve a marcar (el motivo puede ser del correo). Y solo si sigue
            // guardada la misma: si la persona la cambió mientras TFS contestaba, la nueva no queda como rechazada.
            if (ClienteTfs.RECHAZADA.equals(e.getErrorCode()) && guardada.isPresent() && !rechazada(guardada.get()))
                conexiones.marcarRechazo(p.getCveCuenta(), guardada.get().getRefCifrado(), Instant.now());
            aplicador.registrarError(p.getIdProyecto(), "Consulta: " + e.getMessage());
            throw e;
        }
        if (credencial != null) conexiones.marcarUso(p.getCveCuenta(), Instant.now());
        ResultadoCargaDto r = aplicador.aplicar(p, "hallazgo", items, usuario);
        r.setNomOrigen(credencial != null ? "TFS (cuenta de " + credencial.usuario() + ")" : "TFS (cuenta de servicio)");
        return r;
    }

    private CredencialTfs credencial(Optional<ConexionTfsProjection> c) {
        if (c.isEmpty()) return null;
        if (rechazada(c.get())) {
            // TFS o el correo ya la rechazaron: probarla otra vez (el programador, cada periodo) sumaría intentos fallidos y
            // el Directorio Activo puede bloquear la cuenta. No se llama a TFS hasta que la persona la cambie.
            throw new ErrorTfs("Tu contraseña del Instituto fue rechazada y no la has actualizado. Escríbela otra vez en «Mi conexión»; "
                    + "mientras tanto SICE no la vuelve a probar, para no bloquear tu cuenta.", HttpStatus.CONFLICT, ClienteTfs.RECHAZADA);
        }
        try {
            return new CredencialTfs(c.get().getRefUsuario(), cifrador.descifrar(c.get().getRefCifrado()));
        } catch (IllegalStateException e) {
            // La llave cambió o el texto se alteró: se pide otra vez, como un rechazo.
            log.warn("No se pudo descifrar la conexión de una cuenta: {}", e.getMessage());
            throw new ErrorTfs("SICE no pudo leer tu contraseña guardada. Escríbela otra vez en «Mi conexión».",
                    HttpStatus.CONFLICT, ClienteTfs.RECHAZADA);
        }
    }

    private static boolean rechazada(ConexionTfsProjection c) {
        return Boolean.TRUE.equals(c.getIndRechazada());
    }
}
