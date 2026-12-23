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

/**
 * Proyecto de pruebas QA (sicet_proyecto, docs/migracion/sql/V1__sice_ddl.sql). Solo se mapean las columnas
 * que escribe esta vertical; las demas (TFS, importacion, avance) las escriben sus propias verticales y
 * toman su valor por omision de la base. Se lee con consultas nativas, nunca se serializa.
 */
@Getter
@Setter
@Entity
@Table(name = "sicet_proyecto")
public class ProyectoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_proyecto", nullable = false, updatable = false)
    private Long idProyecto;

    @Column(name = "id_cuenta", nullable = false, updatable = false)
    private Long idCuenta;

    @Column(name = "nom_proyecto", nullable = false, length = 200)
    private String nomProyecto;

    @Column(name = "nom_destinatario", length = 150)
    private String nomDestinatario;

    @Column(name = "des_asunto", length = 300)
    private String desAsunto;

    @Column(name = "id_saludo", nullable = false)
    private Integer idSaludo;

    @Column(name = "des_intro", length = 4000)
    private String desIntro;

    @Column(name = "des_cierre", length = 2000)
    private String desCierre;

    @Column(name = "ref_hora_envio", nullable = false, length = 5)
    private String refHoraEnvio;

    @Column(name = "ind_pausado", nullable = false)
    private Boolean indPausado;

    @Column(name = "id_agrupacion_caso", nullable = false)
    private Integer idAgrupacionCaso;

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
