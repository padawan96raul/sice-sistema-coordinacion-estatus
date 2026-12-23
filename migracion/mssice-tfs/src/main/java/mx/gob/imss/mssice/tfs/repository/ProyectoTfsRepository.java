package mx.gob.imss.mssice.tfs.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import mx.gob.imss.mssice.tfs.entity.ItemTfsEntity;
import mx.gob.imss.mssice.tfs.projection.ProyectoTfsProjection;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Lo que este micro lee y escribe de sicet_proyecto y de los catálogos. El proyecto es de mssice-proyectos:
 * aquí solo se tocan sus columnas de TFS. Las tablas van sin esquema (viaja en currentSchema).
 */
public interface ProyectoTfsRepository extends Repository<ItemTfsEntity, Long> {

    @Query(nativeQuery = true, value = """
            SELECT p.id_proyecto          AS "idProyecto",
                   p.nom_proyecto         AS "nomProyecto",
                   c.cve_cuenta           AS "cveCuenta",
                   p.ref_consulta_url     AS "refConsultaUrl",
                   p.ref_enlace_tfs       AS "refEnlaceTfs",
                   a.cve_agrupacion_caso  AS "cveAgrupacionCaso",
                   p.stp_ultima_sync      AS "stpUltimaSync",
                   p.des_error_sync       AS "desErrorSync"
            FROM sicet_proyecto p
            JOIN sicet_cuenta c          ON c.id_cuenta = p.id_cuenta
            JOIN sicec_agrupacion_caso a ON a.id_agrupacion_caso = p.id_agrupacion_caso
            WHERE p.stp_baja IS NULL AND p.id_proyecto = :idProyecto
            """)
    Optional<ProyectoTfsProjection> consultar(@Param("idProyecto") Long idProyecto);

    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_proyecto
               SET ref_consulta_url = :consulta, ref_enlace_tfs = :enlace,
                   stp_modifica = :ahora, cve_usuario_modifica = :usuario
             WHERE id_proyecto = :idProyecto AND stp_baja IS NULL
            """)
    int guardarConfiguracion(@Param("idProyecto") Long idProyecto, @Param("consulta") String consulta,
                             @Param("enlace") String enlace, @Param("ahora") Instant ahora, @Param("usuario") String usuario);

    /**
     * Bloquea la fila del proyecto hasta el fin de la transacción. Sincronizar (botón o programador) e importar pasan por aquí
     * antes de dar de baja e insertar: así dos cargas del mismo proyecto esperan su turno en vez de chocar con el índice único
     * de elementos vigentes (sicex_bt_item_tfs_n_item_vigente). En READ COMMITTED, la baja que corre después del bloqueo ya ve
     * lo que insertó la carga anterior.
     */
    @Query(nativeQuery = true, value = """
            SELECT id_proyecto FROM sicet_proyecto WHERE id_proyecto = :idProyecto FOR UPDATE
            """)
    Optional<Long> bloquearProyecto(@Param("idProyecto") Long idProyecto);

    /** Estado de la última sincronización. No marca stp_modifica: no es un cambio que haya hecho la persona. */
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_proyecto SET stp_ultima_sync = :ahora, des_error_sync = :error
             WHERE id_proyecto = :idProyecto
            """)
    int registrarSincronizacion(@Param("idProyecto") Long idProyecto, @Param("ahora") Instant ahora, @Param("error") String error);

    @Query(nativeQuery = true, value = """
            SELECT id_tipo_item_tfs FROM sicec_tipo_item_tfs WHERE cve_tipo_item_tfs = :cve AND stp_baja IS NULL
            """)
    Optional<Integer> idTipoItem(@Param("cve") String cve);

    @Query(nativeQuery = true, value = """
            SELECT id_origen_registro FROM sicec_origen_registro WHERE cve_origen_registro = :cve AND stp_baja IS NULL
            """)
    Optional<Integer> idOrigen(@Param("cve") String cve);

    @Query(nativeQuery = true, value = """
            SELECT id_estado_tarea FROM sicec_estado_tarea WHERE cve_estado_tarea = :cve AND stp_baja IS NULL
            """)
    Optional<Integer> idEstadoTarea(@Param("cve") String cve);

    /** Estados de TFS que cuentan un caso como diseñado; sin filas, aplica el parámetro estados_disenado_default. */
    @Query(nativeQuery = true, value = """
            SELECT lower(trim(e.nom_estado_tfs)) FROM sicet_estado_disenado e
             WHERE e.id_proyecto = :idProyecto AND e.stp_baja IS NULL
            """)
    List<String> estadosDisenado(@Param("idProyecto") Long idProyecto);

    @Query(nativeQuery = true, value = """
            SELECT ref_valor FROM sicep_parametro WHERE cve_parametro = 'estados_disenado_default' AND stp_baja IS NULL
            """)
    Optional<String> estadosDisenadoDefault();

    /** Minutos entre sincronizaciones automáticas (tfs_sync_minutos de la 4.13). Sin fila, el programador usa 60. */
    @Query(nativeQuery = true, value = """
            SELECT ref_valor FROM sicep_parametro WHERE cve_parametro = 'tfs_sync_minutos' AND stp_baja IS NULL
            """)
    Optional<String> minutosSincronizacion();

    /**
     * Proyectos que el programador debe sincronizar (revisar_sincronizaciones de la 4.13): no pausados, de una cuenta vigente y
     * aprobada, con URL de consulta, y además
     * <ul>
     *   <li>periódico: si {@code limitePeriodico} no es nulo, nunca sincronizados o sincronizados antes de ese momento; o</li>
     *   <li>antes del envío (ind_sync_antes): hoy les toca el envío semanal ({@code dia}, 0 = lunes), su hora cae entre
     *       {@code horaDesde} (exclusiva) y {@code horaHasta}, no se han enviado hoy y no se sincronizaron después de
     *       {@code limiteAntes}.</li>
     * </ul>
     * Las horas HH:MM se comparan como texto, igual que en el programador de envíos. Primero los que envían pronto (por hora de
     * envío), después los periódicos más atrasados: así un ciclo lento no deja pasar la ventana previa al envío.
     */
    @Query(nativeQuery = true, value = """
            SELECT p.id_proyecto
              FROM sicet_proyecto p
              JOIN sicet_cuenta c ON c.id_cuenta = p.id_cuenta
             WHERE p.stp_baja IS NULL AND NOT p.ind_pausado
               AND c.stp_baja IS NULL AND NOT c.ind_pendiente
               AND p.ref_consulta_url IS NOT NULL AND trim(p.ref_consulta_url) <> ''
               AND (
                    (CAST(:limitePeriodico AS timestamptz) IS NOT NULL
                       AND (p.stp_ultima_sync IS NULL OR p.stp_ultima_sync <= CAST(:limitePeriodico AS timestamptz)))
                 OR (p.ind_sync_antes
                       AND p.ref_hora_envio > :horaDesde AND p.ref_hora_envio <= :horaHasta
                       AND p.fec_ultimo_envio IS DISTINCT FROM :hoy
                       AND (p.stp_ultima_sync IS NULL OR p.stp_ultima_sync <= :limiteAntes)
                       AND EXISTS (SELECT 1
                                     FROM sicet_dia_envio e
                                     JOIN sicec_tipo_envio t ON t.id_tipo_envio = e.id_tipo_envio AND t.cve_tipo_envio = 'semanal'
                                     JOIN sicec_dia_semana d ON d.id_dia_semana = e.id_dia_semana
                                    WHERE e.id_proyecto = p.id_proyecto AND e.stp_baja IS NULL AND d.cve_dia_semana = :dia))
                   )
             ORDER BY CASE WHEN p.ind_sync_antes AND p.ref_hora_envio > :horaDesde AND p.ref_hora_envio <= :horaHasta
                           THEN 0 ELSE 1 END,
                      p.ref_hora_envio, p.stp_ultima_sync NULLS FIRST, p.id_proyecto
            """)
    List<Long> pendientesDeSincronizar(@Param("limitePeriodico") Instant limitePeriodico, @Param("dia") String dia,
                                       @Param("horaDesde") String horaDesde, @Param("horaHasta") String horaHasta,
                                       @Param("hoy") java.time.LocalDate hoy, @Param("limiteAntes") Instant limiteAntes);

    /**
     * Candado del programador: marca la sincronización solo si nadie la marcó después de {@code limite}. Con varios pods, el que
     * actualiza la fila (1) sincroniza y los demás (0) lo saltan. Al terminar, AplicadorItems vuelve a escribir la fecha y el
     * error; si el pod muere a la mitad, el proyecto espera al siguiente periodo.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_proyecto SET stp_ultima_sync = :ahora
             WHERE id_proyecto = :idProyecto AND stp_baja IS NULL
               AND (stp_ultima_sync IS NULL OR stp_ultima_sync <= :limite)
            """)
    int tomarSincronizacion(@Param("idProyecto") Long idProyecto, @Param("ahora") Instant ahora, @Param("limite") Instant limite);

    /** Alta o cambio de un parámetro con su auditoría; si estaba dado de baja, lo reactiva (igual que en mssice-equipo). */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO sicep_parametro AS x (cve_parametro, ref_valor, cve_usuario_alta, stp_alta)
            VALUES (:cve, :valor, :usuario, :ahora)
            ON CONFLICT (cve_parametro) DO UPDATE
               SET ref_valor = EXCLUDED.ref_valor, stp_modifica = EXCLUDED.stp_alta, cve_usuario_modifica = EXCLUDED.cve_usuario_alta,
                   stp_baja = NULL, cve_usuario_baja = NULL
            """)
    int guardarParametro(@Param("cve") String cve, @Param("valor") String valor, @Param("usuario") String usuario,
                         @Param("ahora") Instant ahora);
}
