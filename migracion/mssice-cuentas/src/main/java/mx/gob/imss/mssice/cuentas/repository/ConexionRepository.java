package mx.gob.imss.mssice.cuentas.repository;

import java.time.Instant;
import java.util.Optional;
import mx.gob.imss.mssice.cuentas.entity.ConexionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ConexionRepository extends JpaRepository<ConexionEntity, Long> {
    Optional<ConexionEntity> findByIdCuenta(Long idCuenta);

    /**
     * Protocolo de seguridad al dar de baja una cuenta (decisión del 28/12/2026): la conexión se da de baja y la contraseña
     * cifrada se borra. El usuario de la aplicación no borra filas (BD-USR-02); el CHECK de V5 impide dejar el secreto.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            UPDATE sicet_conexion_institucional
               SET stp_baja = :ahora, cve_usuario_baja = :usuario, ref_cifrado = NULL,
                   stp_rechazo_tfs = NULL, stp_rechazo_correo = NULL
             WHERE id_cuenta = :idCuenta AND stp_baja IS NULL
            """)
    int darDeBajaPorCuenta(@Param("idCuenta") Long idCuenta, @Param("usuario") String usuario, @Param("ahora") Instant ahora);
}
