package mx.gob.imss.mssice.envios.repository;

import mx.gob.imss.mssice.envios.entity.EnvioEntity;
import mx.gob.imss.mssice.envios.projection.EnvioProjection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EnvioRepository extends JpaRepository<EnvioEntity, Long> {

    /**
     * Historial más reciente primero. {@code usuario} nulo = el jefe ve todos; con valor, solo los proyectos de esa cuenta.
     * El resumen del equipo (id_proyecto nulo) solo lo ve el jefe. Incluye proyectos dados de baja: el historial no se borra.
     */
    @Query(nativeQuery = true, value = """
            SELECT e.id_envio AS "idEnvio", e.id_proyecto AS "idProyecto", e.nom_proyecto AS "nomProyecto",
                   d.cve_disparo_envio AS "cveDisparo", d.des_disparo_envio AS "desDisparo",
                   s.cve_estado_envio AS "cveEstado", s.des_estado_envio AS "desEstado",
                   e.ref_destinatarios AS "refDestinatarios", e.des_asunto AS "desAsunto", e.des_detalle AS "desDetalle",
                   e.ind_sin_cambios AS "indSinCambios", e.stp_envio AS "stpEnvio", e.cve_usuario_alta AS "cveUsuarioAlta"
              FROM sicet_envio e
              JOIN sicec_disparo_envio d ON d.id_disparo_envio = e.id_disparo_envio
              JOIN sicec_estado_envio s  ON s.id_estado_envio = e.id_estado_envio
              LEFT JOIN sicet_proyecto p ON p.id_proyecto = e.id_proyecto
              LEFT JOIN sicet_cuenta c   ON c.id_cuenta = p.id_cuenta
             WHERE e.stp_baja IS NULL
               AND (CAST(:idProyecto AS bigint) IS NULL OR e.id_proyecto = :idProyecto)
               AND (CAST(:usuario AS varchar) IS NULL OR c.cve_cuenta = :usuario)
             ORDER BY e.stp_envio DESC, e.id_envio DESC
            """,
            countQuery = """
            SELECT count(*)
              FROM sicet_envio e
              LEFT JOIN sicet_proyecto p ON p.id_proyecto = e.id_proyecto
              LEFT JOIN sicet_cuenta c   ON c.id_cuenta = p.id_cuenta
             WHERE e.stp_baja IS NULL
               AND (CAST(:idProyecto AS bigint) IS NULL OR e.id_proyecto = :idProyecto)
               AND (CAST(:usuario AS varchar) IS NULL OR c.cve_cuenta = :usuario)
            """)
    Page<EnvioProjection> buscar(@Param("idProyecto") Long idProyecto, @Param("usuario") String usuario, Pageable pagina);
}
