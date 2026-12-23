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

/** Día de envío de un proyecto (sicet_dia_envio). El programador de mssice-envios lee los de tipo semanal. */
@Getter
@Setter
@Entity
@Table(name = "sicet_dia_envio")
public class DiaEnvioEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_dia_envio", nullable = false, updatable = false)
    private Long idDiaEnvio;

    @Column(name = "id_proyecto", nullable = false, updatable = false)
    private Long idProyecto;

    @Column(name = "id_tipo_envio", nullable = false, updatable = false)
    private Integer idTipoEnvio;

    @Column(name = "id_dia_semana", nullable = false, updatable = false)
    private Integer idDiaSemana;

    @Column(name = "stp_alta", nullable = false, updatable = false)
    private Instant stpAlta;

    @Column(name = "cve_usuario_alta", nullable = false, updatable = false, length = 50)
    private String cveUsuarioAlta;

    @Column(name = "stp_baja")
    private Instant stpBaja;

    @Column(name = "cve_usuario_baja", length = 50)
    private String cveUsuarioBaja;
}
