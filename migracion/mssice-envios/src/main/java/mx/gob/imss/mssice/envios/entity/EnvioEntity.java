package mx.gob.imss.mssice.envios.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/** Historial de envíos (sicet_envio; antes historial). Se inserta y no se modifica. */
@Getter
@Setter
@Entity
@Table(name = "sicet_envio")
public class EnvioEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_envio", nullable = false, updatable = false)
    private Long idEnvio;

    /** Nulo solo para el resumen del equipo al jefe (mssice-equipo). */
    @Column(name = "id_proyecto", updatable = false)
    private Long idProyecto;

    /** Copia del nombre al enviar: el historial no cambia si el proyecto se renombra. */
    @Column(name = "nom_proyecto", nullable = false, updatable = false, length = 200)
    private String nomProyecto;

    @Column(name = "id_disparo_envio", nullable = false, updatable = false)
    private Integer idDisparoEnvio;

    @Column(name = "ref_destinatarios", updatable = false, length = 4100)
    private String refDestinatarios;

    @Column(name = "des_asunto", updatable = false, length = 300)
    private String desAsunto;

    @Column(name = "id_estado_envio", nullable = false, updatable = false)
    private Integer idEstadoEnvio;

    @Column(name = "des_detalle", updatable = false, length = 4000)
    private String desDetalle;

    @Column(name = "ind_sin_cambios", nullable = false, updatable = false)
    private Boolean indSinCambios;

    @Column(name = "stp_envio", nullable = false, updatable = false)
    private Instant stpEnvio;

    @Column(name = "cve_usuario_alta", nullable = false, updatable = false, length = 50)
    private String cveUsuarioAlta;

    @Column(name = "stp_alta", nullable = false, updatable = false)
    private Instant stpAlta;
}
