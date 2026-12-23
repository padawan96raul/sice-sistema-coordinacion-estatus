package mx.gob.imss.mssice.proyectos.repository;

import java.util.Optional;
import mx.gob.imss.mssice.proyectos.entity.ProyectoEntity;
import mx.gob.imss.mssice.proyectos.projection.ProyectoProjection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Lectura nativa con projection porque cruza cuenta y catalogos y cuenta destinatarios (nivel 3).
 * El esquema viaja en la URL (currentSchema), por eso las tablas van sin prefijo de esquema.
 * Estas consultas se prueban contra PostgreSQL real (ProyectoRepositoryPostgresTest).
 */
@Repository
public interface ProyectoRepository extends JpaRepository<ProyectoEntity, Long> {

    String SELECT_PROYECTO = """
            SELECT p.id_proyecto            AS "idProyecto",
                   p.nom_proyecto           AS "nomProyecto",
                   c.cve_cuenta             AS "cveCuenta",
                   c.nom_cuenta             AS "nomCuenta",
                   p.nom_destinatario       AS "nomDestinatario",
                   p.des_asunto             AS "desAsunto",
                   s.cve_saludo             AS "cveSaludo",
                   p.des_intro              AS "desIntro",
                   p.des_cierre             AS "desCierre",
                   p.ref_hora_envio         AS "refHoraEnvio",
                   p.ind_pausado            AS "indPausado",
                   a.cve_agrupacion_caso    AS "cveAgrupacionCaso",
                   (SELECT COUNT(1) FROM sicet_destinatario d
                     WHERE d.id_proyecto = p.id_proyecto AND d.stp_baja IS NULL)::integer AS "numDestinatarios",
                   p.stp_alta               AS "stpAlta",
                   (SELECT string_agg(ds.cve_dia_semana, ',' ORDER BY ds.num_orden)
                      FROM sicet_dia_envio e
                      JOIN sicec_tipo_envio te ON te.id_tipo_envio = e.id_tipo_envio AND te.cve_tipo_envio = 'semanal'
                      JOIN sicec_dia_semana ds ON ds.id_dia_semana = e.id_dia_semana
                     WHERE e.id_proyecto = p.id_proyecto AND e.stp_baja IS NULL) AS "refDiasEnvio"
            FROM sicet_proyecto p
            JOIN sicet_cuenta c          ON c.id_cuenta = p.id_cuenta
            JOIN sicec_saludo s          ON s.id_saludo = p.id_saludo
            JOIN sicec_agrupacion_caso a ON a.id_agrupacion_caso = p.id_agrupacion_caso
            """;

    String FILTRO_LISTADO = """
            WHERE p.stp_baja IS NULL
              AND (CAST(:cveCuenta AS TEXT) IS NULL OR c.cve_cuenta = CAST(:cveCuenta AS TEXT))
              AND (CAST(:busqueda AS TEXT) IS NULL
                   OR p.nom_proyecto ILIKE CONCAT('%', CAST(:busqueda AS TEXT), '%'))
            """;

    /** Como la 4.13: primero los activos, luego por nombre. Con cveCuenta nulo trae los de todos (jefe). */
    @Query(nativeQuery = true,
            value = SELECT_PROYECTO + FILTRO_LISTADO + " ORDER BY p.ind_pausado, p.nom_proyecto, p.id_proyecto",
            countQuery = """
                    SELECT COUNT(1)
                    FROM sicet_proyecto p
                    JOIN sicet_cuenta c ON c.id_cuenta = p.id_cuenta
                    """ + FILTRO_LISTADO)
    Page<ProyectoProjection> buscar(@Param("cveCuenta") String cveCuenta,
                                    @Param("busqueda") String busqueda,
                                    Pageable pageable);

    @Query(nativeQuery = true, value = SELECT_PROYECTO + " WHERE p.stp_baja IS NULL AND p.id_proyecto = :idProyecto")
    Optional<ProyectoProjection> consultarPorId(@Param("idProyecto") Long idProyecto);

    /** Nivel 1: la entidad vigente, para editarla. */
    Optional<ProyectoEntity> findByIdProyectoAndStpBajaIsNull(Long idProyecto);

    @Query(nativeQuery = true,
            value = "SELECT c.id_cuenta FROM sicet_cuenta c WHERE c.cve_cuenta = :cveCuenta AND c.stp_baja IS NULL")
    Optional<Long> idCuentaVigente(@Param("cveCuenta") String cveCuenta);

    @Query(nativeQuery = true,
            value = "SELECT c.cve_cuenta FROM sicet_cuenta c WHERE c.id_cuenta = :idCuenta")
    Optional<String> cveCuenta(@Param("idCuenta") Long idCuenta);

    @Query(nativeQuery = true,
            value = "SELECT s.id_saludo FROM sicec_saludo s WHERE s.cve_saludo = :cve AND s.stp_baja IS NULL")
    Optional<Integer> idSaludo(@Param("cve") String cve);

    @Query(nativeQuery = true, value = """
            SELECT a.id_agrupacion_caso FROM sicec_agrupacion_caso a
            WHERE a.cve_agrupacion_caso = :cve AND a.stp_baja IS NULL
            """)
    Optional<Integer> idAgrupacionCaso(@Param("cve") String cve);

    @Query(nativeQuery = true, value = """
            SELECT t.id_tipo_destinatario FROM sicec_tipo_destinatario t
            WHERE t.cve_tipo_destinatario = :cve AND t.stp_baja IS NULL
            """)
    Optional<Integer> idTipoDestinatario(@Param("cve") String cve);
}
