package mx.gob.imss.mssice.envios.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import mx.gob.imss.mssice.envios.entity.EnvioEntity;
import mx.gob.imss.mssice.envios.projection.CasoCapturaProjection;
import mx.gob.imss.mssice.envios.projection.CasoCorreoProjection;
import mx.gob.imss.mssice.envios.projection.CatalogoProjection;
import mx.gob.imss.mssice.envios.projection.DestinatarioProjection;
import mx.gob.imss.mssice.envios.projection.FraseProjection;
import mx.gob.imss.mssice.envios.projection.HallazgoCorreoProjection;
import mx.gob.imss.mssice.envios.projection.ProyectoCorreoProjection;
import mx.gob.imss.mssice.envios.projection.TareaCapturaProjection;
import mx.gob.imss.mssice.envios.projection.TareaCorreoProjection;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Lo que el correo lee de las tablas de los otros micros (una base compartida). Aquí solo se escriben las columnas
 * del último envío del proyecto y la foto semanal. Las tablas van sin esquema (viaja en currentSchema).
 */
public interface CorreoRepository extends Repository<EnvioEntity, Long> {

    @Query(nativeQuery = true, value = """
            SELECT p.id_proyecto          AS "idProyecto",
                   p.nom_proyecto         AS "nomProyecto",
                   p.nom_destinatario     AS "nomDestinatario",
                   p.des_asunto           AS "desAsunto",
                   s.cve_saludo           AS "cveSaludo",
                   p.des_intro            AS "desIntro",
                   p.des_horario          AS "desHorario",
                   p.des_titulo_cp        AS "desTituloCp",
                   p.des_nota             AS "desNota",
                   p.des_cierre           AS "desCierre",
                   p.ind_incluir_hallazgos AS "indIncluirHallazgos",
                   p.cve_huella_envio     AS "cveHuellaEnvio",
                   (p.ref_avance IS NOT NULL AND p.ref_avance <> '{}'::jsonb) AS "indConAvance",
                   CAST(p.ref_avance AS text) AS "refAvance",
                   c.cve_cuenta           AS "cveCuenta",
                   c.nom_cuenta           AS "nomCuenta",
                   c.ref_correo           AS "refCorreoCuenta",
                   c.des_firma            AS "desFirma",
                   p.ind_limpiar_concluidas AS "indLimpiarConcluidas"
            FROM sicet_proyecto p
            JOIN sicet_cuenta c  ON c.id_cuenta = p.id_cuenta
            JOIN sicec_saludo s  ON s.id_saludo = p.id_saludo
            WHERE p.stp_baja IS NULL AND p.id_proyecto = :idProyecto
            """)
    Optional<ProyectoCorreoProjection> proyecto(@Param("idProyecto") Long idProyecto);

    /** Para y CC del proyecto, y después los integrantes en copia que no son el líder. Duplicados se quitan en Java. */
    @Query(nativeQuery = true, value = """
            SELECT x."cveTipo", x."nomDestinatario", x."refCorreo" FROM (
                SELECT t.cve_tipo_destinatario AS "cveTipo", d.nom_destinatario AS "nomDestinatario",
                       d.ref_correo AS "refCorreo", t.num_orden AS g, d.num_orden AS o, d.id_destinatario AS i
                  FROM sicet_destinatario d
                  JOIN sicec_tipo_destinatario t ON t.id_tipo_destinatario = d.id_tipo_destinatario
                 WHERE d.id_proyecto = :idProyecto AND d.stp_baja IS NULL
                UNION ALL
                SELECT 'integrante', n.nom_integrante, n.ref_correo, 99, NULL, n.id_integrante
                  FROM sicet_integrante n
                 WHERE n.id_proyecto = :idProyecto AND n.stp_baja IS NULL AND n.ind_copia AND NOT n.ind_lider
            ) x ORDER BY x.g, x.o NULLS LAST, x.i
            """)
    List<DestinatarioProjection> destinatarios(@Param("idProyecto") Long idProyecto);

    @Query(nativeQuery = true, value = """
            SELECT t.des_tarea AS "desTarea", e.des_estado_tarea AS "desEstado", t.des_observacion AS "desObservacion",
                   o.cve_origen_registro AS "cveOrigen"
              FROM sicet_tarea t
              JOIN sicec_estado_tarea e    ON e.id_estado_tarea = t.id_estado_tarea
              JOIN sicec_origen_registro o ON o.id_origen_registro = t.id_origen_registro
             WHERE t.id_proyecto = :idProyecto AND t.stp_baja IS NULL
             ORDER BY t.num_orden NULLS LAST, t.id_tarea
            """)
    List<TareaCorreoProjection> tareas(@Param("idProyecto") Long idProyecto);

    @Query(nativeQuery = true, value = """
            SELECT a.nom_area AS "nomArea", a.num_identificados AS "numIdentificados", a.num_disenados AS "numDisenados",
                   o.cve_origen_registro AS "cveOrigen"
              FROM sicet_avance_caso_area a
              JOIN sicec_origen_registro o ON o.id_origen_registro = a.id_origen_registro
             WHERE a.id_proyecto = :idProyecto AND a.stp_baja IS NULL
             ORDER BY a.num_orden NULLS LAST, a.id_avance_caso_area
            """)
    List<CasoCorreoProjection> casos(@Param("idProyecto") Long idProyecto);

    @Query(nativeQuery = true, value = """
            SELECT i.num_item_tfs AS "numItemTfs", i.des_titulo AS "desTitulo", i.nom_estado_tfs AS "nomEstadoTfs",
                   i.nom_asignado AS "nomAsignado", i.nom_severidad AS "nomSeveridad", i.ref_url AS "refUrl"
              FROM sicet_item_tfs i
              JOIN sicec_tipo_item_tfs t ON t.id_tipo_item_tfs = i.id_tipo_item_tfs
             WHERE i.id_proyecto = :idProyecto AND i.stp_baja IS NULL AND t.cve_tipo_item_tfs = 'hallazgo'
            """)
    List<HallazgoCorreoProjection> hallazgos(@Param("idProyecto") Long idProyecto);

    /** Días del daily (0 = lunes) para el marcador {dias_daily}. */
    @Query(nativeQuery = true, value = """
            SELECT CAST(d.cve_dia_semana AS integer)
              FROM sicet_dia_envio e
              JOIN sicec_tipo_envio t ON t.id_tipo_envio = e.id_tipo_envio
              JOIN sicec_dia_semana d ON d.id_dia_semana = e.id_dia_semana
             WHERE e.id_proyecto = :idProyecto AND e.stp_baja IS NULL AND t.cve_tipo_envio = 'daily'
            """)
    List<Integer> diasDaily(@Param("idProyecto") Long idProyecto);

    @Query(nativeQuery = true, value = """
            SELECT ref_valor FROM sicep_parametro WHERE cve_parametro = :cve AND stp_baja IS NULL
            """)
    Optional<String> parametro(@Param("cve") String cve);

    /** Capturas vigentes del anexo (las escribe mssice-tfs; el archivo está en el NFS). */
    @Query(nativeQuery = true, value = """
            SELECT a.id_archivo AS "idArchivo", t.cve_tipo_archivo AS "cveTipo", a.ref_ruta_relativa AS "refRutaRelativa",
                   a.ref_mime AS "refMime", a.stp_alta AS "stpAlta"
              FROM sicet_archivo a JOIN sicec_tipo_archivo t ON t.id_tipo_archivo = a.id_tipo_archivo
             WHERE a.id_proyecto = :idProyecto AND a.stp_baja IS NULL AND t.cve_tipo_archivo IN ('imagen_tfs', 'dashboard')
             ORDER BY a.id_archivo
            """)
    List<mx.gob.imss.mssice.envios.projection.CapturaProjection> capturas(@Param("idProyecto") Long idProyecto);

    @Query(nativeQuery = true, value = "SELECT CAST(ref_dashboards AS text) FROM sicet_proyecto WHERE id_proyecto = :idProyecto")
    Optional<String> dashboards(@Param("idProyecto") Long idProyecto);

    /** Jefes vigentes y aprobados con correo, por antigüedad de la cuenta: la copia al jefe cuando copia_jefe_para está vacío. */
    @Query(nativeQuery = true, value = """
            SELECT 'jefe' AS "cveTipo", c.nom_cuenta AS "nomDestinatario", c.ref_correo AS "refCorreo"
              FROM sicet_cuenta c JOIN sicec_rol r ON r.id_rol = c.id_rol AND r.cve_rol = 'jefe'
             WHERE c.stp_baja IS NULL AND NOT c.ind_pendiente AND btrim(coalesce(c.ref_correo, '')) <> ''
             ORDER BY c.id_cuenta
            """)
    List<DestinatarioProjection> correosJefes();

    /** Alta o cambio de un parámetro con su auditoría; si estaba de baja, lo reactiva (mismo SQL que mssice-equipo). */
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

    @Query(nativeQuery = true, value = """
            SELECT id_disparo_envio FROM sicec_disparo_envio WHERE cve_disparo_envio = :cve AND stp_baja IS NULL
            """)
    Optional<Integer> idDisparo(@Param("cve") String cve);

    @Query(nativeQuery = true, value = """
            SELECT id_estado_envio FROM sicec_estado_envio WHERE cve_estado_envio = :cve AND stp_baja IS NULL
            """)
    Optional<Integer> idEstado(@Param("cve") String cve);

    /**
     * Bloquea la fila del proyecto hasta el fin de la transacción, como bloquearProyecto de mssice-tfs. Guardar el avance y cargar
     * el formato pasan por aquí antes de leer lo actual: dos guardados del mismo proyecto (dos pestañas) esperan su turno, y el
     * segundo ya ve las actividades que insertó el primero en vez de dejar las dos listas vigentes.
     */
    @Query(nativeQuery = true, value = """
            SELECT id_proyecto FROM sicet_proyecto WHERE id_proyecto = :idProyecto AND stp_baja IS NULL FOR UPDATE
            """)
    Optional<Long> bloquearProyecto(@Param("idProyecto") Long idProyecto);

    /**
     * Avance y nota que captura el operativo (proyecto_avance de la 4.13), con auditoría. El service resuelve {@code limpiar}
     * (si no vino en el cuerpo, el valor guardado): un Boolean nulo en una nativa puede llegar sin tipo y PostgreSQL no lo convierte.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_proyecto SET ref_avance = CAST(:avance AS jsonb), des_nota = :nota,
                   ind_limpiar_concluidas = :limpiar,
                   stp_modifica = :ahora, cve_usuario_modifica = :usuario
             WHERE id_proyecto = :idProyecto AND stp_baja IS NULL
            """)
    int guardarAvance(@Param("idProyecto") Long idProyecto, @Param("avance") String avanceJson, @Param("nota") String nota,
                      @Param("limpiar") boolean limpiar, @Param("usuario") String usuario, @Param("ahora") Instant ahora);

    /** Actividades de la semana vigentes, manuales primero (las de TFS empiezan en el orden 1000). */
    @Query(nativeQuery = true, value = """
            SELECT t.id_tarea AS "idTarea", t.des_tarea AS "desTarea", e.cve_estado_tarea AS "cveEstado",
                   t.des_observacion AS "desObservacion", t.ind_recurrente AS "indRecurrente",
                   o.cve_origen_registro AS "cveOrigen", t.num_item_tfs AS "numItemTfs"
              FROM sicet_tarea t
              JOIN sicec_estado_tarea e    ON e.id_estado_tarea = t.id_estado_tarea
              JOIN sicec_origen_registro o ON o.id_origen_registro = t.id_origen_registro
             WHERE t.id_proyecto = :idProyecto AND t.stp_baja IS NULL
             ORDER BY t.num_orden NULLS LAST, t.id_tarea
            """)
    List<TareaCapturaProjection> tareasCaptura(@Param("idProyecto") Long idProyecto);

    @Query(nativeQuery = true, value = """
            SELECT a.id_avance_caso_area AS "idCaso", a.nom_area AS "nomArea", a.num_identificados AS "numIdentificados",
                   a.num_disenados AS "numDisenados", o.cve_origen_registro AS "cveOrigen"
              FROM sicet_avance_caso_area a
              JOIN sicec_origen_registro o ON o.id_origen_registro = a.id_origen_registro
             WHERE a.id_proyecto = :idProyecto AND a.stp_baja IS NULL
             ORDER BY a.num_orden NULLS LAST, a.id_avance_caso_area
            """)
    List<CasoCapturaProjection> casosCaptura(@Param("idProyecto") Long idProyecto);

    @Query(nativeQuery = true, value = """
            SELECT cve_estado_tarea AS "cve", des_estado_tarea AS "des"
              FROM sicec_estado_tarea WHERE stp_baja IS NULL ORDER BY num_orden, id_estado_tarea
            """)
    List<CatalogoProjection> estadosTarea();

    /** Frases sugeridas vigentes (sicet_frase), por tipo y en su orden. */
    @Query(nativeQuery = true, value = """
            SELECT t.cve_tipo_frase AS "cveTipo", f.des_frase AS "desFrase"
              FROM sicet_frase f
              JOIN sicec_tipo_frase t ON t.id_tipo_frase = f.id_tipo_frase
             WHERE f.stp_baja IS NULL
             ORDER BY t.num_orden, f.num_orden NULLS LAST, f.id_frase
            """)
    List<FraseProjection> frases();

    /** ¿Alguien guardó frases alguna vez? Cuenta también las dadas de baja: si no, se usan las de la 4.13. */
    @Query(nativeQuery = true, value = "SELECT EXISTS (SELECT 1 FROM sicet_frase)")
    boolean hayFrasesGuardadas();

    /**
     * Candado de la lista de frases hasta el fin de la transacción: dos guardados a la vez esperan su turno en vez de dejar dos
     * listas vigentes. Es un candado consultivo (no toca ninguna fila): el usuario de la aplicación no necesita permisos extra.
     */
    @Query(nativeQuery = true, value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtext('sice.sicet_frase'))) candado")
    Integer bloquearFrases();

    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_frase SET stp_baja = :ahora, cve_usuario_baja = :usuario
             WHERE stp_baja IS NULL
               AND id_tipo_frase = (SELECT id_tipo_frase FROM sicec_tipo_frase WHERE cve_tipo_frase = :tipo)
            """)
    int darDeBajaFrases(@Param("tipo") String cveTipo, @Param("ahora") Instant ahora, @Param("usuario") String usuario);

    /** 0 si el tipo no está en el catálogo. */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO sicet_frase (id_tipo_frase, des_frase, num_orden, cve_usuario_alta, stp_alta)
            SELECT t.id_tipo_frase, :frase, :orden, :usuario, :ahora
              FROM sicec_tipo_frase t
             WHERE t.cve_tipo_frase = :tipo AND t.stp_baja IS NULL
            """)
    int insertarFrase(@Param("tipo") String cveTipo, @Param("orden") int orden, @Param("frase") String frase,
                      @Param("usuario") String usuario, @Param("ahora") Instant ahora);

    /** Descripciones que la persona ya capturó a mano en sus proyectos (sugerencias_tareas de la 4.13, hasta 150). */
    @Query(nativeQuery = true, value = """
            SELECT DISTINCT t.des_tarea
              FROM sicet_tarea t
              JOIN sicet_proyecto p        ON p.id_proyecto = t.id_proyecto
              JOIN sicet_cuenta c          ON c.id_cuenta = p.id_cuenta
              JOIN sicec_origen_registro o ON o.id_origen_registro = t.id_origen_registro
             WHERE c.cve_cuenta = :cveCuenta AND o.cve_origen_registro = 'manual' AND t.des_tarea <> ''
             ORDER BY t.des_tarea
             LIMIT 150
            """)
    List<String> tareasCapturadas(@Param("cveCuenta") String cveCuenta);

    /** Las actividades manuales se reemplazan como en la 4.13, con baja lógica; las de TFS las administra mssice-tfs. */
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_tarea SET stp_baja = :ahora, cve_usuario_baja = :usuario
             WHERE id_proyecto = :idProyecto AND stp_baja IS NULL
               AND id_origen_registro = (SELECT id_origen_registro FROM sicec_origen_registro WHERE cve_origen_registro = 'manual')
            """)
    int darDeBajaTareasManuales(@Param("idProyecto") Long idProyecto, @Param("ahora") Instant ahora, @Param("usuario") String usuario);

    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO sicet_tarea (id_proyecto, num_orden, des_tarea, id_estado_tarea, des_observacion, id_origen_registro,
                   ind_recurrente, cve_usuario_alta, stp_alta)
            SELECT :idProyecto, :orden, :descripcion, e.id_estado_tarea, :observacion, o.id_origen_registro, :recurrente, :usuario, :ahora
              FROM sicec_estado_tarea e, sicec_origen_registro o
             WHERE e.cve_estado_tarea = :estado AND o.cve_origen_registro = 'manual'
            """)
    int insertarTarea(@Param("idProyecto") Long idProyecto, @Param("orden") int orden, @Param("descripcion") String descripcion,
                      @Param("estado") String cveEstado, @Param("observacion") String observacion, @Param("recurrente") boolean recurrente,
                      @Param("usuario") String usuario, @Param("ahora") Instant ahora);

    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_avance_caso_area SET stp_baja = :ahora, cve_usuario_baja = :usuario
             WHERE id_proyecto = :idProyecto AND stp_baja IS NULL
               AND id_origen_registro = (SELECT id_origen_registro FROM sicec_origen_registro WHERE cve_origen_registro = 'manual')
            """)
    int darDeBajaCasosManuales(@Param("idProyecto") Long idProyecto, @Param("ahora") Instant ahora, @Param("usuario") String usuario);

    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO sicet_avance_caso_area (id_proyecto, num_orden, nom_area, num_identificados, num_disenados, id_origen_registro,
                   cve_usuario_alta, stp_alta)
            SELECT :idProyecto, :orden, :area, :identificados, :disenados, o.id_origen_registro, :usuario, :ahora
              FROM sicec_origen_registro o WHERE o.cve_origen_registro = 'manual'
            """)
    int insertarCaso(@Param("idProyecto") Long idProyecto, @Param("orden") int orden, @Param("area") String area,
                     @Param("identificados") int identificados, @Param("disenados") int disenados,
                     @Param("usuario") String usuario, @Param("ahora") Instant ahora);

    /**
     * Al enviar el estatus, quita las actividades manuales concluidas que no se repiten cada semana (limpiar_concluidas de la
     * 4.13). Con baja lógica: quedan en la base y en la foto semanal.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_tarea t SET stp_baja = :ahora, cve_usuario_baja = :usuario
              FROM sicec_estado_tarea e, sicec_origen_registro o
             WHERE t.id_proyecto = :idProyecto AND t.stp_baja IS NULL AND NOT t.ind_recurrente
               AND e.id_estado_tarea = t.id_estado_tarea AND e.cve_estado_tarea = 'concluido'
               AND o.id_origen_registro = t.id_origen_registro AND o.cve_origen_registro = 'manual'
            """)
    int limpiarConcluidas(@Param("idProyecto") Long idProyecto, @Param("ahora") Instant ahora, @Param("usuario") String usuario);

    /** Solo el avance (carga del formato de Excel): la nota no viene en el archivo y no se toca. */
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_proyecto SET ref_avance = CAST(:avance AS jsonb),
                   stp_modifica = :ahora, cve_usuario_modifica = :usuario
             WHERE id_proyecto = :idProyecto AND stp_baja IS NULL
            """)
    int guardarSoloAvance(@Param("idProyecto") Long idProyecto, @Param("avance") String avanceJson,
                          @Param("usuario") String usuario, @Param("ahora") Instant ahora);

    /** Último envío y huella de lo capturado. No marca stp_modifica: no es un cambio que haya hecho la persona. */
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_proyecto SET fec_ultimo_envio = :fecha, cve_huella_envio = :huella
             WHERE id_proyecto = :idProyecto
            """)
    int registrarUltimoEnvio(@Param("idProyecto") Long idProyecto, @Param("fecha") LocalDate fecha, @Param("huella") String huella);

    /** Foto semanal para el tablero del jefe (guardar_semana de la 4.13): una por proyecto y semana, la última gana. */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO sicet_estatus_semanal (id_proyecto, fec_semana, stp_estatus, num_cp_identificados, num_cp_disenados,
                   por_avance_cp, num_hallazgos_abiertos, num_hallazgos_total, ref_tareas, ref_casos, des_nota, cve_usuario_alta)
            VALUES (:idProyecto, :semana, :ahora, :cpI, :cpD, :avance, :abiertos, :total,
                    CAST(:tareas AS jsonb), CAST(:casos AS jsonb), :nota, :usuario)
            ON CONFLICT (id_proyecto, fec_semana) WHERE stp_baja IS NULL DO UPDATE SET
                   stp_estatus = EXCLUDED.stp_estatus, num_cp_identificados = EXCLUDED.num_cp_identificados,
                   num_cp_disenados = EXCLUDED.num_cp_disenados, por_avance_cp = EXCLUDED.por_avance_cp,
                   num_hallazgos_abiertos = EXCLUDED.num_hallazgos_abiertos, num_hallazgos_total = EXCLUDED.num_hallazgos_total,
                   ref_tareas = EXCLUDED.ref_tareas, ref_casos = EXCLUDED.ref_casos, des_nota = EXCLUDED.des_nota,
                   stp_modifica = EXCLUDED.stp_estatus, cve_usuario_modifica = EXCLUDED.cve_usuario_alta
            """)
    int guardarSemana(@Param("idProyecto") Long idProyecto, @Param("semana") LocalDate semana, @Param("ahora") Instant ahora,
                      @Param("cpI") int cpIdentificados, @Param("cpD") int cpDisenados, @Param("avance") int avanceCp,
                      @Param("abiertos") int abiertos, @Param("total") int total, @Param("tareas") String tareasJson,
                      @Param("casos") String casosJson, @Param("nota") String nota, @Param("usuario") String usuario);

    /**
     * Proyectos a los que hoy les toca el envío semanal y ya pasó su hora (toca_enviar de la 4.13): no pausados, de una cuenta
     * vigente y aprobada, con el día de hoy (0 = lunes) y sin envío registrado hoy. La hora HH:MM se compara como texto.
     */
    @Query(nativeQuery = true, value = """
            SELECT p.id_proyecto
              FROM sicet_proyecto p
              JOIN sicet_cuenta c ON c.id_cuenta = p.id_cuenta
             WHERE p.stp_baja IS NULL AND NOT p.ind_pausado
               AND c.stp_baja IS NULL AND NOT c.ind_pendiente
               AND p.ref_hora_envio <= :hora
               AND p.fec_ultimo_envio IS DISTINCT FROM :hoy
               AND EXISTS (SELECT 1
                             FROM sicet_dia_envio e
                             JOIN sicec_tipo_envio t ON t.id_tipo_envio = e.id_tipo_envio AND t.cve_tipo_envio = 'semanal'
                             JOIN sicec_dia_semana d ON d.id_dia_semana = e.id_dia_semana
                            WHERE e.id_proyecto = p.id_proyecto AND e.stp_baja IS NULL AND d.cve_dia_semana = :dia)
             ORDER BY p.id_proyecto
            """)
    List<Long> pendientesDeEnvio(@Param("dia") String dia, @Param("hora") String hora, @Param("hoy") LocalDate hoy);

    /**
     * Candado del programador: marca el envío de hoy solo si nadie lo marcó antes. Con varios pods, el que actualiza la fila
     * (1) envía y los demás (0) lo saltan. Como en la 4.13, un envío programado que falla no se reintenta ese día.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_proyecto SET fec_ultimo_envio = :hoy
             WHERE id_proyecto = :idProyecto AND stp_baja IS NULL AND NOT ind_pausado
               AND fec_ultimo_envio IS DISTINCT FROM :hoy
            """)
    int tomarEnvioDelDia(@Param("idProyecto") Long idProyecto, @Param("hoy") LocalDate hoy);
}
