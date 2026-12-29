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

/** Cuenta del Instituto de una persona para TFS y el correo (sicet_conexion_institucional, V4). La contraseña va cifrada. */
@Getter
@Setter
@Entity
@Table(name = "sicet_conexion_institucional")
public class ConexionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_conexion_institucional", nullable = false, updatable = false)
    private Long idConexionInstitucional;

    @Column(name = "id_cuenta", nullable = false, updatable = false)
    private Long idCuenta;

    @Column(name = "ref_usuario", nullable = false, length = 151)
    private String refUsuario;

    /** Null solo con la conexión dada de baja: al dar de baja la cuenta se borra (decisión del 28/12/2026, CHECK en V5). */
    @Column(name = "ref_cifrado", length = 1100)
    private String refCifrado;

    /** Cuándo la capturó la persona: de aquí salen los 30 días (V5). */
    @Column(name = "stp_captura", nullable = false)
    private Instant stpCaptura;

    @Column(name = "stp_rechazo_tfs")
    private Instant stpRechazoTfs;

    @Column(name = "stp_rechazo_correo")
    private Instant stpRechazoCorreo;

    @Column(name = "stp_ultimo_uso")
    private Instant stpUltimoUso;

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
