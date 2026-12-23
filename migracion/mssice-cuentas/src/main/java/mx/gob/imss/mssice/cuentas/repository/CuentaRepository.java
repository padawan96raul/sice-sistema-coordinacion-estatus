package mx.gob.imss.mssice.cuentas.repository;

import java.util.Optional;
import mx.gob.imss.mssice.cuentas.entity.CuentaEntity;
import mx.gob.imss.mssice.cuentas.projection.CuentaProjection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Consultas nativas con projection (cruzan cuenta y rol). El esquema viaja en la URL (currentSchema). */
@Repository
public interface CuentaRepository extends JpaRepository<CuentaEntity, Long> {

    String SELECT_CUENTA = """
            SELECT c.id_cuenta          AS "idCuenta",
                   c.cve_cuenta         AS "cveCuenta",
                   c.nom_cuenta         AS "nomCuenta",
                   c.ref_correo         AS "refCorreo",
                   r.cve_rol            AS "cveRol",
                   r.des_rol            AS "desRol",
                   c.ind_pendiente      AS "indPendiente",
                   c.stp_ultimo_acceso  AS "stpUltimoAcceso",
                   c.stp_baja           AS "stpBaja"
            FROM sicet_cuenta c
            JOIN sicec_rol r ON r.id_rol = c.id_rol
            """;

    String FILTRO_LISTADO = """
            WHERE c.stp_baja IS NULL
              AND (CAST(:busqueda AS TEXT) IS NULL
                   OR c.cve_cuenta ILIKE CONCAT('%', CAST(:busqueda AS TEXT), '%')
                   OR c.nom_cuenta ILIKE CONCAT('%', CAST(:busqueda AS TEXT), '%'))
            """;

    /** Primero las pendientes de aprobar, luego por nombre. */
    @Query(nativeQuery = true,
            value = SELECT_CUENTA + FILTRO_LISTADO + " ORDER BY c.ind_pendiente DESC, c.nom_cuenta, c.id_cuenta",
            countQuery = "SELECT COUNT(1) FROM sicet_cuenta c " + FILTRO_LISTADO)
    Page<CuentaProjection> buscar(@Param("busqueda") String busqueda, Pageable pageable);

    @Query(nativeQuery = true, value = SELECT_CUENTA + " WHERE c.id_cuenta = :idCuenta AND c.stp_baja IS NULL")
    Optional<CuentaProjection> consultarVigente(@Param("idCuenta") Long idCuenta);

    /** La vigente por usuario de red: la que puede entrar si no esta pendiente. */
    @Query(nativeQuery = true, value = SELECT_CUENTA + " WHERE c.cve_cuenta = :cveCuenta AND c.stp_baja IS NULL")
    Optional<CuentaProjection> consultarPorUsuario(@Param("cveCuenta") String cveCuenta);

    /** Con o sin baja: cve_cuenta es unico en toda la tabla, asi que un alta repetida reactiva la de baja. */
    Optional<CuentaEntity> findByCveCuenta(String cveCuenta);

    @Query(nativeQuery = true, value = "SELECT r.id_rol FROM sicec_rol r WHERE r.cve_rol = :cveRol AND r.stp_baja IS NULL")
    Optional<Integer> idRolVigente(@Param("cveRol") String cveRol);

    /** No es una modificacion de la cuenta: no toca cve_usuario_modifica ni stp_modifica. */
    @Modifying
    @Transactional
    @Query(nativeQuery = true, value = "UPDATE sicet_cuenta SET stp_ultimo_acceso = CURRENT_TIMESTAMP WHERE id_cuenta = :idCuenta")
    int registrarAcceso(@Param("idCuenta") Long idCuenta);
}
