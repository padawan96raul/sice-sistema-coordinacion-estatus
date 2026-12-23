package mx.gob.imss.mssice.tfs.repository;

import java.time.Instant;
import java.util.List;
import mx.gob.imss.mssice.tfs.entity.ItemTfsEntity;
import mx.gob.imss.mssice.tfs.projection.ConteoTipoProjection;
import mx.gob.imss.mssice.tfs.projection.ItemTfsProjection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ItemTfsRepository extends JpaRepository<ItemTfsEntity, Long> {

    /** «Borrar y reinsertar» de la 4.13 como baja lógica (los DELETE pasan a stp_baja, plan-migracion.md). */
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_item_tfs SET stp_baja = :ahora, cve_usuario_baja = :usuario
             WHERE id_proyecto = :idProyecto AND id_tipo_item_tfs = :idTipo AND stp_baja IS NULL
            """)
    int darDeBajaPorTipo(@Param("idProyecto") Long idProyecto, @Param("idTipo") Integer idTipo,
                         @Param("ahora") Instant ahora, @Param("usuario") String usuario);

    String SELECT_ITEM = """
            SELECT i.id_item_tfs        AS "idItemTfs",
                   t.cve_tipo_item_tfs  AS "cveTipoItemTfs",
                   i.num_item_tfs       AS "numItemTfs",
                   i.des_titulo         AS "desTitulo",
                   i.tip_work_item_tfs  AS "tipWorkItemTfs",
                   i.nom_estado_tfs     AS "nomEstadoTfs",
                   i.nom_asignado       AS "nomAsignado",
                   i.nom_severidad      AS "nomSeveridad",
                   i.nom_prioridad      AS "nomPrioridad",
                   i.nom_area           AS "nomArea",
                   i.des_etiquetas      AS "desEtiquetas",
                   i.nom_iteracion      AS "nomIteracion",
                   i.stp_creado_tfs     AS "stpCreadoTfs",
                   i.stp_modificado_tfs AS "stpModificadoTfs",
                   i.ref_url            AS "refUrl"
            FROM sicet_item_tfs i
            JOIN sicec_tipo_item_tfs t ON t.id_tipo_item_tfs = i.id_tipo_item_tfs
            """;

    String FILTRO = """
            WHERE i.id_proyecto = :idProyecto AND i.stp_baja IS NULL
              AND (CAST(:tipo AS TEXT) IS NULL OR t.cve_tipo_item_tfs = CAST(:tipo AS TEXT))
            """;

    @Query(nativeQuery = true, value = SELECT_ITEM + FILTRO + " ORDER BY t.num_orden, i.num_item_tfs",
            countQuery = "SELECT COUNT(1) FROM sicet_item_tfs i JOIN sicec_tipo_item_tfs t ON t.id_tipo_item_tfs = i.id_tipo_item_tfs " + FILTRO)
    Page<ItemTfsProjection> buscar(@Param("idProyecto") Long idProyecto, @Param("tipo") String tipo, Pageable pageable);

    /** Un renglón por tipo del catálogo, aunque no tenga elementos (la pantalla muestra los cuatro). */
    @Query(nativeQuery = true, value = """
            SELECT t.cve_tipo_item_tfs                           AS "cveTipoItemTfs",
                   t.des_tipo_item_tfs                           AS "desTipoItemTfs",
                   COUNT(i.id_item_tfs)::integer                 AS "numElementos",
                   MAX(i.stp_alta)                               AS "stpUltimaCarga"
            FROM sicec_tipo_item_tfs t
            LEFT JOIN sicet_item_tfs i ON i.id_tipo_item_tfs = t.id_tipo_item_tfs
                                      AND i.id_proyecto = :idProyecto AND i.stp_baja IS NULL
            WHERE t.stp_baja IS NULL
            GROUP BY t.id_tipo_item_tfs, t.cve_tipo_item_tfs, t.des_tipo_item_tfs, t.num_orden
            ORDER BY t.num_orden
            """)
    List<ConteoTipoProjection> contarPorTipo(@Param("idProyecto") Long idProyecto);
}
