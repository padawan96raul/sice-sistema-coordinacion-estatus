package mx.gob.imss.mssice.proyectos.repository;

import java.util.List;
import mx.gob.imss.mssice.proyectos.entity.IntegranteEntity;
import mx.gob.imss.mssice.proyectos.projection.IntegranteProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface IntegranteRepository extends JpaRepository<IntegranteEntity, Long> {

    List<IntegranteEntity> findByIdProyectoAndStpBajaIsNull(Long idProyecto);

    @Query(nativeQuery = true, value = """
            SELECT n.nom_integrante AS "nomIntegrante", n.ref_correo AS "refCorreo"
            FROM sicet_integrante n
            WHERE n.id_proyecto = :idProyecto AND n.stp_baja IS NULL AND n.ind_copia
            ORDER BY n.nom_integrante, n.id_integrante
            """)
    List<IntegranteProjection> consultarVigentes(@Param("idProyecto") Long idProyecto);

    /** Cuentas vigentes y aprobadas con correo, menos la de quien pregunta: el equipo que se puede poner en copia. */
    @Query(nativeQuery = true, value = """
            SELECT c.nom_cuenta AS "nomIntegrante", c.ref_correo AS "refCorreo"
            FROM sicet_cuenta c
            WHERE c.stp_baja IS NULL AND NOT c.ind_pendiente AND c.ref_correo IS NOT NULL AND c.cve_cuenta <> :yo
            ORDER BY c.nom_cuenta, c.id_cuenta
            """)
    List<IntegranteProjection> equipo(@Param("yo") String yo);

    /** Baja de los vigentes del proyecto, en la misma transacción que la baja del proyecto. Devuelve cuántos. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            UPDATE sicet_integrante SET stp_baja = :ahora, cve_usuario_baja = :usuario
             WHERE id_proyecto = :idProyecto AND stp_baja IS NULL
            """)
    int darDeBajaPorProyecto(@Param("idProyecto") Long idProyecto, @Param("usuario") String usuario, @Param("ahora") java.time.Instant ahora);
}
