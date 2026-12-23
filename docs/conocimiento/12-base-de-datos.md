# SICE · Base de datos

## Propósito
Guardar proyectos, estatus, historial y cuentas en cada PC.

## Pantalla
No aplica.

## API
No aplica. Acceso directo con `sqlite3` desde `app.py` (`conectar()`, con `PRAGMA foreign_keys = ON`).

## Datos
SQLite `estatus.db`, 15 tablas: `config`, `usuarios`, `proyectos`, `tareas`, `casos`, `historial`, `tfs_items`,
`estatus_semanal`, `cuentas`, `restablecimientos`, `respaldos`, `evaluaciones`, `frases`, `agenda`, `integrantes`.
Esquema: `ESQUEMA` en `app.py` y copia en `02_FORMATOS_JSON/esquema_bd.sql`.

## Reglas
- Para agregar una columna: al `CREATE TABLE` de `ESQUEMA` **y** a `MIGRACIONES` (que solo aplica a bases existentes).
- Para quitar una: a `COLUMNAS_RETIRADAS` (4.13). Toda migración hace respaldo antes.
- RN-21: sin contraseñas ni tokens en la base.

## Lo que salió bien
Migraciones aditivas con respaldo automático: ninguna actualización pide pasos manuales.

## Retos
Contra la norma de BD del IMSS (`imss-bd`), que aplica a PostgreSQL y Oracle: sin siglas ni prefijos, todo
`TEXT`, fechas como texto, sin auditoría ni baja lógica, listas como texto libre y 5 FK faltantes. En SQLite
local se aceptó así; el detalle está en el diagnóstico y en `docs/migracion/`.

## Pendientes
El DDL PostgreSQL propuesto con siglas SICE: `docs/migracion/sql/` (V1 DDL y V2 semillas), revisado por el agente DBA en `docs/migracion/revision-dba-ddl.md`.

## Relacionados
`09-mantenimiento.md`, `01-arquitectura-y-ejecucion.md`.
