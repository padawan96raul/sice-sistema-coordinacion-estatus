package mx.gob.imss.mssice.proyectos.repository;

import java.util.List;
import java.util.Optional;
import mx.gob.imss.mssice.proyectos.entity.DiaEnvioEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface DiaEnvioRepository extends JpaRepository<DiaEnvioEntity, Long> {

    @Query(nativeQuery = true, value = """
            SELECT e.* FROM sicet_dia_envio e
            JOIN sicec_tipo_envio t ON t.id_tipo_envio = e.id_tipo_envio
            WHERE e.id_proyecto = :idProyecto AND e.stp_baja IS NULL AND t.cve_tipo_envio = 'semanal'
            """)
    List<DiaEnvioEntity> semanalesVigentes(@Param("idProyecto") Long idProyecto);

    @Query(nativeQuery = true,
            value = "SELECT d.id_dia_semana FROM sicec_dia_semana d WHERE d.cve_dia_semana = :cve AND d.stp_baja IS NULL")
    Optional<Integer> idDiaSemana(@Param("cve") String cve);

    @Query(nativeQuery = true,
            value = "SELECT t.id_tipo_envio FROM sicec_tipo_envio t WHERE t.cve_tipo_envio = 'semanal' AND t.stp_baja IS NULL")
    Optional<Integer> idTipoSemanal();

    /** Baja de los vigentes del proyecto, en la misma transacción que la baja del proyecto. Devuelve cuántos. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            UPDATE sicet_dia_envio SET stp_baja = :ahora, cve_usuario_baja = :usuario
             WHERE id_proyecto = :idProyecto AND stp_baja IS NULL
            """)
    int darDeBajaPorProyecto(@Param("idProyecto") Long idProyecto, @Param("usuario") String usuario, @Param("ahora") java.time.Instant ahora);
}
