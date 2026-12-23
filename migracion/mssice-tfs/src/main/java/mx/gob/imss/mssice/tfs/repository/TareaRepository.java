package mx.gob.imss.mssice.tfs.repository;

import java.time.Instant;
import mx.gob.imss.mssice.tfs.entity.TareaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TareaRepository extends JpaRepository<TareaEntity, Long> {

    /** Solo las de origen TFS: las capturadas a mano no se tocan al cargar tareas. */
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_tarea SET stp_baja = :ahora, cve_usuario_baja = :usuario
             WHERE id_proyecto = :idProyecto AND id_origen_registro = :idOrigen AND stp_baja IS NULL
            """)
    int darDeBajaPorOrigen(@Param("idProyecto") Long idProyecto, @Param("idOrigen") Integer idOrigen,
                           @Param("ahora") Instant ahora, @Param("usuario") String usuario);
}
