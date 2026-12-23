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

/** Destinatario del correo de un proyecto (sicet_destinatario): para o con copia. */
@Getter
@Setter
@Entity
@Table(name = "sicet_destinatario")
public class DestinatarioEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_destinatario", nullable = false, updatable = false)
    private Long idDestinatario;

    @Column(name = "id_proyecto", nullable = false, updatable = false)
    private Long idProyecto;

    @Column(name = "id_tipo_destinatario", nullable = false)
    private Integer idTipoDestinatario;

    @Column(name = "nom_destinatario", length = 150)
    private String nomDestinatario;

    @Column(name = "ref_correo", nullable = false, length = 254)
    private String refCorreo;

    @Column(name = "num_orden")
    private Short numOrden;

    @Column(name = "stp_alta", nullable = false, updatable = false)
    private Instant stpAlta;

    @Column(name = "cve_usuario_alta", nullable = false, updatable = false, length = 50)
    private String cveUsuarioAlta;

    @Column(name = "stp_modifica")
    private Instant stpModifica;

    @Column(name = "cve_usuario_modifica", length = 50)
    private String cveUsuarioModifica;

    @Column(name = "stp_baja")
    private Instant stpBaja;

    @Column(name = "cve_usuario_baja", length = 50)
    private String cveUsuarioBaja;
}
