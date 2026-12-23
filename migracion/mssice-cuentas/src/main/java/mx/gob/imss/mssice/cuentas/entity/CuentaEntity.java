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

/**
 * Cuenta de SICE (sicet_cuenta, docs/migracion/sql/V1__sice_ddl.sql). Solo las columnas que escribe este micro;
 * des_firma la administra el perfil de remitente (mssice-envios). Se lee con consultas nativas.
 */
@Getter
@Setter
@Entity
@Table(name = "sicet_cuenta")
public class CuentaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cuenta", nullable = false, updatable = false)
    private Long idCuenta;

    @Column(name = "cve_cuenta", nullable = false, length = 50, updatable = false)
    private String cveCuenta;

    @Column(name = "nom_cuenta", nullable = false, length = 150)
    private String nomCuenta;

    @Column(name = "ref_correo", length = 254)
    private String refCorreo;

    @Column(name = "id_rol", nullable = false)
    private Integer idRol;

    @Column(name = "ind_pendiente", nullable = false)
    private Boolean indPendiente;

    @Column(name = "cve_usuario_alta", nullable = false, length = 50, updatable = false)
    private String cveUsuarioAlta;

    @Column(name = "stp_alta", nullable = false, updatable = false)
    private Instant stpAlta;

    @Column(name = "cve_usuario_modifica", length = 50)
    private String cveUsuarioModifica;

    @Column(name = "stp_modifica")
    private Instant stpModifica;

    @Column(name = "cve_usuario_baja", length = 50)
    private String cveUsuarioBaja;

    @Column(name = "stp_baja")
    private Instant stpBaja;
}
