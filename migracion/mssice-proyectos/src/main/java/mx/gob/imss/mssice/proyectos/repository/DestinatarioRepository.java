package mx.gob.imss.mssice.proyectos.repository;

import java.util.List;
import mx.gob.imss.mssice.proyectos.entity.DestinatarioEntity;
import mx.gob.imss.mssice.proyectos.projection.DestinatarioProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface DestinatarioRepository extends JpaRepository<DestinatarioEntity, Long> {

    /** Nivel 1: los vigentes de un proyecto, para darlos de baja al reemplazarlos. */
    List<DestinatarioEntity> findByIdProyectoAndStpBajaIsNull(Long idProyecto);

    @Query(nativeQuery = true, value = """
            SELECT t.cve_tipo_destinatario AS "cveTipoDestinatario",
                   d.nom_destinatario      AS "nomDestinatario",
                   d.ref_correo            AS "refCorreo"
            FROM sicet_destinatario d
            JOIN sicec_tipo_destinatario t ON t.id_tipo_destinatario = d.id_tipo_destinatario
            WHERE d.id_proyecto = :idProyecto AND d.stp_baja IS NULL
            ORDER BY t.num_orden, d.num_orden, d.id_destinatario
            """)
    List<DestinatarioProjection> consultarVigentes(@Param("idProyecto") Long idProyecto);

    /** Baja de los vigentes del proyecto, en la misma transacción que la baja del proyecto. Devuelve cuántos. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            UPDATE sicet_destinatario SET stp_baja = :ahora, cve_usuario_baja = :usuario
             WHERE id_proyecto = :idProyecto AND stp_baja IS NULL
            """)
    int darDeBajaPorProyecto(@Param("idProyecto") Long idProyecto, @Param("usuario") String usuario, @Param("ahora") java.time.Instant ahora);
}
