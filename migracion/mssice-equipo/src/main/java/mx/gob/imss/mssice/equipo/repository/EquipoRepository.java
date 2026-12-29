package mx.gob.imss.mssice.equipo.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import mx.gob.imss.mssice.equipo.entity.EvaluacionEntity;
import mx.gob.imss.mssice.equipo.projection.FiltroProjection;
import mx.gob.imss.mssice.equipo.projection.IncidenciaProjection;
import mx.gob.imss.mssice.equipo.projection.ConexionPendienteProjection;
import mx.gob.imss.mssice.equipo.projection.EnvioNoSalioProjection;
import mx.gob.imss.mssice.equipo.projection.OperativoProjection;
import mx.gob.imss.mssice.equipo.projection.ProyectoEquipoProjection;
import mx.gob.imss.mssice.equipo.projection.SemanaProjection;
import mx.gob.imss.mssice.equipo.projection.CasoHuellaProjection;
import mx.gob.imss.mssice.equipo.projection.TareaHuellaProjection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lecturas del tablero del equipo. En todas, {@code usuario} nulo = el jefe ve a todo el equipo; con valor, solo los
 * proyectos de esa cuenta. {@code cerrados} son los estados de TFS que cuentan como cerrados, en minúsculas y separados
 * por coma (parámetro tfs_estados_cerrados). Los conteos se calculan aquí, cerca de los datos.
 */
public interface EquipoRepository extends Repository<EvaluacionEntity, Long> {

    /** Orden de severidad de la 4.13 (orden_severidad): número inicial, o la palabra; lo demás, 9. */
    String ORDEN_SEVERIDAD = """
            CASE WHEN substring(i.nom_severidad FROM '^\\s*([0-9]+)') IS NOT NULL
                      THEN CAST(substring(i.nom_severidad FROM '^\\s*([0-9]+)') AS integer)
                 ELSE CASE regexp_replace(translate(lower(coalesce(i.nom_severidad, '')), 'áéíóúü', 'aeiouu'), '[^a-z]', '', 'g')
                      WHEN 'critica' THEN 1 WHEN 'critical' THEN 1 WHEN 'bloqueante' THEN 1 WHEN 'blocker' THEN 1
                      WHEN 'alta' THEN 2 WHEN 'high' THEN 2 WHEN 'mayor' THEN 2 WHEN 'major' THEN 2
                      WHEN 'media' THEN 3 WHEN 'medium' THEN 3 WHEN 'moderada' THEN 3
                      WHEN 'baja' THEN 4 WHEN 'low' THEN 4 WHEN 'menor' THEN 4 WHEN 'minor' THEN 4
                      WHEN 'cosmetica' THEN 5 WHEN 'trivial' THEN 5 ELSE 9 END
            END""";

    /** Hallazgos abiertos de proyectos vigentes visibles para el usuario. */
    String ABIERTOS = """
              FROM sicet_item_tfs i
              JOIN sicec_tipo_item_tfs t ON t.id_tipo_item_tfs = i.id_tipo_item_tfs AND t.cve_tipo_item_tfs = 'hallazgo'
              JOIN sicet_proyecto p      ON p.id_proyecto = i.id_proyecto AND p.stp_baja IS NULL
              JOIN sicet_cuenta c        ON c.id_cuenta = p.id_cuenta
             WHERE i.stp_baja IS NULL
               AND lower(btrim(coalesce(i.nom_estado_tfs, ''))) <> ALL (string_to_array(:cerrados, ','))
               AND (CAST(:usuario AS varchar) IS NULL OR c.cve_cuenta = :usuario)
            """;

    String FILTROS_INCIDENCIA = """
               AND (CAST(:cveCuenta AS varchar) IS NULL OR c.cve_cuenta = :cveCuenta)
               AND (CAST(:idProyecto AS bigint) IS NULL OR p.id_proyecto = :idProyecto)
               AND (CAST(:severidad AS varchar) IS NULL OR i.nom_severidad = :severidad)
               AND (CAST(:estado AS varchar) IS NULL OR i.nom_estado_tfs = :estado)
               AND (CAST(:asignado AS varchar) IS NULL OR i.nom_asignado = :asignado)
            """;

    @Query(nativeQuery = true, value = """
            WITH hall AS (
                SELECT i.id_proyecto, count(*) AS total,
                       count(*) FILTER (WHERE lower(btrim(coalesce(i.nom_estado_tfs, ''))) <> ALL (string_to_array(:cerrados, ','))) AS abiertos
                  FROM sicet_item_tfs i JOIN sicec_tipo_item_tfs t ON t.id_tipo_item_tfs = i.id_tipo_item_tfs
                 WHERE i.stp_baja IS NULL AND t.cve_tipo_item_tfs = 'hallazgo'
                 GROUP BY i.id_proyecto),
            hu AS (
                SELECT i.id_proyecto, count(*) AS total,
                       count(*) FILTER (WHERE lower(btrim(coalesce(i.nom_estado_tfs, ''))) = ANY (string_to_array(:cerrados, ','))) AS hechas
                  FROM sicet_item_tfs i JOIN sicec_tipo_item_tfs t ON t.id_tipo_item_tfs = i.id_tipo_item_tfs
                 WHERE i.stp_baja IS NULL AND t.cve_tipo_item_tfs = 'hu'
                 GROUP BY i.id_proyecto),
            cp AS (
                SELECT a.id_proyecto, sum(a.num_identificados) AS identificados, sum(a.num_disenados) AS disenados
                  FROM sicet_avance_caso_area a WHERE a.stp_baja IS NULL GROUP BY a.id_proyecto),
            ta AS (
                SELECT tr.id_proyecto, count(*) AS total, count(*) FILTER (WHERE e.cve_estado_tarea = 'concluido') AS hechas
                  FROM sicet_tarea tr JOIN sicec_estado_tarea e ON e.id_estado_tarea = tr.id_estado_tarea
                 WHERE tr.stp_baja IS NULL GROUP BY tr.id_proyecto),
            iter AS (
                SELECT DISTINCT ON (x.id_proyecto) x.id_proyecto, x.nombre
                  FROM (SELECT i.id_proyecto, btrim(regexp_replace(i.nom_iteracion, '^.*[\\\\/]', '')) AS nombre, count(*) AS n
                          FROM sicet_item_tfs i
                         WHERE i.stp_baja IS NULL AND btrim(coalesce(i.nom_iteracion, '')) <> ''
                         GROUP BY i.id_proyecto, i.nom_iteracion) x
                 WHERE x.nombre <> ''
                 ORDER BY x.id_proyecto, x.n DESC, x.nombre),
            env AS (
                SELECT e.id_proyecto, e.stp_envio, e.id_envio, e.ind_sin_cambios, e.des_asunto, s.cve_estado_envio AS estado,
                       d.cve_disparo_envio AS disparo,
                       row_number() OVER (PARTITION BY e.id_proyecto ORDER BY e.stp_envio DESC, e.id_envio DESC) AS reciente
                  FROM sicet_envio e
                  JOIN sicec_estado_envio s  ON s.id_estado_envio = e.id_estado_envio
                  JOIN sicec_disparo_envio d ON d.id_disparo_envio = e.id_disparo_envio
                 WHERE e.stp_baja IS NULL AND e.id_proyecto IS NOT NULL),
            ult AS (
                SELECT DISTINCT ON (id_proyecto) id_proyecto, stp_envio, ind_sin_cambios, des_asunto
                  FROM env WHERE estado IN ('enviado', 'borrador') AND disparo <> 'prueba_propia'
                 ORDER BY id_proyecto, stp_envio DESC, id_envio DESC),
            res AS (
                SELECT id_proyecto,
                       count(*) FILTER (WHERE reciente <= 10 AND estado = 'error') AS errores,
                       count(*) FILTER (WHERE estado IN ('enviado', 'borrador') AND disparo <> 'prueba_propia'
                                          AND stp_envio >= date_trunc('week', CURRENT_TIMESTAMP)) AS semana
                  FROM env GROUP BY id_proyecto),
            dias AS (
                SELECT de.id_proyecto, string_agg(ds.cve_dia_semana, ',' ORDER BY ds.cve_dia_semana) AS dias
                  FROM sicet_dia_envio de
                  JOIN sicec_tipo_envio te ON te.id_tipo_envio = de.id_tipo_envio AND te.cve_tipo_envio = 'semanal'
                  JOIN sicec_dia_semana ds ON ds.id_dia_semana = de.id_dia_semana
                 WHERE de.stp_baja IS NULL GROUP BY de.id_proyecto)
            SELECT p.id_proyecto AS "idProyecto", p.nom_proyecto AS "nomProyecto", c.cve_cuenta AS "cveCuenta",
                   c.nom_cuenta AS "nomCuenta", p.ind_pausado AS "indPausado", p.ref_hora_envio AS "refHoraEnvio",
                   dias.dias AS "diasSemanal", p.fec_ultimo_envio AS "fecUltimoEnvio", p.cve_huella_envio AS "cveHuellaEnvio",
                   CAST(p.ref_avance AS text) AS "refAvance", p.des_nota AS "desNota",
                   coalesce(nullif(btrim(p.nom_sprint_actual), ''), iter.nombre, 'Sin sprint') AS "nomSprint",
                   CASE WHEN coalesce(hu.total, 0) > 0 THEN 'hu' WHEN coalesce(cp.identificados, 0) > 0 THEN 'cp' ELSE 'tareas' END AS "cveFuenteAvance",
                   CAST(CASE WHEN coalesce(hu.total, 0) > 0 THEN hu.hechas WHEN coalesce(cp.identificados, 0) > 0 THEN cp.disenados
                             ELSE coalesce(ta.hechas, 0) END AS integer) AS "numAvanceHechas",
                   CAST(CASE WHEN coalesce(hu.total, 0) > 0 THEN hu.total WHEN coalesce(cp.identificados, 0) > 0 THEN cp.identificados
                             ELSE coalesce(ta.total, 0) END AS integer) AS "numAvanceTotal",
                   CAST(coalesce(hall.total, 0) AS integer) AS "numHallazgos",
                   CAST(coalesce(hall.abiertos, 0) AS integer) AS "numHallazgosAbiertos",
                   ult.stp_envio AS "stpUltimoEnvio", ult.ind_sin_cambios AS "indUltimoSinCambios", ult.des_asunto AS "desUltimoAsunto",
                   CAST(coalesce(res.errores, 0) AS integer) AS "numErroresRecientes",
                   CAST(coalesce(res.semana, 0) AS integer) AS "numEnviosSemana"
              FROM sicet_proyecto p
              JOIN sicet_cuenta c ON c.id_cuenta = p.id_cuenta
              LEFT JOIN hall ON hall.id_proyecto = p.id_proyecto
              LEFT JOIN hu   ON hu.id_proyecto = p.id_proyecto
              LEFT JOIN cp   ON cp.id_proyecto = p.id_proyecto
              LEFT JOIN ta   ON ta.id_proyecto = p.id_proyecto
              LEFT JOIN iter ON iter.id_proyecto = p.id_proyecto
              LEFT JOIN ult  ON ult.id_proyecto = p.id_proyecto
              LEFT JOIN res  ON res.id_proyecto = p.id_proyecto
              LEFT JOIN dias ON dias.id_proyecto = p.id_proyecto
             WHERE p.stp_baja IS NULL
               AND (CAST(:usuario AS varchar) IS NULL OR c.cve_cuenta = :usuario)
             ORDER BY c.nom_cuenta, p.nom_proyecto
            """)
    List<ProyectoEquipoProjection> proyectos(@Param("usuario") String usuario, @Param("cerrados") String cerrados);

    /** Operativos vigentes (aprobados), con o sin proyectos. */
    @Query(nativeQuery = true, value = """
            SELECT c.cve_cuenta AS "cveCuenta", c.nom_cuenta AS "nomCuenta", c.ref_correo AS "refCorreo"
              FROM sicet_cuenta c JOIN sicec_rol r ON r.id_rol = c.id_rol AND r.cve_rol = 'operativo'
             WHERE c.stp_baja IS NULL AND NOT c.ind_pendiente
               AND (CAST(:usuario AS varchar) IS NULL OR c.cve_cuenta = :usuario)
             ORDER BY c.nom_cuenta
            """)
    List<OperativoProjection> operativos(@Param("usuario") String usuario);

    /**
     * Personas con proyectos activos cuya contraseña del Instituto no sirve: sin capturar (o quitada), rechazada por TFS o el
     * correo, o capturada antes de {@code vence} (30 días: cambia cada mes). Sin ella, su sincronización y su envío semanal
     * automático no salen. La contraseña cifrada no se lee: solo si existe.
     */
    @Query(nativeQuery = true, value = """
            SELECT c.cve_cuenta AS "cveCuenta", c.nom_cuenta AS "nomCuenta",
                   CASE WHEN ci.id_conexion_institucional IS NULL OR ci.stp_baja IS NOT NULL THEN 'sin_capturar'
                        WHEN ci.stp_rechazo_tfs IS NOT NULL OR ci.stp_rechazo_correo IS NOT NULL THEN 'rechazada'
                        ELSE 'vencida' END AS "cveEstado",
                   CASE WHEN ci.id_conexion_institucional IS NULL OR ci.stp_baja IS NOT NULL THEN NULL
                        WHEN ci.stp_rechazo_tfs IS NOT NULL OR ci.stp_rechazo_correo IS NOT NULL
                             THEN LEAST(ci.stp_rechazo_tfs, ci.stp_rechazo_correo)
                        ELSE ci.stp_captura END AS "stpDesde",
                   CAST(count(p.id_proyecto) AS integer) AS "numProyectosActivos"
              FROM sicet_cuenta c
              JOIN sicet_proyecto p ON p.id_cuenta = c.id_cuenta AND p.stp_baja IS NULL AND NOT p.ind_pausado
              LEFT JOIN sicet_conexion_institucional ci ON ci.id_cuenta = c.id_cuenta
             WHERE c.stp_baja IS NULL AND NOT c.ind_pendiente
               AND (CAST(:usuario AS varchar) IS NULL OR c.cve_cuenta = :usuario)
               AND (ci.id_conexion_institucional IS NULL OR ci.stp_baja IS NOT NULL
                    OR ci.stp_rechazo_tfs IS NOT NULL OR ci.stp_rechazo_correo IS NOT NULL
                    OR ci.stp_captura < :vence)
             GROUP BY c.cve_cuenta, c.nom_cuenta, ci.id_conexion_institucional, ci.stp_baja, ci.stp_rechazo_tfs,
                      ci.stp_rechazo_correo, ci.stp_captura
             ORDER BY CASE WHEN ci.id_conexion_institucional IS NOT NULL AND ci.stp_baja IS NULL
                                AND (ci.stp_rechazo_tfs IS NOT NULL OR ci.stp_rechazo_correo IS NOT NULL) THEN 1
                           WHEN ci.id_conexion_institucional IS NULL OR ci.stp_baja IS NOT NULL THEN 2 ELSE 3 END, c.nom_cuenta
            """)
    List<ConexionPendienteProjection> conexionesPendientes(@Param("usuario") String usuario, @Param("vence") java.time.Instant vence);

    /**
     * Proyectos activos (no pausados, de cuenta vigente) cuyo estatus no salió (29/12/2026):
     * {@code sin_registro} si el programador tomó el día de hoy ({@code fec_ultimo_envio = hoy}), hoy le toca, su hora ya pasó
     * hace 15 minutos o más ({@code horaLimite}, nulo cerca de medianoche) y no hay ningún envío registrado hoy — el pod murió
     * a medio envío; o {@code error} si su último intento desde {@code desde} (7 días, sin contar «prueba a mí») quedó en
     * error y nada salió después. Un envío manual o el siguiente programado que salga bien quita el aviso.
     */
    @Query(nativeQuery = true, value = """
            WITH ult AS (
                SELECT DISTINCT ON (e.id_proyecto) e.id_proyecto, e.stp_envio, s.cve_estado_envio AS estado, e.des_detalle
                  FROM sicet_envio e
                  JOIN sicec_estado_envio s  ON s.id_estado_envio = e.id_estado_envio
                  JOIN sicec_disparo_envio d ON d.id_disparo_envio = e.id_disparo_envio AND d.cve_disparo_envio <> 'prueba_propia'
                 WHERE e.stp_baja IS NULL AND e.id_proyecto IS NOT NULL AND e.stp_envio >= :desde
                 ORDER BY e.id_proyecto, e.stp_envio DESC, e.id_envio DESC),
            x AS (
                SELECT p.id_proyecto, p.nom_proyecto, c.cve_cuenta, c.nom_cuenta, p.ref_hora_envio, ult.stp_envio, ult.estado,
                       ult.des_detalle,
                       (p.fec_ultimo_envio = :hoy AND CAST(:horaLimite AS varchar) IS NOT NULL AND p.ref_hora_envio <= :horaLimite
                        AND EXISTS (SELECT 1
                                      FROM sicet_dia_envio de
                                      JOIN sicec_tipo_envio te ON te.id_tipo_envio = de.id_tipo_envio AND te.cve_tipo_envio = 'semanal'
                                      JOIN sicec_dia_semana ds ON ds.id_dia_semana = de.id_dia_semana
                                     WHERE de.id_proyecto = p.id_proyecto AND de.stp_baja IS NULL AND ds.cve_dia_semana = :dia)
                        AND NOT EXISTS (SELECT 1 FROM sicet_envio e
                                         WHERE e.id_proyecto = p.id_proyecto AND e.stp_baja IS NULL AND e.stp_envio >= :inicioHoy))
                       AS perdido
                  FROM sicet_proyecto p
                  JOIN sicet_cuenta c ON c.id_cuenta = p.id_cuenta
                  LEFT JOIN ult ON ult.id_proyecto = p.id_proyecto
                 WHERE p.stp_baja IS NULL AND NOT p.ind_pausado AND c.stp_baja IS NULL
                   AND (CAST(:usuario AS varchar) IS NULL OR c.cve_cuenta = :usuario))
            SELECT id_proyecto AS "idProyecto", nom_proyecto AS "nomProyecto", cve_cuenta AS "cveCuenta", nom_cuenta AS "nomCuenta",
                   CASE WHEN perdido THEN 'sin_registro' ELSE 'error' END AS "cveMotivo",
                   CASE WHEN perdido THEN NULL ELSE stp_envio END AS "stpIntento",
                   ref_hora_envio AS "refHoraEnvio",
                   CASE WHEN perdido THEN NULL ELSE left(des_detalle, 300) END AS "desDetalle"
              FROM x
             WHERE perdido OR estado = 'error'
             ORDER BY CASE WHEN perdido THEN 1 ELSE 2 END, nom_cuenta, nom_proyecto
            """)
    List<EnvioNoSalioProjection> enviosNoSalieron(@Param("usuario") String usuario, @Param("desde") java.time.Instant desde,
                                                 @Param("hoy") java.time.LocalDate hoy, @Param("dia") String dia,
                                                 @Param("horaLimite") String horaLimite, @Param("inicioHoy") java.time.Instant inicioHoy);

    /** Tareas manuales en el orden de mssice-envios: entran a la huella del estatus. */
    @Query(nativeQuery = true, value = """
            SELECT tr.id_proyecto AS "idProyecto", tr.des_tarea AS "desTarea", e.des_estado_tarea AS "desEstado",
                   tr.des_observacion AS "desObservacion"
              FROM sicet_tarea tr
              JOIN sicec_estado_tarea e    ON e.id_estado_tarea = tr.id_estado_tarea
              JOIN sicec_origen_registro o ON o.id_origen_registro = tr.id_origen_registro AND o.cve_origen_registro <> 'tfs'
              JOIN sicet_proyecto p        ON p.id_proyecto = tr.id_proyecto AND p.stp_baja IS NULL
              JOIN sicet_cuenta c          ON c.id_cuenta = p.id_cuenta
             WHERE tr.stp_baja IS NULL
               AND (CAST(:usuario AS varchar) IS NULL OR c.cve_cuenta = :usuario)
             ORDER BY tr.id_proyecto, tr.num_orden NULLS LAST, tr.id_tarea
            """)
    List<TareaHuellaProjection> tareasManuales(@Param("usuario") String usuario);

    /** Casos de prueba manuales en el orden de mssice-envios: también entran a la huella del estatus. */
    @Query(nativeQuery = true, value = """
            SELECT a.id_proyecto AS "idProyecto", a.nom_area AS "nomArea", a.num_identificados AS "numIdentificados",
                   a.num_disenados AS "numDisenados"
              FROM sicet_avance_caso_area a
              JOIN sicec_origen_registro o ON o.id_origen_registro = a.id_origen_registro AND o.cve_origen_registro <> 'tfs'
              JOIN sicet_proyecto p        ON p.id_proyecto = a.id_proyecto AND p.stp_baja IS NULL
              JOIN sicet_cuenta c          ON c.id_cuenta = p.id_cuenta
             WHERE a.stp_baja IS NULL
               AND (CAST(:usuario AS varchar) IS NULL OR c.cve_cuenta = :usuario)
             ORDER BY a.id_proyecto, a.num_orden NULLS LAST, a.id_avance_caso_area
            """)
    List<CasoHuellaProjection> casosManuales(@Param("usuario") String usuario);

    @Query(nativeQuery = true, value = """
            SELECT i.num_item_tfs AS "numItem", i.des_titulo AS "desTitulo", i.nom_estado_tfs AS "nomEstado",
                   i.nom_asignado AS "nomAsignado", i.nom_severidad AS "nomSeveridad", i.nom_area AS "nomArea",
                   i.stp_creado_tfs AS "stpCreado", i.ref_url AS "refUrl", p.id_proyecto AS "idProyecto",
                   p.nom_proyecto AS "nomProyecto", c.cve_cuenta AS "cveCuenta", c.nom_cuenta AS "nomCuenta"
            """ + ABIERTOS + FILTROS_INCIDENCIA + """
             ORDER BY""" + " " + ORDEN_SEVERIDAD + """
            , i.stp_creado_tfs NULLS LAST, i.num_item_tfs
            """,
            countQuery = "SELECT count(*) " + ABIERTOS + FILTROS_INCIDENCIA)
    Page<IncidenciaProjection> incidencias(@Param("usuario") String usuario, @Param("cerrados") String cerrados,
                                           @Param("cveCuenta") String cveCuenta, @Param("idProyecto") Long idProyecto,
                                           @Param("severidad") String severidad, @Param("estado") String estado,
                                           @Param("asignado") String asignado, Pageable pagina);

    /** Valores para los filtros de la lista de hallazgos abiertos. */
    @Query(nativeQuery = true, value = """
            SELECT DISTINCT 'severidad' AS "cveCampo", i.nom_severidad AS "valor" """ + ABIERTOS + """
               AND btrim(coalesce(i.nom_severidad, '')) <> ''
            UNION
            SELECT DISTINCT 'estado', i.nom_estado_tfs """ + ABIERTOS + """
               AND btrim(coalesce(i.nom_estado_tfs, '')) <> ''
            UNION
            SELECT DISTINCT 'asignado', i.nom_asignado """ + ABIERTOS + """
               AND btrim(coalesce(i.nom_asignado, '')) <> ''
             ORDER BY 1, 2
            """)
    List<FiltroProjection> filtros(@Param("usuario") String usuario, @Param("cerrados") String cerrados);

    @Query(nativeQuery = true, value = """
            SELECT count(*) > 0
              FROM sicet_proyecto p JOIN sicet_cuenta c ON c.id_cuenta = p.id_cuenta
             WHERE p.id_proyecto = :idProyecto AND p.stp_baja IS NULL
               AND (CAST(:usuario AS varchar) IS NULL OR c.cve_cuenta = :usuario)
            """)
    boolean proyectoVisible(@Param("idProyecto") Long idProyecto, @Param("usuario") String usuario);

    /** Las últimas 12 semanas, de la más antigua a la más reciente (para la tendencia). */
    @Query(nativeQuery = true, value = """
            SELECT x.fec_semana AS "fecSemana", x.por_avance_cp AS "porAvanceCp", x.num_cp_identificados AS "numCpIdentificados",
                   x.num_cp_disenados AS "numCpDisenados", x.num_hallazgos_abiertos AS "numHallazgosAbiertos",
                   x.num_hallazgos_total AS "numHallazgosTotal"
              FROM (SELECT * FROM sicet_estatus_semanal
                     WHERE id_proyecto = :idProyecto AND stp_baja IS NULL
                     ORDER BY fec_semana DESC LIMIT 12) x
             ORDER BY x.fec_semana
            """)
    List<SemanaProjection> semanas(@Param("idProyecto") Long idProyecto);

    @Query(nativeQuery = true, value = """
            SELECT ref_valor FROM sicep_parametro WHERE cve_parametro = :cve AND stp_baja IS NULL
            """)
    Optional<String> parametro(@Param("cve") String cve);

    // ------------------------------------------------------------------ resumen por correo al jefe

    /** Correo del primer jefe vigente que lo tenga (por antigüedad de la cuenta), como en la 4.13. */
    @Query(nativeQuery = true, value = """
            SELECT c.ref_correo
              FROM sicet_cuenta c JOIN sicec_rol r ON r.id_rol = c.id_rol AND r.cve_rol = 'jefe'
             WHERE c.stp_baja IS NULL AND NOT c.ind_pendiente AND btrim(coalesce(c.ref_correo, '')) <> ''
             ORDER BY c.id_cuenta
             LIMIT 1
            """)
    Optional<String> correoJefe();

    /**
     * Historial del resumen: {@code id_proyecto} nulo = resumen del equipo (comentario de sicet_envio en V1).
     * @return 1; 0 si falta la clave del disparo o del estado en los catálogos
     */
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO sicet_envio (id_proyecto, nom_proyecto, id_disparo_envio, ref_destinatarios, des_asunto, id_estado_envio,
                                     des_detalle, ind_sin_cambios, stp_envio, cve_usuario_alta, stp_alta)
            SELECT NULL, 'Resumen del equipo', d.id_disparo_envio, :para, :asunto, e.id_estado_envio, :detalle, false, :ahora, :usuario, :ahora
              FROM sicec_disparo_envio d, sicec_estado_envio e
             WHERE d.cve_disparo_envio = :disparo AND e.cve_estado_envio = :estado
            """)
    int registrarResumen(@Param("disparo") String disparo, @Param("estado") String estado, @Param("para") String para,
                         @Param("asunto") String asunto, @Param("detalle") String detalle, @Param("ahora") Instant ahora,
                         @Param("usuario") String usuario);

    /**
     * Candado del resumen programado: escribe resumen_ultimo («AAAA-MM-DD HH:MM») solo si no tiene ya la fecha de hoy.
     * Con varios pods, el que logra la escritura envía; los demás reciben 0. Es un parámetro de la 4.13 (resumen_ultimo),
     * así que no hace falta una tabla de candados ni una migración nueva.
     * @return 1 si este proceso tomó el resumen de hoy
     */
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO sicep_parametro AS x (cve_parametro, ref_valor, cve_usuario_alta, stp_alta)
            VALUES ('resumen_ultimo', :valor, :usuario, :ahora)
            ON CONFLICT (cve_parametro) DO UPDATE
               SET ref_valor = EXCLUDED.ref_valor, stp_modifica = EXCLUDED.stp_alta, cve_usuario_modifica = EXCLUDED.cve_usuario_alta
             WHERE left(coalesce(x.ref_valor, ''), 10) IS DISTINCT FROM left(EXCLUDED.ref_valor, 10)
            """)
    int tomarResumenDelDia(@Param("valor") String valor, @Param("usuario") String usuario, @Param("ahora") Instant ahora);

    /** El envío manual exitoso también cuenta como el resumen del día (en la 4.13, resumen_ultimo se escribía al enviar). */
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO sicep_parametro AS x (cve_parametro, ref_valor, cve_usuario_alta, stp_alta)
            VALUES ('resumen_ultimo', :valor, :usuario, :ahora)
            ON CONFLICT (cve_parametro) DO UPDATE
               SET ref_valor = EXCLUDED.ref_valor, stp_modifica = EXCLUDED.stp_alta, cve_usuario_modifica = EXCLUDED.cve_usuario_alta
            """)
    int marcarResumen(@Param("valor") String valor, @Param("usuario") String usuario, @Param("ahora") Instant ahora);

    /**
     * Alta o cambio de un parámetro con su auditoría. Si estaba dado de baja, lo reactiva: quien lo guarda desde la pantalla
     * quiere que valga.
     */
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
