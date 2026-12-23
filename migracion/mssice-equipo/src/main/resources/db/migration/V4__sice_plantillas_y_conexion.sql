-- SICE · V4: plantillas de correo del equipo y conexión de cada persona a TFS y al correo con su cuenta del Instituto.
-- Correcciones pedidas por el responsable el 22/12/2026:
--  * Plantillas guardadas para llenar asunto, saludo, introducción y cierre de un clic (las administra el jefe).
--  * TFS y el correo se usan con la misma cuenta del Instituto con la que la persona entra a SICE. Esa contraseña cambia
--    cada mes en el Instituto: SICE la guarda cifrada (AES-256-GCM, llave SICE_LLAVE_CREDENCIALES fuera de la base) y la
--    pide de nuevo cuando TFS o el correo la rechazan o cuando cumple 30 días.

CREATE TABLE estatus.sicet_plantilla_correo (
    id_plantilla_correo  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_plantilla_correo),
    nom_plantilla         varchar(100)  NOT NULL,
    des_asunto            varchar(300),
    id_saludo             integer,
    des_intro             varchar(4000),
    des_cierre            varchar(2000),
    cve_usuario_alta      varchar(50)   NOT NULL,
    stp_alta              timestamptz   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_plantilla_correo PRIMARY KEY (id_plantilla_correo),
    CONSTRAINT sice_ch_plantilla_correo_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_plantilla_correo_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    CONSTRAINT sice_fk_saludo_plantilla_correo FOREIGN KEY (id_saludo) REFERENCES estatus.sicec_saludo (id_saludo)
);
CREATE INDEX sicex_fk_saludo_plantilla_correo ON estatus.sicet_plantilla_correo (id_saludo);
CREATE UNIQUE INDEX sicex_bt_plantilla_correo_n_nombre_vigente ON estatus.sicet_plantilla_correo (lower(nom_plantilla)) WHERE stp_baja IS NULL;
COMMENT ON TABLE estatus.sicet_plantilla_correo IS 'Plantillas del equipo para llenar los textos del correo de un proyecto. Admiten variables entre llaves ({proyecto}, {semana}, {fecha}, {destinatario}, {remitente}...).';
COMMENT ON COLUMN estatus.sicet_plantilla_correo.id_saludo IS 'Saludo sugerido; nulo deja el que tenga el proyecto.';

INSERT INTO estatus.sicet_plantilla_correo (nom_plantilla, des_asunto, id_saludo, des_intro, des_cierre, cve_usuario_alta)
SELECT 'Estatus semanal (como la 4.13)',
       'Estatus del proyecto {proyecto} - Semana {semana}',
       (SELECT s.id_saludo FROM estatus.sicec_saludo s WHERE s.cve_saludo = 'auto'),
       'Por este medio compartimos las actividades realizadas esta semana para el proyecto de {proyecto}',
       E'Quedo atenta a tus comentarios para cualquier duda.\n\nDe antemano gracias por tu atención.',
       'MIGRACION'
WHERE NOT EXISTS (SELECT 1 FROM estatus.sicet_plantilla_correo);

CREATE TABLE estatus.sicet_conexion_institucional (
    id_conexion_institucional  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_conexion_institucional),
    id_cuenta             bigint        NOT NULL,
    ref_usuario           varchar(150)  NOT NULL,
    ref_cifrado           varchar(1000) NOT NULL,
    stp_rechazo_tfs       timestamptz,
    stp_rechazo_correo    timestamptz,
    stp_ultimo_uso        timestamptz,
    cve_usuario_alta      varchar(50)   NOT NULL,
    stp_alta              timestamptz   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    CONSTRAINT sice_pk_conexion_institucional PRIMARY KEY (id_conexion_institucional),
    CONSTRAINT sice_uq_conexion_institucional_id_cuenta UNIQUE (id_cuenta),
    CONSTRAINT sice_ch_conexion_institucional_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_fk_cuenta_conexion_institucional FOREIGN KEY (id_cuenta) REFERENCES estatus.sicet_cuenta (id_cuenta)
);
COMMENT ON TABLE estatus.sicet_conexion_institucional IS 'Cuenta del Instituto con la que SICE entra a TFS y al correo a nombre de la persona (decision del 22/12/2026). La contrasena va cifrada, nunca en claro.';
COMMENT ON COLUMN estatus.sicet_conexion_institucional.ref_usuario IS 'Usuario de red (DOMINIO\\usuario o usuario) para TFS y el correo.';
COMMENT ON COLUMN estatus.sicet_conexion_institucional.ref_cifrado IS 'v1:<base64(iv || cifrado || etiqueta)>, AES-256-GCM con la llave SICE_LLAVE_CREDENCIALES, que no esta en la base.';
COMMENT ON COLUMN estatus.sicet_conexion_institucional.stp_rechazo_tfs IS 'Ultima vez que TFS rechazo la contrasena (401); se limpia al capturar una nueva.';
COMMENT ON COLUMN estatus.sicet_conexion_institucional.stp_rechazo_correo IS 'Ultima vez que el servidor de correo rechazo la contrasena; se limpia al capturar una nueva.';
