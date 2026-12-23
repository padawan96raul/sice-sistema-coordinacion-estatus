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

/**
 * Tarea del estatus (sicet_tarea). Este micro solo inserta las de origen TFS (aplicar_items de la 4.13);
 * las manuales las escribe la vertical de estatus.
 */
@Getter
@Setter
@Entity
@Table(name = "sicet_tarea")
public class TareaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_tarea", nullable = false, updatable = false)
    private Long idTarea;

    @Column(name = "id_proyecto", nullable = false, updatable = false)
    private Long idProyecto;

    @Column(name = "num_orden")
    private Integer numOrden;

    @Column(name = "des_tarea", length = 1000)
    private String desTarea;

    @Column(name = "id_estado_tarea", nullable = false)
    private Integer idEstadoTarea;

    @Column(name = "des_observacion", length = 2000)
    private String desObservacion;

    @Column(name = "id_origen_registro", nullable = false, updatable = false)
    private Integer idOrigenRegistro;

    @Column(name = "num_item_tfs")
    private Integer numItemTfs;

    @Column(name = "ind_recurrente", nullable = false)
    private Boolean indRecurrente;

    @Column(name = "cve_usuario_alta", nullable = false, updatable = false, length = 50)
    private String cveUsuarioAlta;

    @Column(name = "stp_alta", nullable = false, updatable = false)
    private Instant stpAlta;
}
