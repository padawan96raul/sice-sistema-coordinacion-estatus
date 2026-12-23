package mx.gob.imss.mssice.proyectos.repository;

import java.util.List;
import java.util.Optional;
import mx.gob.imss.mssice.proyectos.entity.PlantillaEntity;
import mx.gob.imss.mssice.proyectos.projection.PlantillaProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PlantillaRepository extends JpaRepository<PlantillaEntity, Long> {

    @Query(nativeQuery = true, value = """
            SELECT t.id_plantilla_correo AS "idPlantillaCorreo", t.nom_plantilla AS "nomPlantilla", t.des_asunto AS "desAsunto",
                   s.cve_saludo AS "cveSaludo", t.des_intro AS "desIntro", t.des_cierre AS "desCierre"
            FROM sicet_plantilla_correo t
            LEFT JOIN sicec_saludo s ON s.id_saludo = t.id_saludo
            WHERE t.stp_baja IS NULL
            ORDER BY lower(t.nom_plantilla), t.id_plantilla_correo
            """)
    List<PlantillaProjection> vigentes();

    Optional<PlantillaEntity> findByIdPlantillaCorreoAndStpBajaIsNull(Long id);

    @Query(nativeQuery = true, value = """
            SELECT COUNT(1) > 0 FROM sicet_plantilla_correo t
            WHERE t.stp_baja IS NULL AND lower(t.nom_plantilla) = lower(:nombre)
              AND (CAST(:excepto AS BIGINT) IS NULL OR t.id_plantilla_correo <> CAST(:excepto AS BIGINT))
            """)
    boolean existeNombre(@Param("nombre") String nombre, @Param("excepto") Long excepto);
}
