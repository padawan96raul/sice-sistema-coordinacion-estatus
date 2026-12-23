package mx.gob.imss.mssice.tfs.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/** Copia local de un elemento de TFS (sicet_item_tfs). Se reemplaza por tipo en cada carga, con baja lógica. */
@Getter
@Setter
@Entity
@Table(name = "sicet_item_tfs")
public class ItemTfsEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_item_tfs", nullable = false, updatable = false)
    private Long idItemTfs;

    @Column(name = "id_proyecto", nullable = false, updatable = false)
    private Long idProyecto;

    @Column(name = "id_tipo_item_tfs", nullable = false, updatable = false)
    private Integer idTipoItemTfs;

    @Column(name = "num_item_tfs", nullable = false)
    private Integer numItemTfs;

    @Column(name = "des_titulo", length = 500)
    private String desTitulo;

    @Column(name = "tip_work_item_tfs", length = 100)
    private String tipWorkItemTfs;

    @Column(name = "nom_estado_tfs", length = 100)
    private String nomEstadoTfs;

    @Column(name = "nom_asignado", length = 150)
    private String nomAsignado;

    @Column(name = "nom_severidad", length = 60)
    private String nomSeveridad;

    @Column(name = "nom_prioridad", length = 30)
    private String nomPrioridad;

    @Column(name = "nom_area", length = 300)
    private String nomArea;

    @Column(name = "des_etiquetas", length = 1000)
    private String desEtiquetas;

    @Column(name = "stp_creado_tfs")
    private Instant stpCreadoTfs;

    @Column(name = "stp_modificado_tfs")
    private Instant stpModificadoTfs;

    @Column(name = "ref_url", length = 1000)
    private String refUrl;

    @Column(name = "nom_iteracion", length = 300)
    private String nomIteracion;

    @Column(name = "cve_usuario_alta", nullable = false, updatable = false, length = 50)
    private String cveUsuarioAlta;

    @Column(name = "stp_alta", nullable = false, updatable = false)
    private Instant stpAlta;
}
