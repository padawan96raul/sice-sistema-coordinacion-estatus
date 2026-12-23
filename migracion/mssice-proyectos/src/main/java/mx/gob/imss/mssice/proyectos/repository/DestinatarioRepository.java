package mx.gob.imss.mssice.proyectos.repository;

import java.util.List;
import mx.gob.imss.mssice.proyectos.entity.DestinatarioEntity;
import mx.gob.imss.mssice.proyectos.projection.DestinatarioProjection;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
