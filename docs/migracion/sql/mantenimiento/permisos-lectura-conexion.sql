-- SICE · V4-03 (revisión DBA de la V4): el rol de lectura no ve la contraseña cifrada de «Mi conexión».
--
-- Lo corre el DBA, como owner, DESPUÉS de la V5 y fuera de Flyway (los permisos no van en las migraciones del micro).
-- Se corre una vez por ambiente. Es idempotente: se puede repetir sin cambiar el resultado.
-- Antes de correrlo, cambia los marcadores:
--   {{ESQUEMA}}    el esquema del módulo, el que asignó el DBA (en el DDL se usa «estatus»)
--   {{ROL_LECTURA}} el rol de grupo de lectura, p. ej. sice_rol_lectura (BD-USR-04)
--
-- Por qué: el usuario de lectura (reportes, soporte) recibe SELECT sobre todas las tablas del esquema, también por
-- ALTER DEFAULT PRIVILEGES. Sin la llave SICE_LLAVE_CREDENCIALES el cifrado no se puede leer, pero ese rol no lo necesita
-- (mínimo privilegio). El rol de la aplicación no cambia: sigue con SELECT, INSERT y UPDATE.
--
-- Efecto que debe conocer quien hace reportes: en esta tabla, `SELECT *` deja de funcionar para el rol de lectura
-- («permission denied»); se nombran las columnas.

BEGIN;

REVOKE SELECT ON {{ESQUEMA}}.sicet_conexion_institucional FROM {{ROL_LECTURA}};

GRANT SELECT (
    id_conexion_institucional, id_cuenta, ref_usuario,
    stp_rechazo_tfs, stp_rechazo_correo, stp_ultimo_uso, stp_captura,
    stp_alta, cve_usuario_alta, stp_modifica, cve_usuario_modifica, stp_baja, cve_usuario_baja
) ON {{ESQUEMA}}.sicet_conexion_institucional TO {{ROL_LECTURA}};

COMMIT;

-- Comprobación (debe dar una fila por columna, y ninguna para ref_cifrado):
-- SELECT column_name FROM information_schema.column_privileges
--  WHERE table_schema = '{{ESQUEMA}}' AND table_name = 'sicet_conexion_institucional'
--    AND grantee = '{{ROL_LECTURA}}' AND privilege_type = 'SELECT' ORDER BY 1;
--
-- Reversa (vuelve a dar la tabla completa):
-- REVOKE SELECT ON {{ESQUEMA}}.sicet_conexion_institucional FROM {{ROL_LECTURA}};
-- GRANT SELECT ON {{ESQUEMA}}.sicet_conexion_institucional TO {{ROL_LECTURA}};
