package mx.gob.imss.mssice.proyectos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/** Integrante del equipo en copia (sicet_integrante). SICE no usa ind_lider: el dueño del proyecto es quien envía. */
@Getter
@Setter
@Entity
@Table(name = "sicet_integrante")
public class IntegranteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_integrante", nullable = false, updatable = false)
    private Long idIntegrante;

    @Column(name = "id_proyecto", nullable = false, updatable = false)
    private Long idProyecto;

    @Column(name = "nom_integrante", length = 150)
    private String nomIntegrante;

    @Column(name = "ref_correo", nullable = false, length = 254)
    private String refCorreo;

    @Column(name = "ind_lider", nullable = false)
    private Boolean indLider;

    @Column(name = "ind_copia", nullable = false)
    private Boolean indCopia;

    @Column(name = "stp_alta", nullable = false, updatable = false)
    private Instant stpAlta;

    @Column(name = "cve_usuario_alta", nullable = false, updatable = false, length = 50)
    private String cveUsuarioAlta;

    @Column(name = "stp_baja")
    private Instant stpBaja;

    @Column(name = "cve_usuario_baja", length = 50)
    private String cveUsuarioBaja;
}
