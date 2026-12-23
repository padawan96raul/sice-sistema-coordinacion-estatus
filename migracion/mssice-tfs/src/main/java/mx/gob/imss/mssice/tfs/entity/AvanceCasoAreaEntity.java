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

/** Casos identificados y diseñados por área (sicet_avance_caso_area). Aquí solo los de origen TFS. */
@Getter
@Setter
@Entity
@Table(name = "sicet_avance_caso_area")
public class AvanceCasoAreaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_avance_caso_area", nullable = false, updatable = false)
    private Long idAvanceCasoArea;

    @Column(name = "id_proyecto", nullable = false, updatable = false)
    private Long idProyecto;

    @Column(name = "num_orden")
    private Integer numOrden;

    @Column(name = "nom_area", length = 300)
    private String nomArea;

    @Column(name = "num_identificados", nullable = false)
    private Integer numIdentificados;

    @Column(name = "num_disenados", nullable = false)
    private Integer numDisenados;

    @Column(name = "id_origen_registro", nullable = false, updatable = false)
    private Integer idOrigenRegistro;

    @Column(name = "cve_usuario_alta", nullable = false, updatable = false, length = 50)
    private String cveUsuarioAlta;

    @Column(name = "stp_alta", nullable = false, updatable = false)
    private Instant stpAlta;
}
