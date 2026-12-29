package mx.gob.imss.mssice.envios.repository;

import java.time.Instant;
import java.util.Optional;
import mx.gob.imss.mssice.envios.entity.EnvioEntity;
import mx.gob.imss.mssice.envios.projection.ConexionCorreoProjection;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * La cuenta del Instituto de la persona dueña del proyecto (la escribe mssice-cuentas). Aquí solo se lee y se marcan el
 * rechazo del servidor de correo y el último uso, cada uno en su propia transacción.
 */
public interface ConexionCorreoRepository extends Repository<EnvioEntity, Long> {

    @Query(nativeQuery = true, value = """
            SELECT ci.ref_usuario AS "refUsuario", ci.ref_cifrado AS "refCifrado",
                   (ci.stp_rechazo_tfs IS NOT NULL OR ci.stp_rechazo_correo IS NOT NULL) AS "indRechazada"
            FROM sicet_conexion_institucional ci
            JOIN sicet_cuenta c ON c.id_cuenta = ci.id_cuenta
            WHERE c.cve_cuenta = :cveCuenta AND c.stp_baja IS NULL AND ci.stp_baja IS NULL
            """)
    Optional<ConexionCorreoProjection> deCuenta(@Param("cveCuenta") String cveCuenta);

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_conexion_institucional SET stp_rechazo_correo = :ahora
             WHERE id_cuenta = (SELECT id_cuenta FROM sicet_cuenta WHERE cve_cuenta = :cveCuenta)
               AND ref_cifrado = :refCifrado
            """)
    int marcarRechazo(@Param("cveCuenta") String cveCuenta, @Param("refCifrado") String refCifrado, @Param("ahora") Instant ahora);

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_conexion_institucional SET stp_ultimo_uso = :ahora, stp_rechazo_correo = NULL
             WHERE id_cuenta = (SELECT id_cuenta FROM sicet_cuenta WHERE cve_cuenta = :cveCuenta)
            """)
    int marcarUso(@Param("cveCuenta") String cveCuenta, @Param("ahora") Instant ahora);
}
