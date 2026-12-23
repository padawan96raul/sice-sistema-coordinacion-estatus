-- SICE · V3: contrasenas propias de SICE para el modo «servidor del equipo» (SICE_AUTENTICACION=local).
-- Decision del responsable, 22/12/2026: SICE corre en la PC del jefe y los operativos entran por la red con una
-- cuenta de SICE. Con SICE_AUTENTICACION=directorio (OpenShift) esta tabla queda vacia y el Directorio Activo autentica.
-- Solo se guarda el hash BCrypt (factor 12), nunca la contrasena.

CREATE TABLE estatus.sicet_credencial (
    id_credencial  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_credencial),
    id_cuenta             bigint        NOT NULL,
    ref_hash              varchar(100)  NOT NULL,
    ind_cambiar           boolean       NOT NULL DEFAULT true,
    num_intentos          smallint      NOT NULL DEFAULT 0,
    stp_bloqueo           timestamptz,
    cve_usuario_alta      varchar(50)   NOT NULL,
    stp_alta              timestamptz   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    CONSTRAINT sice_pk_credencial PRIMARY KEY (id_credencial),
    CONSTRAINT sice_uq_credencial_id_cuenta UNIQUE (id_cuenta),
    CONSTRAINT sice_ch_credencial_intentos CHECK (num_intentos >= 0),
    CONSTRAINT sice_ch_credencial_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_fk_cuenta_credencial FOREIGN KEY (id_cuenta) REFERENCES estatus.sicet_cuenta (id_cuenta)
);
COMMENT ON TABLE estatus.sicet_credencial IS 'Contrasena de SICE de una cuenta, solo en el modo servidor del equipo (SICE_AUTENTICACION=local, decision del 22/12/2026). Guarda el hash BCrypt, nunca la contrasena.';
COMMENT ON COLUMN estatus.sicet_credencial.ref_hash IS 'Hash BCrypt de la contrasena.';
COMMENT ON COLUMN estatus.sicet_credencial.ind_cambiar IS 'La contrasena es temporal (alta o restablecimiento por el jefe): se debe cambiar al entrar.';
COMMENT ON COLUMN estatus.sicet_credencial.num_intentos IS 'Intentos fallidos seguidos; al llegar a 5 se bloquea 15 minutos.';
COMMENT ON COLUMN estatus.sicet_credencial.stp_bloqueo IS 'Hasta cuando esta bloqueada por intentos fallidos.';
