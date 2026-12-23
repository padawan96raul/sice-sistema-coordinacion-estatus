package mx.gob.imss.mssice.equipo.repository;

import java.util.Optional;
import mx.gob.imss.mssice.equipo.entity.EvaluacionEntity;
import mx.gob.imss.mssice.equipo.projection.EvaluacionProjection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EvaluacionRepository extends JpaRepository<EvaluacionEntity, Long> {

    @Query(nativeQuery = true, value = """
            SELECT id_cuenta FROM sicet_cuenta WHERE cve_cuenta = :cve AND stp_baja IS NULL
            """)
    Optional<Long> idCuenta(@Param("cve") String cveCuenta);

    @Query(nativeQuery = true, value = """
            SELECT id_opinion FROM sicec_opinion WHERE cve_opinion = :cve AND stp_baja IS NULL
            """)
    Optional<Integer> idOpinion(@Param("cve") String cveOpinion);

    @Query(nativeQuery = true, value = """
            SELECT v.id_evaluacion AS "idEvaluacion", v.cve_pantalla AS "cvePantalla", o.cve_opinion AS "cveOpinion",
                   o.des_opinion AS "desOpinion", v.des_comentario AS "desComentario", c.cve_cuenta AS "cveCuenta",
                   c.nom_cuenta AS "nomCuenta", v.stp_alta AS "stpAlta"
              FROM sicet_evaluacion v
              JOIN sicec_opinion o ON o.id_opinion = v.id_opinion
              JOIN sicet_cuenta c  ON c.id_cuenta = v.id_cuenta
             WHERE v.stp_baja IS NULL
               AND (CAST(:pantalla AS varchar) IS NULL OR v.cve_pantalla = :pantalla)
             ORDER BY v.stp_alta DESC, v.id_evaluacion DESC
            """,
            countQuery = """
            SELECT count(*) FROM sicet_evaluacion v
             WHERE v.stp_baja IS NULL AND (CAST(:pantalla AS varchar) IS NULL OR v.cve_pantalla = :pantalla)
            """)
    Page<EvaluacionProjection> listar(@Param("pantalla") String pantalla, Pageable pagina);
}
