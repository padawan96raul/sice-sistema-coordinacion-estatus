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

@Getter
@Setter
@Entity
@Table(name = "sicet_plantilla_correo")
public class PlantillaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_plantilla_correo", nullable = false, updatable = false)
    private Long idPlantillaCorreo;

    @Column(name = "nom_plantilla", nullable = false, length = 100)
    private String nomPlantilla;

    @Column(name = "des_asunto", length = 300)
    private String desAsunto;

    @Column(name = "id_saludo")
    private Integer idSaludo;

    @Column(name = "des_intro", length = 4000)
    private String desIntro;

    @Column(name = "des_cierre", length = 2000)
    private String desCierre;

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
