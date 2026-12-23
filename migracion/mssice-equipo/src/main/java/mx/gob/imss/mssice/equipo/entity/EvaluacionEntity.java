package mx.gob.imss.mssice.equipo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/** Opinión de una persona sobre una pantalla (sicet_evaluacion; antes evaluaciones de la guía). Se inserta y no se modifica. */
@Getter
@Setter
@Entity
@Table(name = "sicet_evaluacion")
public class EvaluacionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_evaluacion", nullable = false, updatable = false)
    private Long idEvaluacion;

    @Column(name = "id_cuenta", nullable = false, updatable = false)
    private Long idCuenta;

    @Column(name = "cve_pantalla", nullable = false, updatable = false, length = 60)
    private String cvePantalla;

    @Column(name = "id_opinion", nullable = false, updatable = false)
    private Integer idOpinion;

    @Column(name = "des_comentario", updatable = false, length = 1000)
    private String desComentario;

    @Column(name = "cve_usuario_alta", nullable = false, updatable = false, length = 50)
    private String cveUsuarioAlta;

    @Column(name = "stp_alta", nullable = false, updatable = false)
    private Instant stpAlta;
}
