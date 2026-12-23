package mx.gob.imss.mssice.tfs.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import mx.gob.imss.mssice.tfs.entity.ItemTfsEntity;
import mx.gob.imss.mssice.tfs.projection.ArchivoProjection;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Capturas de TFS: metadatos en sicet_archivo (el archivo está en el NFS) y la lista de dashboards en sicet_proyecto.ref_dashboards. */
public interface CapturaRepository extends Repository<ItemTfsEntity, Long> {

    @Query(nativeQuery = true, value = """
            SELECT a.id_archivo AS "idArchivo", t.cve_tipo_archivo AS "cveTipo", a.nom_original AS "nomOriginal",
                   a.ref_ruta_relativa AS "refRutaRelativa", a.ref_mime AS "refMime", a.num_bytes AS "numBytes",
                   a.cve_sha256 AS "cveSha256", a.stp_alta AS "stpAlta"
              FROM sicet_archivo a JOIN sicec_tipo_archivo t ON t.id_tipo_archivo = a.id_tipo_archivo
             WHERE a.id_proyecto = :idProyecto AND a.stp_baja IS NULL AND t.cve_tipo_archivo IN ('imagen_tfs', 'dashboard')
             ORDER BY a.id_archivo
            """)
    List<ArchivoProjection> vigentes(@Param("idProyecto") Long idProyecto);

    /** Alta con la siguiente versión de ese tipo en el proyecto. @return el id nuevo; vacío si falta el tipo en el catálogo. */
    @Query(nativeQuery = true, value = """
            INSERT INTO sicet_archivo (id_proyecto, id_tipo_archivo, num_version, nom_original, ref_ruta_relativa, ref_mime, num_bytes,
                                       cve_sha256, cve_usuario_alta, stp_alta)
            SELECT :idProyecto, t.id_tipo_archivo,
                   coalesce((SELECT max(x.num_version) FROM sicet_archivo x
                              WHERE x.id_proyecto = :idProyecto AND x.id_tipo_archivo = t.id_tipo_archivo), 0) + 1,
                   :nombre, :ruta, :mime, :bytes, :sha, :usuario, :ahora
              FROM sicec_tipo_archivo t
             WHERE t.cve_tipo_archivo = :tipo AND t.stp_baja IS NULL
            RETURNING id_archivo
            """)
    Optional<Long> insertar(@Param("idProyecto") Long idProyecto, @Param("tipo") String tipo, @Param("nombre") String nombre,
                            @Param("ruta") String ruta, @Param("mime") String mime, @Param("bytes") long bytes, @Param("sha") String sha,
                            @Param("usuario") String usuario, @Param("ahora") Instant ahora);

    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_archivo SET stp_baja = :ahora, cve_usuario_baja = :usuario
             WHERE id_archivo = :idArchivo AND id_proyecto = :idProyecto AND stp_baja IS NULL
            """)
    int darDeBaja(@Param("idProyecto") Long idProyecto, @Param("idArchivo") Long idArchivo, @Param("usuario") String usuario,
                  @Param("ahora") Instant ahora);

    @Query(nativeQuery = true, value = "SELECT CAST(ref_dashboards AS text) FROM sicet_proyecto WHERE id_proyecto = :idProyecto")
    Optional<String> dashboards(@Param("idProyecto") Long idProyecto);

    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE sicet_proyecto
               SET ref_dashboards = CAST(:json AS jsonb), stp_dashboards = :ahora, stp_modifica = :ahora, cve_usuario_modifica = :usuario
             WHERE id_proyecto = :idProyecto AND stp_baja IS NULL
            """)
    int guardarDashboards(@Param("idProyecto") Long idProyecto, @Param("json") String json, @Param("usuario") String usuario,
                          @Param("ahora") Instant ahora);
}
