-- SICE · V5: baja de «Mi conexión» y protocolo de seguridad al dar de baja una cuenta (revisión DBA de la V4, 23/12/2026).
--
-- Decisión del responsable (28/12/2026): al dar de baja una cuenta se borra su contraseña del Instituto guardada. El usuario
-- «app» no borra filas (BD-USR-02), así que la conexión se da de baja y ref_cifrado queda en NULL en la misma transacción; un
-- CHECK impide que una conexión dada de baja conserve el secreto. Si la cuenta se reactiva, la persona la vuelve a capturar.
--
-- Corrige: V4-01 (faltaban stp_baja y cve_usuario_baja con su CHECK, BD-CTL-01 y BD-BAJ-03), V4-02 (el secreto sobrevivía a la
-- baja), V4-04 y V4-05 (longitudes), V4-06 (los 30 días salían de stp_modifica). V4-03 (permisos del rol de lectura) lo aplica
-- el DBA fuera de Flyway. V4 ya está aplicada: no se edita.

ALTER TABLE estatus.sicet_conexion_institucional
    ADD COLUMN cve_usuario_baja varchar(50),
    ADD COLUMN stp_baja         timestamptz,
    ADD COLUMN stp_captura      timestamptz,
    ALTER COLUMN ref_cifrado DROP NOT NULL,
    ALTER COLUMN ref_cifrado TYPE varchar(1100),
    ALTER COLUMN ref_usuario TYPE varchar(151);

UPDATE estatus.sicet_conexion_institucional
   SET stp_captura = COALESCE(stp_modifica, stp_alta)
 WHERE stp_captura IS NULL;

ALTER TABLE estatus.sicet_conexion_institucional
    ALTER COLUMN stp_captura SET NOT NULL;

-- El protocolo también para las cuentas que ya estaban de baja cuando llega esta versión.
UPDATE estatus.sicet_conexion_institucional ci
   SET stp_baja = c.stp_baja,
       cve_usuario_baja = 'MIGRACION',
       ref_cifrado = NULL,
       stp_rechazo_tfs = NULL,
       stp_rechazo_correo = NULL
  FROM estatus.sicet_cuenta c
 WHERE c.id_cuenta = ci.id_cuenta
   AND c.stp_baja IS NOT NULL
   AND ci.stp_baja IS NULL;

ALTER TABLE estatus.sicet_conexion_institucional
    ADD CONSTRAINT sice_ch_conexion_institucional_baja
        CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    ADD CONSTRAINT sice_ch_conexion_institucional_secreto
        CHECK ((stp_baja IS NULL) = (ref_cifrado IS NOT NULL)),
    ADD CONSTRAINT sice_ch_conexion_institucional_formato
        CHECK (ref_cifrado IS NULL OR ref_cifrado ~ '^v1:[A-Za-z0-9+/]+={0,2}$');

COMMENT ON COLUMN estatus.sicet_conexion_institucional.ref_cifrado IS 'v1:<base64(iv || cifrado || etiqueta)>, AES-256-GCM con la llave SICE_LLAVE_CREDENCIALES, que no esta en la base. NULL solo si la conexion esta dada de baja (decision del 28/12/2026).';
COMMENT ON COLUMN estatus.sicet_conexion_institucional.stp_captura IS 'Momento en que la persona capturo la contrasena; de aqui salen los 30 dias de vigencia.';
COMMENT ON COLUMN estatus.sicet_conexion_institucional.stp_baja IS 'Baja de la conexion: al dar de baja la cuenta (borra el secreto). Capturar de nuevo la reactiva.';
