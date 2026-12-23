# Mapeo de carga: de `estatus.db` (4.13) a PostgreSQL (SICE)

Este documento atiende la recomendación R-10 de la [revisión DBA](revision-dba-ddl.md). Dice, columna por columna, qué hace
el script de carga, [`carga/cargar_4_13.py`](carga/cargar_4_13.py), probado con la base de demostración
(ver [`carga/LEEME.md`](carga/LEEME.md)).

## Reglas generales

1. **Copias, no originales.** Se trabaja sobre una copia de cada `estatus.db`. Antes se respalda el original.
2. **Conteos previos.** Primero se corre [`sql/mantenimiento/conteos-previos-carga.sql`](sql/mantenimiento/conteos-previos-carga.sql)
   sobre cada copia. Cada número distinto de 0 se decide antes de cargar:
   - huérfanos: H-10, pendiente de decisión;
   - valores sin catálogo;
   - longitudes mayores que el DDL;
   - correos repetidos.
   La consulta se probó contra una base de demostración vacía.
3. **Ids nuevos.** Se generan ids nuevos, con una tabla de correspondencia en memoria por PC (`id_viejo → id_nuevo`).
   No se usa `OVERRIDING SYSTEM VALUE`, porque los ids de dos PC chocan. Si alguna vez se usa, al final va
   `setval` en cada secuencia (BD-IDN-06).
4. **Auditoría.** `cve_usuario_alta = 'MIGRACION'` y `stp_alta` = momento de la carga. La fecha original va en la
   columna de negocio cuando existe (`stp_envio`, `stp_estatus`). Si no hay columna para la fecha original, se pierde
   y se acepta.
5. **Hacia atrás.** Todo en una transacción por PC. Si falla, no queda nada a medias. Hay que contar las filas
   antes y después.

## Traducción de valores a catálogos

| Columna 4.13 | Valor 4.13 | Catálogo SICE | cve |
|---|---|---|---|
| `cuentas.rol` | `operativo` / `jefe` | `sicec_rol` | igual |
| `tareas.estado` | `Concluido`, `En proceso`, `Pendiente`, `Bloqueado`, `Cancelado` | `sicec_estado_tarea` | `concluido`, `en_proceso`, `pendiente`, `bloqueado`, `cancelado` |
| `tareas.estado` | nulo o fuera de lista | — | **`pendiente`**, y se anota en el reporte de carga `[POR CONFIRMAR]` |
| `tareas.origen`, `casos.origen` | `manual` / `tfs` / nulo | `sicec_origen_registro` | `manual` / `tfs` / nulo → `manual` (la 4.13 ya trata nulo como manual, `app.py:1031`) |
| `tfs_items.tipo` | `hu`, `hallazgo`, `tarea`, `caso` | `sicec_tipo_item_tfs` | igual |
| `proyectos.tfs_casos_agrupar` | `area`, `tag`, `titulo`, nulo | `sicec_agrupacion_caso` | igual; nulo → `area` |
| `proyectos.saludo` | `auto`, `Buenos días`, `Buenas tardes`, `Buenas noches` | `sicec_saludo` | `auto`, `buenos_dias`, `buenas_tardes`, `buenas_noches` |
| `frases.tipo` | `tarea`, `observacion`, `nota` | `sicec_tipo_frase` | igual |
| `respaldos.tipo` | `estatus`, `tfs` | `sicec_tipo_respaldo` | igual |
| `historial.origen` | `manual`, `programado`, `prueba a mí` | `sicec_disparo_envio` | `manual`, `programado`, `prueba_propia` |
| `historial.estado` | `enviado`, `borrador`, `modo prueba`, `error` | `sicec_estado_envio` | `enviado`, `borrador`, `modo_prueba`, `error` |
| `evaluaciones.opinion` | `util`, `mejorar`, `descartar` | `sicec_opinion` | igual |
| `proyectos.dias_envio` / `dias_daily` | `"0,1,2,3,4"` | `sicet_dia_envio` | una fila por día, con `sicec_tipo_envio` = `semanal` o `daily` y `sicec_dia_semana` cve = el número |

## Columnas que cambian de forma

| 4.13 | SICE | Cómo |
|---|---|---|
| `usuarios` + `cuentas` | `sicet_cuenta` | Se unen por `cuentas.usuario_id`. Una cuenta sin `usuario_id` (el jefe) no es huérfana: se carga sin firma. `firma` → `des_firma`. `usuario` → el usuario de red del CSV `--mapa-cuentas`. Si no está en el mapa, se carga el mismo usuario y `ind_pendiente = true`. |
| `proyectos.usuario_id` | `sicet_proyecto.id_cuenta` | Se pasa por la cuenta que tiene ese `usuario_id`. Si no la hay, es un huérfano (H-10). |
| `proyectos.para` / `cc` | `sicet_destinatario` | `separar_correos()` de la 4.13. `Nombre <correo>` → `nom_destinatario` + `ref_correo` en minúsculas. Se quitan los repetidos. |
| `proyectos.tfs_estados_disenado` | `sicet_estado_disenado` | Se separa por comas. Si es igual al valor por omisión, no se cargan filas: se usa `sicep_parametro.estados_disenado_default`. |
| `proyectos.activo` | `ind_pausado` | `NOT activo` (H-01). |
| `proyectos.hora_envio` | `ref_hora_envio` | Igual si cumple `HH:MM`; si no, `18:00`, y se reporta. |
| `proyectos.ultimo_envio` | `fec_ultimo_envio` | Fecha ISO → `date`. |
| `proyectos.tfs_enlace` | `ref_enlace_tfs` | Igual (H-05). |
| `proyectos.avance_json`, `tfs_importaciones`, `tfs_dashboards` | `ref_avance`, `ref_importaciones`, `ref_dashboards` | Se valida que sea JSON. `tfs_dashboards` son líneas `título \| url`: se convierten a un arreglo JSON. |
| `cuentas.hash`, `intentos`, `bloqueado_hasta`, `cambiar_clave` | — | No se cargan: login institucional (plan §3, «Acceso»). |
| `historial.fecha` | `sicet_envio.stp_envio` | Hora local de México → `timestamptz` (R-05). |
| `historial.proyecto_id` nulo | `id_proyecto` nulo | Solo si `proyecto_nombre = 'Resumen del equipo'`. Un proyecto borrado no se carga con nulo (H-19). |
| `estatus_semanal.semana` | `fec_semana` | Es la fecha del lunes (`lunes_de()`, `app.py:853`), no una semana ISO. Si no es lunes, se omite la fila. |
| `estatus_semanal.fecha` | `stp_estatus` | Momento en que se guardó la foto. `avance_cp` → `por_avance_cp`. |
| `evaluaciones.cuenta` | `id_cuenta` | Se busca por `cve_cuenta`. `pantalla` → `cve_pantalla`. |
| `agenda.creado`, `respaldos.fecha` | `stp_alta` | Se pierde la fecha original: esas tablas no tienen otra columna de fecha. |
| `restablecimientos` | — | No se carga: con login institucional no hay restablecimiento de contraseña. |

## Lo que no se carga

- **`config.clave_sesion`:** es un secreto y va a un Secret de OpenShift (R-07).
- **Las rutas locales de `config` y `proyectos.import_carpeta`:** en un pod no existen.

## Archivos (R-11, NFS como en GPIA)

| 4.13 (carpeta `adjuntos` de cada PC) | SICE |
|---|---|
| `proyectos.tfs_imagen` | El archivo se copia a `NFS_RUTA/SICE/<AMBIENTE>/imagen_tfs/v1_<nombre>`. Una fila en `sicet_archivo` con tipo `imagen_tfs`. |
| `proyecto_<id>_dashboard_<n>.png` | `.../dashboard/v1_<nombre>`. Tipo `dashboard`. |
| `adjuntos/respaldos/<id>/*` | `.../respaldo_tfs/v1_<nombre>`. Tipo `respaldo_tfs`, con `id_respaldo` del respaldo ya cargado. |
| `proyecto_<id>_dona.png` y `adjuntos/anteriores/` | No se cargan: la dona se genera al enviar. |

Al copiar se calcula el SHA-256 y se compara en destino (regla común 12).
- **Las tablas de catálogo:** ya vienen en `V2__sice_semillas_catalogos.sql`.
