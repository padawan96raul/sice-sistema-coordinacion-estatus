package mx.gob.imss.mssice.cuentas.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/** Contrasena de SICE de una cuenta, solo en el modo servidor del equipo (sicet_credencial, V3). Guarda el hash, nunca la contrasena. */
@Getter
@Setter
@Entity
@Table(name = "sicet_credencial")
public class CredencialEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_credencial", nullable = false, updatable = false)
    private Long idCredencial;

    @Column(name = "id_cuenta", nullable = false, updatable = false)
    private Long idCuenta;

    @Column(name = "ref_hash", nullable = false, length = 100)
    private String refHash;

    @Column(name = "ind_cambiar", nullable = false)
    private Boolean indCambiar;

    @Column(name = "num_intentos", nullable = false)
    private Short numIntentos;

    @Column(name = "stp_bloqueo")
    private Instant stpBloqueo;

    @Column(name = "cve_usuario_alta", nullable = false, length = 50, updatable = false)
    private String cveUsuarioAlta;

    @Column(name = "stp_alta", nullable = false, updatable = false)
    private Instant stpAlta;

    @Column(name = "cve_usuario_modifica", length = 50)
    private String cveUsuarioModifica;

    @Column(name = "stp_modifica")
    private Instant stpModifica;
}
