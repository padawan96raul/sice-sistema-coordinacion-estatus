-- =====================================================================================
-- SICE (Sistema de Coordinación de Estatus): DDL PROPUESTO para PostgreSQL. Plan B de ADR-0001.
-- Norma: imss-bd / bd-estandares (politica-nombrado-objetos, politica-tipos-fk,
--        politica-baja-logica, politica-identity-secuencias, politica-bases-usuarios).
--
-- ESTADO: PROPUESTA. No se ha ejecutado en ningun ambiente institucional. La revisan el agente
-- imss-bd:dba-postgresql y el DBA humano; una persona decide (regla comun 1).
-- Se probo solo en un PostgreSQL 16 local y vacio para comprobar que la sintaxis corre.
-- Archivo: V1__sice_ddl.sql
--
-- [POR DEFINIR] Esquema del modulo: aqui se usa "estatus" como marcador; lo asigna el DBA.
-- [POR DEFINIR] Base por ambiente: sicesdds / sicesdqa / sicesdpr (BD-NOM-15). Usuarios sice<amb>owner,
--               sice<amb>app y sice<amb>lectura con la plantilla usuarios-y-perfiles.sql de imss-bd.
--               Las contrasenas las pide psql con \prompt; nunca van en este archivo.
--
-- Decisiones de este diseno (detalle en docs/migracion/plan-migracion.md):
--  * Las 15 tablas SQLite de estatus.db se vuelven 16 transaccionales, 1 de parametros y 15 catalogos (32).
--    restablecimientos no pasa: con login institucional no hay contrasenas propias.
--  * usuarios (remitente) se une a cuenta: en la 4.13 son 1 a 1 (cuentas.usuario_id).
--  * Los textos con lista cerrada de valores (estado, rol, origen, tipo...) pasan a catalogos con FK
--    (BD-TIP-04: ni ENUM ni CHECK IN).
--  * dias_envio y dias_daily ("0,1,2,3,4") pasan a la tabla de relacion sicet_dia_envio.
--  * fecha/creado de SQLite se cubren con stp_alta; los DELETE de la app pasan a baja logica (stp_baja).
--  * Sin triggers ni procedimientos: la auditoria la llena el microservicio.
--  * Las FK usan la accion por omision (NO ACTION): con baja logica no hay borrado fisico. La baja de un
--    proyecto da de baja a sus hijos vigentes en la misma transaccion; lo hace el microservicio.
--  * UNIQUE de negocio en tablas con baja logica = indice unico parcial WHERE stp_baja IS NULL. Esos
--    indices sirven tambien de destino a INSERT ... ON CONFLICT (...) WHERE stp_baja IS NULL (R-04).
--  * Recomendaciones R-02..R-11 aplicadas el 17/12/2026 (ver revision-dba-ddl.md).
--  * PK bigint en transaccionales (Long en Java); integer en catalogos y parametros (BD-IDN-07).
--  * Revisado por el agente imss-bd:dba-postgresql el 17/12/2026: ver revision-dba-ddl.md.
-- =====================================================================================

-- Sin \set, sin SET search_path y sin CREATE SCHEMA para que corra igual con Flyway en DS, QA y PR
-- (BD-NOM-16). El esquema lo crea el DBA con el owner (plantilla usuarios-y-perfiles.sql de imss-bd).
-- Los datos iniciales de catalogos van en V2__sice_semillas_catalogos.sql.

-- ------------------------------------------------------------------ Catalogos
CREATE TABLE estatus.sicec_rol (
    id_rol  integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_rol),
    cve_rol  varchar(30)  NOT NULL,
    des_rol  varchar(100) NOT NULL,
    num_orden  smallint     NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    ind_activo  boolean GENERATED ALWAYS AS (stp_baja IS NULL) STORED,
    CONSTRAINT sice_pk_rol PRIMARY KEY (id_rol),
    CONSTRAINT sice_uq_rol_cve_rol UNIQUE (cve_rol),
    CONSTRAINT sice_ch_rol_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_rol_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicec_rol IS 'Rol de la cuenta. Valores tomados de ROLES en app.py.';
COMMENT ON COLUMN estatus.sicec_rol.num_orden IS 'Orden en que se muestra en pantalla (R-09).';

CREATE TABLE estatus.sicec_estado_tarea (
    id_estado_tarea  integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_estado_tarea),
    cve_estado_tarea  varchar(30)  NOT NULL,
    des_estado_tarea  varchar(100) NOT NULL,
    num_orden  smallint     NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    ind_activo  boolean GENERATED ALWAYS AS (stp_baja IS NULL) STORED,
    CONSTRAINT sice_pk_estado_tarea PRIMARY KEY (id_estado_tarea),
    CONSTRAINT sice_uq_estado_tarea_cve_estado_tarea UNIQUE (cve_estado_tarea),
    CONSTRAINT sice_ch_estado_tarea_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_estado_tarea_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicec_estado_tarea IS 'Estado de una tarea del estatus. Valores tomados de ESTADOS en app.py.';
COMMENT ON COLUMN estatus.sicec_estado_tarea.num_orden IS 'Orden en que se muestra en pantalla (R-09).';

CREATE TABLE estatus.sicec_origen_registro (
    id_origen_registro  integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_origen_registro),
    cve_origen_registro  varchar(30)  NOT NULL,
    des_origen_registro  varchar(100) NOT NULL,
    num_orden  smallint     NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    ind_activo  boolean GENERATED ALWAYS AS (stp_baja IS NULL) STORED,
    CONSTRAINT sice_pk_origen_registro PRIMARY KEY (id_origen_registro),
    CONSTRAINT sice_uq_origen_registro_cve_origen_registro UNIQUE (cve_origen_registro),
    CONSTRAINT sice_ch_origen_registro_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_origen_registro_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicec_origen_registro IS 'De donde viene una tarea o un caso. Valores tomados de la columna origen de tareas y casos.';
COMMENT ON COLUMN estatus.sicec_origen_registro.num_orden IS 'Orden en que se muestra en pantalla (R-09).';

CREATE TABLE estatus.sicec_tipo_item_tfs (
    id_tipo_item_tfs  integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_tipo_item_tfs),
    cve_tipo_item_tfs  varchar(30)  NOT NULL,
    des_tipo_item_tfs  varchar(100) NOT NULL,
    num_orden  smallint     NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    ind_activo  boolean GENERATED ALWAYS AS (stp_baja IS NULL) STORED,
    CONSTRAINT sice_pk_tipo_item_tfs PRIMARY KEY (id_tipo_item_tfs),
    CONSTRAINT sice_uq_tipo_item_tfs_cve_tipo_item_tfs UNIQUE (cve_tipo_item_tfs),
    CONSTRAINT sice_ch_tipo_item_tfs_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_tipo_item_tfs_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicec_tipo_item_tfs IS 'Clase de elemento traído de TFS. Valores tomados de tfs_items.tipo en app.py.';
COMMENT ON COLUMN estatus.sicec_tipo_item_tfs.num_orden IS 'Orden en que se muestra en pantalla (R-09).';

CREATE TABLE estatus.sicec_agrupacion_caso (
    id_agrupacion_caso  integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_agrupacion_caso),
    cve_agrupacion_caso  varchar(30)  NOT NULL,
    des_agrupacion_caso  varchar(100) NOT NULL,
    num_orden  smallint     NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    ind_activo  boolean GENERATED ALWAYS AS (stp_baja IS NULL) STORED,
    CONSTRAINT sice_pk_agrupacion_caso PRIMARY KEY (id_agrupacion_caso),
    CONSTRAINT sice_uq_agrupacion_caso_cve_agrupacion_caso UNIQUE (cve_agrupacion_caso),
    CONSTRAINT sice_ch_agrupacion_caso_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_agrupacion_caso_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicec_agrupacion_caso IS 'Como se agrupan los casos de TFS en el correo. Valores tomados de clave_modulo en app.py.';
COMMENT ON COLUMN estatus.sicec_agrupacion_caso.num_orden IS 'Orden en que se muestra en pantalla (R-09).';

CREATE TABLE estatus.sicec_tipo_frase (
    id_tipo_frase  integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_tipo_frase),
    cve_tipo_frase  varchar(30)  NOT NULL,
    des_tipo_frase  varchar(100) NOT NULL,
    num_orden  smallint     NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    ind_activo  boolean GENERATED ALWAYS AS (stp_baja IS NULL) STORED,
    CONSTRAINT sice_pk_tipo_frase PRIMARY KEY (id_tipo_frase),
    CONSTRAINT sice_uq_tipo_frase_cve_tipo_frase UNIQUE (cve_tipo_frase),
    CONSTRAINT sice_ch_tipo_frase_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_tipo_frase_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicec_tipo_frase IS 'Clase de frase sugerida. Valores tomados de la pantalla de frases.';
COMMENT ON COLUMN estatus.sicec_tipo_frase.num_orden IS 'Orden en que se muestra en pantalla (R-09).';

CREATE TABLE estatus.sicec_tipo_respaldo (
    id_tipo_respaldo  integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_tipo_respaldo),
    cve_tipo_respaldo  varchar(30)  NOT NULL,
    des_tipo_respaldo  varchar(100) NOT NULL,
    num_orden  smallint     NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    ind_activo  boolean GENERATED ALWAYS AS (stp_baja IS NULL) STORED,
    CONSTRAINT sice_pk_tipo_respaldo PRIMARY KEY (id_tipo_respaldo),
    CONSTRAINT sice_uq_tipo_respaldo_cve_tipo_respaldo UNIQUE (cve_tipo_respaldo),
    CONSTRAINT sice_ch_tipo_respaldo_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_tipo_respaldo_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicec_tipo_respaldo IS 'Clase de respaldo antes de limpiar. Valores tomados de la ruta de limpiar.';
COMMENT ON COLUMN estatus.sicec_tipo_respaldo.num_orden IS 'Orden en que se muestra en pantalla (R-09).';

CREATE TABLE estatus.sicec_disparo_envio (
    id_disparo_envio  integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_disparo_envio),
    cve_disparo_envio  varchar(30)  NOT NULL,
    des_disparo_envio  varchar(100) NOT NULL,
    num_orden  smallint     NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    ind_activo  boolean GENERATED ALWAYS AS (stp_baja IS NULL) STORED,
    CONSTRAINT sice_pk_disparo_envio PRIMARY KEY (id_disparo_envio),
    CONSTRAINT sice_uq_disparo_envio_cve_disparo_envio UNIQUE (cve_disparo_envio),
    CONSTRAINT sice_ch_disparo_envio_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_disparo_envio_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicec_disparo_envio IS 'Quien disparo el envio. Valores tomados de historial.origen (incluye prueba a mi, app.py:3502).';
COMMENT ON COLUMN estatus.sicec_disparo_envio.num_orden IS 'Orden en que se muestra en pantalla (R-09).';

CREATE TABLE estatus.sicec_estado_envio (
    id_estado_envio  integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_estado_envio),
    cve_estado_envio  varchar(30)  NOT NULL,
    des_estado_envio  varchar(100) NOT NULL,
    num_orden  smallint     NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    ind_activo  boolean GENERATED ALWAYS AS (stp_baja IS NULL) STORED,
    CONSTRAINT sice_pk_estado_envio PRIMARY KEY (id_estado_envio),
    CONSTRAINT sice_uq_estado_envio_cve_estado_envio UNIQUE (cve_estado_envio),
    CONSTRAINT sice_ch_estado_envio_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_estado_envio_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicec_estado_envio IS 'Resultado del envio. Valores tomados de historial.estado.';
COMMENT ON COLUMN estatus.sicec_estado_envio.num_orden IS 'Orden en que se muestra en pantalla (R-09).';

CREATE TABLE estatus.sicec_opinion (
    id_opinion  integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_opinion),
    cve_opinion  varchar(30)  NOT NULL,
    des_opinion  varchar(100) NOT NULL,
    num_orden  smallint     NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    ind_activo  boolean GENERATED ALWAYS AS (stp_baja IS NULL) STORED,
    CONSTRAINT sice_pk_opinion PRIMARY KEY (id_opinion),
    CONSTRAINT sice_uq_opinion_cve_opinion UNIQUE (cve_opinion),
    CONSTRAINT sice_ch_opinion_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_opinion_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicec_opinion IS 'Opinion en la evaluacion de una pantalla. Valores tomados de OPINIONES en app.py.';
COMMENT ON COLUMN estatus.sicec_opinion.num_orden IS 'Orden en que se muestra en pantalla (R-09).';

CREATE TABLE estatus.sicec_dia_semana (
    id_dia_semana  integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_dia_semana),
    cve_dia_semana  varchar(30)  NOT NULL,
    des_dia_semana  varchar(100) NOT NULL,
    num_orden  smallint     NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    ind_activo  boolean GENERATED ALWAYS AS (stp_baja IS NULL) STORED,
    CONSTRAINT sice_pk_dia_semana PRIMARY KEY (id_dia_semana),
    CONSTRAINT sice_uq_dia_semana_cve_dia_semana UNIQUE (cve_dia_semana),
    CONSTRAINT sice_ch_dia_semana_cve_dia_semana CHECK (cve_dia_semana ~ '^[0-6]$'),
    CONSTRAINT sice_ch_dia_semana_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_dia_semana_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicec_dia_semana IS 'Dia de la semana; cve 0 = lunes, como en la 4.13. Valores tomados de DIAS en sice/ajustes.py.';
COMMENT ON COLUMN estatus.sicec_dia_semana.num_orden IS 'Orden en que se muestra en pantalla (R-09).';
COMMENT ON COLUMN estatus.sicec_dia_semana.cve_dia_semana IS '0 = lunes ... 6 = domingo, como la 4.13. En Java: java.time.DayOfWeek.getValue() - 1.';

CREATE TABLE estatus.sicec_saludo (
    id_saludo  integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_saludo),
    cve_saludo  varchar(30)  NOT NULL,
    des_saludo  varchar(100) NOT NULL,
    num_orden  smallint     NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    ind_activo  boolean GENERATED ALWAYS AS (stp_baja IS NULL) STORED,
    CONSTRAINT sice_pk_saludo PRIMARY KEY (id_saludo),
    CONSTRAINT sice_uq_saludo_cve_saludo UNIQUE (cve_saludo),
    CONSTRAINT sice_ch_saludo_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_saludo_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicec_saludo IS 'Saludo del correo. Valores tomados de SALUDOS en app.py.';
COMMENT ON COLUMN estatus.sicec_saludo.num_orden IS 'Orden en que se muestra en pantalla (R-09).';

CREATE TABLE estatus.sicec_tipo_destinatario (
    id_tipo_destinatario  integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_tipo_destinatario),
    cve_tipo_destinatario  varchar(30)  NOT NULL,
    des_tipo_destinatario  varchar(100) NOT NULL,
    num_orden  smallint     NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    ind_activo  boolean GENERATED ALWAYS AS (stp_baja IS NULL) STORED,
    CONSTRAINT sice_pk_tipo_destinatario PRIMARY KEY (id_tipo_destinatario),
    CONSTRAINT sice_uq_tipo_destinatario_cve_tipo_destinatario UNIQUE (cve_tipo_destinatario),
    CONSTRAINT sice_ch_tipo_destinatario_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_tipo_destinatario_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicec_tipo_destinatario IS 'Linea del correo en que va un destinatario. Valores tomados de los campos para y cc de proyectos.';
COMMENT ON COLUMN estatus.sicec_tipo_destinatario.num_orden IS 'Orden en que se muestra en pantalla (R-09).';

CREATE TABLE estatus.sicec_tipo_archivo (
    id_tipo_archivo  integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_tipo_archivo),
    cve_tipo_archivo  varchar(30)  NOT NULL,
    des_tipo_archivo  varchar(100) NOT NULL,
    num_orden  smallint     NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    ind_activo  boolean GENERATED ALWAYS AS (stp_baja IS NULL) STORED,
    CONSTRAINT sice_pk_tipo_archivo PRIMARY KEY (id_tipo_archivo),
    CONSTRAINT sice_uq_tipo_archivo_cve_tipo_archivo UNIQUE (cve_tipo_archivo),
    CONSTRAINT sice_ch_tipo_archivo_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_tipo_archivo_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicec_tipo_archivo IS 'Clase de archivo guardado en el NFS. Valores tomados de ADJUNTOS en app.py (la dona del correo se genera al enviar y no se guarda).';
COMMENT ON COLUMN estatus.sicec_tipo_archivo.num_orden IS 'Orden en que se muestra en pantalla (R-09).';

CREATE TABLE estatus.sicec_tipo_envio (
    id_tipo_envio  integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_tipo_envio),
    cve_tipo_envio  varchar(30)  NOT NULL,
    des_tipo_envio  varchar(100) NOT NULL,
    num_orden  smallint     NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    ind_activo  boolean GENERATED ALWAYS AS (stp_baja IS NULL) STORED,
    CONSTRAINT sice_pk_tipo_envio PRIMARY KEY (id_tipo_envio),
    CONSTRAINT sice_uq_tipo_envio_cve_tipo_envio UNIQUE (cve_tipo_envio),
    CONSTRAINT sice_ch_tipo_envio_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_tipo_envio_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicec_tipo_envio IS 'Para que programacion cuenta un dia. Valores tomados de dias_envio y dias_daily de proyectos.';
COMMENT ON COLUMN estatus.sicec_tipo_envio.num_orden IS 'Orden en que se muestra en pantalla (R-09).';

-- ------------------------------------------------------------------ Parametros
CREATE TABLE estatus.sicep_parametro (
    id_parametro  integer GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_parametro),
    cve_parametro  varchar(60)   NOT NULL,
    ref_valor      varchar(1000),
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_parametro PRIMARY KEY (id_parametro),
    CONSTRAINT sice_uq_parametro_cve_parametro UNIQUE (cve_parametro),
    CONSTRAINT sice_ch_parametro_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_parametro_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicep_parametro IS 'Configuracion general; antes tabla config (clave, valor).';

-- ------------------------------------------------------------------ Transaccionales
CREATE TABLE estatus.sicet_cuenta (
    id_cuenta  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_cuenta),
    cve_cuenta          varchar(50)   NOT NULL,
    nom_cuenta          varchar(150)  NOT NULL,
    ref_correo          varchar(254),
    id_rol              integer       NOT NULL,
    stp_ultimo_acceso   timestamptz,
    ind_pendiente       boolean       NOT NULL DEFAULT false,
    des_firma           varchar(2000),
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_cuenta PRIMARY KEY (id_cuenta),
    CONSTRAINT sice_uq_cuenta_cve_cuenta UNIQUE (cve_cuenta),
    CONSTRAINT sice_ch_cuenta_cve_minusculas CHECK (cve_cuenta = lower(cve_cuenta)),
    CONSTRAINT sice_ch_cuenta_correo_minusculas CHECK (ref_correo = lower(ref_correo)),
    CONSTRAINT sice_ch_cuenta_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_cuenta_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    CONSTRAINT sice_fk_rol_cuenta FOREIGN KEY (id_rol) REFERENCES estatus.sicec_rol (id_rol)
);
CREATE INDEX sicex_fk_rol_cuenta ON estatus.sicet_cuenta (id_rol);
COMMENT ON TABLE estatus.sicet_cuenta IS 'Cuenta de SICE: rol y perfil de remitente. La autenticacion es institucional (Directorio Activo, aprobado 18/12/2026): SICE no guarda contrasenas.';
COMMENT ON COLUMN estatus.sicet_cuenta.cve_cuenta IS 'Usuario de red del Directorio Activo, en minusculas. Es la llave con que el login institucional identifica a la persona.';
COMMENT ON COLUMN estatus.sicet_cuenta.ind_pendiente IS 'Cuenta cargada de la 4.13 que aun no se vincula a un usuario de red, o alta que espera aprobacion del jefe.';
COMMENT ON COLUMN estatus.sicet_cuenta.id_rol IS 'Autorizacion local de SICE (operativo o jefe); el Directorio Activo solo autentica.';

CREATE INDEX sicex_bt_cuenta_n_correo ON estatus.sicet_cuenta (ref_correo) WHERE stp_baja IS NULL;

CREATE TABLE estatus.sicet_proyecto (
    id_proyecto  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_proyecto),
    id_cuenta                bigint        NOT NULL,
    nom_proyecto             varchar(200)  NOT NULL,
    nom_destinatario         varchar(150),
    des_asunto               varchar(300),
    id_saludo                integer       NOT NULL,
    des_intro                varchar(4000),
    des_horario              varchar(200),
    des_titulo_cp            varchar(200),
    des_nota                 varchar(4000),
    des_cierre               varchar(2000),
    ref_hora_envio           varchar(5)    NOT NULL DEFAULT '18:00',
    ind_pausado              boolean       NOT NULL DEFAULT false,
    fec_ultimo_envio         date,
    cve_huella_envio         varchar(128),
    nom_proyecto_tfs         varchar(200),
    ref_consulta_hallazgos   varchar(500),
    ref_consulta_tareas      varchar(500),
    ref_consulta_casos       varchar(500),
    id_agrupacion_caso       integer       NOT NULL,
    ind_sync_antes           boolean       NOT NULL DEFAULT true,
    ind_incluir_hallazgos    boolean       NOT NULL DEFAULT true,
    ind_limpiar_concluidas   boolean       NOT NULL DEFAULT false,
    stp_ultima_sync          timestamptz,
    des_error_sync           varchar(2000),
    ref_carpeta_importacion  varchar(500),
    ref_patron_hallazgo      varchar(200),
    ref_patron_tarea         varchar(200),
    ref_patron_caso          varchar(200),
    ref_patron_hu            varchar(200),
    ref_importaciones        jsonb,
    ref_avance               jsonb,
    ref_enlace_tfs           varchar(1000),
    ref_dashboards           jsonb,
    ref_consulta_url         varchar(1000),
    stp_dashboards           timestamptz,
    nom_sprint_actual        varchar(100),
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_proyecto PRIMARY KEY (id_proyecto),
    CONSTRAINT sice_ch_proyecto_hora_envio CHECK (ref_hora_envio ~ '^([01][0-9]|2[0-3]):[0-5][0-9]$'),
    CONSTRAINT sice_ch_proyecto_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_proyecto_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    CONSTRAINT sice_fk_cuenta_proyecto FOREIGN KEY (id_cuenta) REFERENCES estatus.sicet_cuenta (id_cuenta),
    CONSTRAINT sice_fk_saludo_proyecto FOREIGN KEY (id_saludo) REFERENCES estatus.sicec_saludo (id_saludo),
    CONSTRAINT sice_fk_agrupacion_caso_proyecto FOREIGN KEY (id_agrupacion_caso) REFERENCES estatus.sicec_agrupacion_caso (id_agrupacion_caso)
);
CREATE INDEX sicex_fk_cuenta_proyecto ON estatus.sicet_proyecto (id_cuenta);
CREATE INDEX sicex_fk_saludo_proyecto ON estatus.sicet_proyecto (id_saludo);
CREATE INDEX sicex_fk_agrupacion_caso_proyecto ON estatus.sicet_proyecto (id_agrupacion_caso);
COMMENT ON TABLE estatus.sicet_proyecto IS 'Proyecto de pruebas con la configuracion de su correo de estatus (44 columnas en la 4.13).';
COMMENT ON COLUMN estatus.sicet_proyecto.ref_importaciones IS 'Excepcion BD-TIP-05 [PENDIENTE DE APROBAR por el responsable tecnico]: bitacora de importaciones de Excel propia de la app; no se consulta por SQL.';
COMMENT ON COLUMN estatus.sicet_proyecto.ref_avance IS 'Excepcion BD-TIP-05 [PENDIENTE DE APROBAR por el responsable tecnico]: avance por fase y enlaces del correo (clave enlaces); la pantalla lo lee completo; no se consulta por SQL.';
COMMENT ON COLUMN estatus.sicet_proyecto.ref_enlace_tfs IS 'URL del proyecto en TFS (boton Abrir en TFS); antes tfs_enlace.';
COMMENT ON COLUMN estatus.sicet_proyecto.ind_pausado IS 'Pausa operativa reversible: fuera del envio programado y de los KPI de activos. No es baja (eso es stp_baja). Carga: NOT activo de la 4.13.';
COMMENT ON COLUMN estatus.sicet_proyecto.ref_hora_envio IS 'Hora del dia HH:MM; se compara como texto igual que toca_enviar de la 4.13.';
COMMENT ON COLUMN estatus.sicet_proyecto.fec_ultimo_envio IS 'Dia del ultimo envio; evita reenviar el mismo dia (toca_enviar).';
COMMENT ON COLUMN estatus.sicet_proyecto.cve_huella_envio IS 'Huella para saber si el estatus cambio desde el ultimo envio.';
COMMENT ON COLUMN estatus.sicet_proyecto.ref_patron_hallazgo IS 'Un solo patron de nombre de archivo para importar hallazgos; no es lista (R-06).';
COMMENT ON COLUMN estatus.sicet_proyecto.ref_dashboards IS 'Excepcion BD-TIP-05 [PENDIENTE DE APROBAR por el responsable tecnico]: lista titulo|url de dashboards que edita la persona; se lee completa. [POR DEFINIR] pasarla a tabla hija.';

CREATE TABLE estatus.sicet_destinatario (
    id_destinatario  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_destinatario),
    id_proyecto            bigint       NOT NULL,
    id_tipo_destinatario   integer      NOT NULL,
    nom_destinatario       varchar(150),
    ref_correo             varchar(254) NOT NULL,
    num_orden              smallint,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_destinatario PRIMARY KEY (id_destinatario),
    CONSTRAINT sice_ch_destinatario_correo_minusculas CHECK (ref_correo = lower(ref_correo)),
    CONSTRAINT sice_ch_destinatario_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_destinatario_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    CONSTRAINT sice_fk_proyecto_destinatario FOREIGN KEY (id_proyecto) REFERENCES estatus.sicet_proyecto (id_proyecto),
    CONSTRAINT sice_fk_tipo_destinatario_destinatario FOREIGN KEY (id_tipo_destinatario) REFERENCES estatus.sicec_tipo_destinatario (id_tipo_destinatario)
);
CREATE INDEX sicex_fk_proyecto_destinatario ON estatus.sicet_destinatario (id_proyecto);
CREATE INDEX sicex_fk_tipo_destinatario_destinatario ON estatus.sicet_destinatario (id_tipo_destinatario);
COMMENT ON TABLE estatus.sicet_destinatario IS 'Destinatarios Para y CC del correo del proyecto; antes proyectos.para y proyectos.cc separados por punto y coma (R-06).';
COMMENT ON COLUMN estatus.sicet_destinatario.nom_destinatario IS 'Nombre que acompana al correo, si la persona lo escribio como Nombre <correo>.';

CREATE UNIQUE INDEX sicex_bt_destinatario_n_correo_vigente ON estatus.sicet_destinatario (id_proyecto, id_tipo_destinatario, ref_correo) WHERE stp_baja IS NULL;

CREATE TABLE estatus.sicet_estado_disenado (
    id_estado_disenado  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_estado_disenado),
    id_proyecto     bigint       NOT NULL,
    nom_estado_tfs  varchar(100) NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_estado_disenado PRIMARY KEY (id_estado_disenado),
    CONSTRAINT sice_ch_estado_disenado_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_estado_disenado_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    CONSTRAINT sice_fk_proyecto_estado_disenado FOREIGN KEY (id_proyecto) REFERENCES estatus.sicet_proyecto (id_proyecto)
);
CREATE INDEX sicex_fk_proyecto_estado_disenado ON estatus.sicet_estado_disenado (id_proyecto);
COMMENT ON TABLE estatus.sicet_estado_disenado IS 'Estados de TFS que cuentan un caso como disenado; antes proyectos.tfs_estados_disenado separado por comas (R-06). Sin filas = valor de sicep_parametro estados_disenado_default.';

CREATE UNIQUE INDEX sicex_bt_estado_disenado_n_estado_vigente ON estatus.sicet_estado_disenado (id_proyecto, lower(nom_estado_tfs)) WHERE stp_baja IS NULL;

CREATE TABLE estatus.sicet_dia_envio (
    id_dia_envio  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_dia_envio),
    id_proyecto    bigint  NOT NULL,
    id_tipo_envio  integer NOT NULL,
    id_dia_semana  integer NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_dia_envio PRIMARY KEY (id_dia_envio),
    CONSTRAINT sice_ch_dia_envio_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_dia_envio_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    CONSTRAINT sice_fk_proyecto_dia_envio FOREIGN KEY (id_proyecto) REFERENCES estatus.sicet_proyecto (id_proyecto),
    CONSTRAINT sice_fk_tipo_envio_dia_envio FOREIGN KEY (id_tipo_envio) REFERENCES estatus.sicec_tipo_envio (id_tipo_envio),
    CONSTRAINT sice_fk_dia_semana_dia_envio FOREIGN KEY (id_dia_semana) REFERENCES estatus.sicec_dia_semana (id_dia_semana)
);
CREATE INDEX sicex_fk_proyecto_dia_envio ON estatus.sicet_dia_envio (id_proyecto);
CREATE INDEX sicex_fk_tipo_envio_dia_envio ON estatus.sicet_dia_envio (id_tipo_envio);
CREATE INDEX sicex_fk_dia_semana_dia_envio ON estatus.sicet_dia_envio (id_dia_semana);
COMMENT ON TABLE estatus.sicet_dia_envio IS 'Dias de envio semanal y de daily de un proyecto; antes dias_envio y dias_daily separados por coma.';

CREATE UNIQUE INDEX sicex_bt_dia_envio_n_dia_vigente ON estatus.sicet_dia_envio (id_proyecto, id_tipo_envio, id_dia_semana) WHERE stp_baja IS NULL;

CREATE TABLE estatus.sicet_tarea (
    id_tarea  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_tarea),
    id_proyecto         bigint        NOT NULL,
    num_orden           integer,
    des_tarea           varchar(1000),
    id_estado_tarea     integer       NOT NULL,
    des_observacion     varchar(2000),
    id_origen_registro  integer       NOT NULL,
    num_item_tfs        integer,
    ind_recurrente      boolean       NOT NULL DEFAULT false,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_tarea PRIMARY KEY (id_tarea),
    CONSTRAINT sice_ch_tarea_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_tarea_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    CONSTRAINT sice_fk_proyecto_tarea FOREIGN KEY (id_proyecto) REFERENCES estatus.sicet_proyecto (id_proyecto),
    CONSTRAINT sice_fk_estado_tarea_tarea FOREIGN KEY (id_estado_tarea) REFERENCES estatus.sicec_estado_tarea (id_estado_tarea),
    CONSTRAINT sice_fk_origen_registro_tarea FOREIGN KEY (id_origen_registro) REFERENCES estatus.sicec_origen_registro (id_origen_registro)
);
CREATE INDEX sicex_fk_proyecto_tarea ON estatus.sicet_tarea (id_proyecto);
CREATE INDEX sicex_fk_estado_tarea_tarea ON estatus.sicet_tarea (id_estado_tarea);
CREATE INDEX sicex_fk_origen_registro_tarea ON estatus.sicet_tarea (id_origen_registro);
COMMENT ON TABLE estatus.sicet_tarea IS 'Tarea del estatus del proyecto, manual o traida de TFS.';

CREATE TABLE estatus.sicet_avance_caso_area (
    id_avance_caso_area  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_avance_caso_area),
    id_proyecto         bigint       NOT NULL,
    num_orden           integer,
    nom_area            varchar(300),
    num_identificados   integer      NOT NULL DEFAULT 0,
    num_disenados       integer      NOT NULL DEFAULT 0,
    id_origen_registro  integer      NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_avance_caso_area PRIMARY KEY (id_avance_caso_area),
    CONSTRAINT sice_ch_avance_caso_area_conteos CHECK (num_identificados >= 0 AND num_disenados >= 0),
    CONSTRAINT sice_ch_avance_caso_area_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_avance_caso_area_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    CONSTRAINT sice_fk_proyecto_avance_caso_area FOREIGN KEY (id_proyecto) REFERENCES estatus.sicet_proyecto (id_proyecto),
    CONSTRAINT sice_fk_origen_registro_avance_caso_area FOREIGN KEY (id_origen_registro) REFERENCES estatus.sicec_origen_registro (id_origen_registro)
);
CREATE INDEX sicex_fk_proyecto_avance_caso_area ON estatus.sicet_avance_caso_area (id_proyecto);
CREATE INDEX sicex_fk_origen_registro_avance_caso_area ON estatus.sicet_avance_caso_area (id_origen_registro);
COMMENT ON TABLE estatus.sicet_avance_caso_area IS 'Conteo de casos identificados y disenados por area; antes tabla casos.';

CREATE TABLE estatus.sicet_envio (
    id_envio  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_envio),
    id_proyecto        bigint,
    nom_proyecto       varchar(200)  NOT NULL,
    id_disparo_envio   integer       NOT NULL,
    ref_destinatarios  varchar(4100),
    des_asunto         varchar(300),
    id_estado_envio    integer       NOT NULL,
    des_detalle        varchar(4000),
    ind_sin_cambios    boolean       NOT NULL DEFAULT false,
    stp_envio          timestamptz   NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_envio PRIMARY KEY (id_envio),
    CONSTRAINT sice_ch_envio_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_envio_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    CONSTRAINT sice_fk_proyecto_envio FOREIGN KEY (id_proyecto) REFERENCES estatus.sicet_proyecto (id_proyecto),
    CONSTRAINT sice_fk_disparo_envio_envio FOREIGN KEY (id_disparo_envio) REFERENCES estatus.sicec_disparo_envio (id_disparo_envio),
    CONSTRAINT sice_fk_estado_envio_envio FOREIGN KEY (id_estado_envio) REFERENCES estatus.sicec_estado_envio (id_estado_envio)
);
CREATE INDEX sicex_fk_proyecto_envio ON estatus.sicet_envio (id_proyecto);
CREATE INDEX sicex_fk_disparo_envio_envio ON estatus.sicet_envio (id_disparo_envio);
CREATE INDEX sicex_fk_estado_envio_envio ON estatus.sicet_envio (id_estado_envio);
COMMENT ON TABLE estatus.sicet_envio IS 'Historial de envios; antes historial. id_proyecto nulo = resumen del equipo.';
COMMENT ON COLUMN estatus.sicet_envio.nom_proyecto IS 'Copia del nombre al enviar: el historial no cambia si el proyecto se renombra.';
COMMENT ON COLUMN estatus.sicet_envio.id_proyecto IS 'Nulo = resumen del equipo al jefe. No usar nulo para proyectos ya borrados.';
COMMENT ON COLUMN estatus.sicet_envio.stp_envio IS 'Momento del envio; en la carga conserva historial.fecha de la 4.13 y stp_alta queda como momento de la carga (R-05).';

CREATE INDEX sicex_bt_envio_n_proyecto_fecha ON estatus.sicet_envio (id_proyecto, stp_envio DESC);

CREATE TABLE estatus.sicet_item_tfs (
    id_item_tfs  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_item_tfs),
    id_proyecto          bigint        NOT NULL,
    id_tipo_item_tfs     integer       NOT NULL,
    num_item_tfs         integer       NOT NULL,
    des_titulo           varchar(500),
    tip_work_item_tfs    varchar(100),
    nom_estado_tfs       varchar(100),
    nom_asignado         varchar(150),
    nom_severidad        varchar(60),
    nom_prioridad        varchar(30),
    nom_area             varchar(300),
    des_etiquetas        varchar(1000),
    stp_creado_tfs       timestamptz,
    stp_modificado_tfs   timestamptz,
    ref_url              varchar(1000),
    nom_iteracion        varchar(300),
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_item_tfs PRIMARY KEY (id_item_tfs),
    CONSTRAINT sice_ch_item_tfs_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_item_tfs_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    CONSTRAINT sice_fk_proyecto_item_tfs FOREIGN KEY (id_proyecto) REFERENCES estatus.sicet_proyecto (id_proyecto),
    CONSTRAINT sice_fk_tipo_item_tfs_item_tfs FOREIGN KEY (id_tipo_item_tfs) REFERENCES estatus.sicec_tipo_item_tfs (id_tipo_item_tfs)
);
CREATE INDEX sicex_fk_proyecto_item_tfs ON estatus.sicet_item_tfs (id_proyecto);
CREATE INDEX sicex_fk_tipo_item_tfs_item_tfs ON estatus.sicet_item_tfs (id_tipo_item_tfs);
COMMENT ON TABLE estatus.sicet_item_tfs IS 'Copia local de elementos de TFS. Estado, severidad y prioridad son textos de TFS, no catalogos de SICE.';
COMMENT ON COLUMN estatus.sicet_item_tfs.des_etiquetas IS 'Etiquetas tal como las da TFS, separadas por punto y coma. Se queda como texto: es copia de TFS y se reemplaza en cada sincronizacion (R-06).';

CREATE UNIQUE INDEX sicex_bt_item_tfs_n_item_vigente ON estatus.sicet_item_tfs (id_proyecto, id_tipo_item_tfs, num_item_tfs) WHERE stp_baja IS NULL;

CREATE TABLE estatus.sicet_estatus_semanal (
    id_estatus_semanal  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_estatus_semanal),
    id_proyecto              bigint       NOT NULL,
    fec_semana               date         NOT NULL,
    stp_estatus              timestamptz  NOT NULL,
    num_cp_identificados     integer,
    num_cp_disenados         integer,
    por_avance_cp            numeric(5,2),
    num_hallazgos_abiertos   integer,
    num_hallazgos_total      integer,
    ref_tareas               jsonb,
    ref_casos                jsonb,
    des_nota                 varchar(4000),
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_estatus_semanal PRIMARY KEY (id_estatus_semanal),
    CONSTRAINT sice_ch_estatus_semanal_por_avance_cp CHECK (por_avance_cp BETWEEN 0 AND 100),
    CONSTRAINT sice_ch_estatus_semanal_fec_semana CHECK (EXTRACT(ISODOW FROM fec_semana) = 1),
    CONSTRAINT sice_ch_estatus_semanal_conteos CHECK (num_cp_identificados >= 0 AND num_cp_disenados >= 0 AND num_hallazgos_abiertos >= 0 AND num_hallazgos_total >= 0),
    CONSTRAINT sice_ch_estatus_semanal_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_estatus_semanal_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    CONSTRAINT sice_fk_proyecto_estatus_semanal FOREIGN KEY (id_proyecto) REFERENCES estatus.sicet_proyecto (id_proyecto)
);
CREATE INDEX sicex_fk_proyecto_estatus_semanal ON estatus.sicet_estatus_semanal (id_proyecto);
COMMENT ON TABLE estatus.sicet_estatus_semanal IS 'Foto semanal del estatus para el tablero del jefe.';
COMMENT ON COLUMN estatus.sicet_estatus_semanal.ref_tareas IS 'Excepcion BD-TIP-05 [PENDIENTE DE APROBAR por el responsable tecnico]: foto de las tareas de esa semana; no se consulta por SQL.';
COMMENT ON COLUMN estatus.sicet_estatus_semanal.ref_casos IS 'Excepcion BD-TIP-05 [PENDIENTE DE APROBAR por el responsable tecnico]: foto de los casos de esa semana; no se consulta por SQL.';
COMMENT ON COLUMN estatus.sicet_estatus_semanal.fec_semana IS 'Lunes de la semana, como lunes_de() de la 4.13 (app.py:853).';
COMMENT ON COLUMN estatus.sicet_estatus_semanal.stp_estatus IS 'Momento en que se guardo la foto; antes estatus_semanal.fecha.';

CREATE UNIQUE INDEX sicex_bt_estatus_semanal_n_semana_vigente ON estatus.sicet_estatus_semanal (id_proyecto, fec_semana) WHERE stp_baja IS NULL;

CREATE TABLE estatus.sicet_respaldo (
    id_respaldo  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_respaldo),
    id_proyecto       bigint  NOT NULL,
    id_tipo_respaldo  integer NOT NULL,
    ref_datos         jsonb   NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_respaldo PRIMARY KEY (id_respaldo),
    CONSTRAINT sice_ch_respaldo_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_respaldo_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    CONSTRAINT sice_fk_proyecto_respaldo FOREIGN KEY (id_proyecto) REFERENCES estatus.sicet_proyecto (id_proyecto),
    CONSTRAINT sice_fk_tipo_respaldo_respaldo FOREIGN KEY (id_tipo_respaldo) REFERENCES estatus.sicec_tipo_respaldo (id_tipo_respaldo)
);
CREATE INDEX sicex_fk_proyecto_respaldo ON estatus.sicet_respaldo (id_proyecto);
CREATE INDEX sicex_fk_tipo_respaldo_respaldo ON estatus.sicet_respaldo (id_tipo_respaldo);
COMMENT ON TABLE estatus.sicet_respaldo IS 'Respaldo antes de limpiar; la app conserva los 10 ultimos por proyecto (DU-13).';
COMMENT ON COLUMN estatus.sicet_respaldo.ref_datos IS 'Excepcion BD-TIP-05 [PENDIENTE DE APROBAR por el responsable tecnico]: filas respaldadas tal cual para restaurarlas; no se consulta por SQL.';

CREATE TABLE estatus.sicet_evaluacion (
    id_evaluacion  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_evaluacion),
    id_cuenta       bigint        NOT NULL,
    cve_pantalla    varchar(60)   NOT NULL,
    id_opinion      integer       NOT NULL,
    des_comentario  varchar(1000),
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_evaluacion PRIMARY KEY (id_evaluacion),
    CONSTRAINT sice_ch_evaluacion_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_evaluacion_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    CONSTRAINT sice_fk_cuenta_evaluacion FOREIGN KEY (id_cuenta) REFERENCES estatus.sicet_cuenta (id_cuenta),
    CONSTRAINT sice_fk_opinion_evaluacion FOREIGN KEY (id_opinion) REFERENCES estatus.sicec_opinion (id_opinion)
);
CREATE INDEX sicex_fk_cuenta_evaluacion ON estatus.sicet_evaluacion (id_cuenta);
CREATE INDEX sicex_fk_opinion_evaluacion ON estatus.sicet_evaluacion (id_opinion);
COMMENT ON TABLE estatus.sicet_evaluacion IS 'Opinion de una persona sobre una pantalla de la guia. No se usa para evaluar personas (regla comun 9).';

CREATE TABLE estatus.sicet_frase (
    id_frase  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_frase),
    id_tipo_frase  integer       NOT NULL,
    des_frase      varchar(1000) NOT NULL,
    num_orden      integer,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_frase PRIMARY KEY (id_frase),
    CONSTRAINT sice_ch_frase_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_frase_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    CONSTRAINT sice_fk_tipo_frase_frase FOREIGN KEY (id_tipo_frase) REFERENCES estatus.sicec_tipo_frase (id_tipo_frase)
);
CREATE INDEX sicex_fk_tipo_frase_frase ON estatus.sicet_frase (id_tipo_frase);
COMMENT ON TABLE estatus.sicet_frase IS 'Frases sugeridas al capturar tareas, observaciones y notas.';

CREATE TABLE estatus.sicet_archivo (
    id_archivo  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_archivo),
    id_proyecto        bigint        NOT NULL,
    id_tipo_archivo    integer       NOT NULL,
    id_respaldo        bigint,
    num_version        integer       NOT NULL DEFAULT 1,
    nom_original       varchar(255)  NOT NULL,
    ref_ruta_relativa  varchar(500)  NOT NULL,
    ref_mime           varchar(100)  NOT NULL,
    num_bytes          bigint        NOT NULL,
    cve_sha256         varchar(64)   NOT NULL,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_archivo PRIMARY KEY (id_archivo),
    CONSTRAINT sice_ch_archivo_cve_sha256 CHECK (cve_sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT sice_ch_archivo_num_bytes CHECK (num_bytes >= 0),
    CONSTRAINT sice_ch_archivo_num_version CHECK (num_version >= 1),
    CONSTRAINT sice_ch_archivo_ruta_relativa CHECK (ref_ruta_relativa !~ '(^/|\.\.|\\)'),
    CONSTRAINT sice_ch_archivo_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_archivo_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    CONSTRAINT sice_fk_proyecto_archivo FOREIGN KEY (id_proyecto) REFERENCES estatus.sicet_proyecto (id_proyecto),
    CONSTRAINT sice_fk_tipo_archivo_archivo FOREIGN KEY (id_tipo_archivo) REFERENCES estatus.sicec_tipo_archivo (id_tipo_archivo),
    CONSTRAINT sice_fk_respaldo_archivo FOREIGN KEY (id_respaldo) REFERENCES estatus.sicet_respaldo (id_respaldo)
);
CREATE INDEX sicex_fk_proyecto_archivo ON estatus.sicet_archivo (id_proyecto);
CREATE INDEX sicex_fk_tipo_archivo_archivo ON estatus.sicet_archivo (id_tipo_archivo);
CREATE INDEX sicex_fk_respaldo_archivo ON estatus.sicet_archivo (id_respaldo);
COMMENT ON TABLE estatus.sicet_archivo IS 'Metadatos de archivos en el NFS, como gpiat_archivo_proyecto de GPIA (R-11, aprobado 17/12/2026). El archivo vive en NFS_RUTA/SICE/<AMBIENTE>/<tipo>/; aqui solo la ruta relativa.';
COMMENT ON COLUMN estatus.sicet_archivo.ref_ruta_relativa IS 'Relativa a NFS_RUTA; sin / inicial, sin .. ni \ (contra path traversal). El micro ademas valida que quede dentro de la carpeta base.';
COMMENT ON COLUMN estatus.sicet_archivo.id_respaldo IS 'Solo para respaldo_tfs: el respaldo al que pertenece; antes ADJUNTOS/respaldos/<id>.';
COMMENT ON COLUMN estatus.sicet_archivo.cve_sha256 IS 'Huella del contenido para verificar que el archivo llego completo (regla comun 12).';
COMMENT ON COLUMN estatus.sicet_archivo.num_version IS 'Version del archivo; el micro da de baja la anterior. Una sola imagen_tfs vigente por proyecto: lo cuida el micro.';

CREATE UNIQUE INDEX sicex_bt_frase_n_frase_vigente ON estatus.sicet_frase (id_tipo_frase, des_frase) WHERE stp_baja IS NULL;

CREATE TABLE estatus.sicet_contacto (
    id_contacto  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_contacto),
    nom_contacto  varchar(150) NOT NULL,
    ref_correo    varchar(254) NOT NULL,
    nom_puesto    varchar(150),
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_contacto PRIMARY KEY (id_contacto),
    CONSTRAINT sice_ch_contacto_correo_minusculas CHECK (ref_correo = lower(ref_correo)),
    CONSTRAINT sice_ch_contacto_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_contacto_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL))
);
COMMENT ON TABLE estatus.sicet_contacto IS 'Agenda de destinatarios; antes agenda.';

CREATE UNIQUE INDEX sicex_bt_contacto_n_correo_vigente ON estatus.sicet_contacto (ref_correo) WHERE stp_baja IS NULL;

CREATE TABLE estatus.sicet_integrante (
    id_integrante  bigint GENERATED ALWAYS AS IDENTITY (SEQUENCE NAME estatus.sices_integrante),
    id_proyecto     bigint       NOT NULL,
    nom_integrante  varchar(150),
    ref_correo      varchar(254) NOT NULL,
    ind_lider       boolean      NOT NULL DEFAULT false,
    ind_copia       boolean      NOT NULL DEFAULT true,
    cve_usuario_alta      varchar(50)  NOT NULL,
    stp_alta              timestamptz  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cve_usuario_modifica  varchar(50),
    stp_modifica          timestamptz,
    cve_usuario_baja      varchar(50),
    stp_baja              timestamptz,
    CONSTRAINT sice_pk_integrante PRIMARY KEY (id_integrante),
    CONSTRAINT sice_ch_integrante_correo_minusculas CHECK (ref_correo = lower(ref_correo)),
    CONSTRAINT sice_ch_integrante_modifica CHECK ((stp_modifica IS NULL) = (cve_usuario_modifica IS NULL)),
    CONSTRAINT sice_ch_integrante_baja CHECK ((stp_baja IS NULL) = (cve_usuario_baja IS NULL)),
    CONSTRAINT sice_fk_proyecto_integrante FOREIGN KEY (id_proyecto) REFERENCES estatus.sicet_proyecto (id_proyecto)
);
CREATE INDEX sicex_fk_proyecto_integrante ON estatus.sicet_integrante (id_proyecto);
COMMENT ON TABLE estatus.sicet_integrante IS 'Integrantes del equipo del proyecto que van en copia.';

CREATE INDEX sicex_bt_integrante_n_correo ON estatus.sicet_integrante (ref_correo) WHERE stp_baja IS NULL;

