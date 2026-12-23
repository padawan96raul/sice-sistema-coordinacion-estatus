# Revisión DBA del DDL de SICE

- **Revisor:** agente `imss-bd:dba-postgresql`, en solo lectura, el 17/12/2026. Revisó el DDL contra la norma imss-bd y contra el código de la 4.13.
- **Veredicto:** aprobable con cambios. No hubo hallazgos de severidad crítica; hubo 2 de severidad alta, 10 media, 6 baja y 1 informativa.
- **Archivos corregidos:** [`sql/V1__sice_ddl.sql`](sql/V1__sice_ddl.sql) y [`sql/V2__sice_semillas_catalogos.sql`](sql/V2__sice_semillas_catalogos.sql). Sustituyen a `sice-ddl-propuesto.sql`; su versión anterior queda en el historial de git.
- **Falta:** que el DBA humano revise el resultado. El agente no sustituye al DBA (regla común 1).

## Estado de cada hallazgo

| ID | Sev. | Hallazgo | Qué se hizo | ¿Decide una persona? |
|---|---|---|---|---|
| H-01 | ALTA | `ind_envio_activo` era en realidad el estado activo/pausado del proyecto | Pasó a `ind_pausado` (pausa reversible, distinta de la baja), con COMMENT | **Aprobado** el 17/12/2026 (registrado en `AGENTS.md`). |
| H-02 | ALTA | `tim_` es para horas en `numeric`, no para una hora del día | Pasó a `ref_hora_envio varchar(5)` con CHECK `HH:MM` | **Aprobado** el 17/12/2026: texto `HH:MM` con CHECK (registrado en `AGENTS.md`). |
| H-03 | MEDIA | El saludo es una lista cerrada guardada como texto | Nuevo catálogo `sicec_saludo` y FK `id_saludo` | — |
| H-04 | MEDIA | Las PK `integer` en transaccionales | Pasaron a `bigint` las PK `sicet_*` y las FK que apuntan a ellas | — |
| H-05 | MEDIA | `ref_enlaces jsonb` guardaba una URL (`tfs_enlace`) | Pasó a `ref_enlace_tfs varchar(1000)`. Los enlaces del correo siguen en `ref_avance` | — (mapeo comprobado en `proyecto_form.html:112`) |
| H-06 | MEDIA | `ultimo_envio` es una fecha | Pasó a `fec_ultimo_envio date` | — |
| H-07 | MEDIA | El UNIQUE de días chocaba con la baja lógica | Ahora es el índice único parcial `sicex_bt_dia_envio_n_dia_vigente`. Probado: se da de baja y se vuelve a dar de alta | La regla general se propone a imss-bd (ver abajo) |
| H-08 | MEDIA | Faltaba `'prueba a mí'` en `sicec_disparo_envio` | Se agregó la cve `prueba_propia` | — |
| H-09 | MEDIA | `\set`, `CREATE SCHEMA` y semillas en un solo script rompen Flyway | Se dividió en V1 (DDL) y V2 (semillas con `ON CONFLICT DO NOTHING`). V1 no tiene `\set`, `search_path` ni `CREATE SCHEMA` | — |
| H-10 | MEDIA | Hay datos huérfanos en la 4.13 (usuarios sin cuenta; respaldos e historial sin proyecto) | Se agregó la regla de carga en el plan, §3 | **Sí:** decidir si se descartan o se asignan a una cuenta «migración» |
| H-11 | MEDIA | `nom_tipo_wi` es una abreviatura | Pasó a `tip_work_item_tfs` | — |
| H-12 | MEDIA | La baja de un proyecto no se propagaba a sus hijos | Regla en el encabezado de V1 y en el plan: la hace el microservicio en la misma transacción, con prueba | — |
| H-13 | BAJA | El COMMENT de `ref_dashboards` era inexacto | COMMENT corregido; se marcó `[POR DEFINIR]` pasarlo a tabla hija | Opcional |
| H-14 | BAJA | Los `jsonb` citaban «uso 1» de BD-TIP-05, que no aplica | Los COMMENT dicen ahora «Excepción BD-TIP-05 [PENDIENTE DE APROBAR]» | **Sí:** el responsable técnico aprueba la excepción y se registra en `AGENTS.md` |
| H-15 | BAJA | `ref_destinatarios` podía quedar corto | Pasó a `varchar(4100)`. Medir el máximo real al cargar | — |
| H-16 | BAJA | `sicet_caso_prueba` guarda conteos por área, no casos | Se renombró a `sicet_avance_caso_area` | — |
| H-17 | BAJA | Los conteos de tablas no cuadraban | Corregidos: 14 transaccionales + 1 de parámetros + 13 catálogos = 28. Tras R-06 y R-11: 17 + 1 + 15 = 33. Con login institucional sale `sicet_restablecimiento`: 16 + 1 + 15 = 32 | — |
| H-18 | BAJA | `pantalla` guarda códigos, no nombres | Pasó a `cve_pantalla` | — (comprobado en `app.py:2254`) |
| H-19 | INFO | `id_proyecto` nulo en `sicet_envio` significaba dos cosas | COMMENT: nulo = resumen del equipo. Los huérfanos de la 4.13 no se cargan con nulo | — |

## Recomendaciones aplicadas

- **R-02:**
  - CHECK de que `fec_semana` es lunes (corregido el 18/12/2026; antes era un formato de semana ISO erróneo).
  - CHECK de contadores `>= 0`.
  - Correo en minúsculas en `sicet_cuenta` y `sicet_integrante`.
- **R-07:** `sicep_parametro.ref_valor`. En el plan, se anotó no cargar `clave_sesion` ni las rutas locales.
- **R-01:** se agregaron COMMENT en las columnas nuevas o renombradas de `sicet_proyecto`.

## Recomendaciones para el microservicio, aplicadas el 17/12/2026

| ID | Qué se hizo | Dónde | Pendiente |
|---|---|---|---|
| R-02 | CHECK `cve_dia_semana ~ '^[0-6]$'`. COMMENT con la conversión `DayOfWeek.getValue() - 1` | V1 | — |
| R-03 | Índices de búsqueda **no únicos** por correo en `sicet_cuenta` y `sicet_integrante`, e índice `sicet_envio (id_proyecto, stp_envio DESC)` | V1 | Convertir los de correo en únicos cuando los conteos previos den 0 repetidos |
| R-04 | Índices únicos parciales que sirven de destino al upsert (`sicex_bt_frase_n_frase_vigente`, además de los de TFS, días y destinatarios). Script de retención para el owner | V1 y `sql/mantenimiento/retencion-bajas.sql` | Días de retención `[POR DEFINIR]` (`sicep_parametro.dias_retencion_baja`). Programar el upsert en el micro |
| R-05 | `sicet_envio.stp_envio timestamptz NOT NULL` | V1 | — |
| R-06 | `ref_para` y `ref_cc` → `sicet_destinatario` con catálogo `sicec_tipo_destinatario`. `ref_estados_disenado` → `sicet_estado_disenado`, con valor por omisión en `sicep_parametro`. `des_etiquetas` se queda como texto (es copia de TFS). `ref_patron_*` no son listas | V1 y V2 | — |
| R-08 | Los UNIQUE llevan el nombre de la columna (`sice_uq_rol_cve_rol`) | V1 | — |
| R-09 | `num_orden smallint NOT NULL` en los 14 catálogos; las semillas lo llenan | V1 y V2 | — |
| R-10 | Traducción de valores y columnas, consultas de conteo previo sobre SQLite y script de carga probado con la demo | [`mapeo-carga-4.13.md`](mapeo-carga-4.13.md), `sql/mantenimiento/conteos-previos-carga.sql` y `carga/` | Confirmar que una tarea sin estado se carga como `pendiente` |
| R-11 | **Aprobado el 17/12/2026: NFS como en GPIA.** Tabla `sicet_archivo` con versión, ruta relativa, MIME, tamaño y SHA-256, y CHECK contra `/` inicial, `..` y `\`. Catálogo `sicec_tipo_archivo` (`imagen_tfs`, `dashboard`, `respaldo_tfs`). Salen `ref_imagen_tfs` y `stp_imagen_tfs` de `sicet_proyecto` | V1, V2 y plan §4 | Solicitar el volumen NFS en la Solicitud de Arquitectura |

## Correcciones encontradas al probar la carga (18/12/2026)

- **`cve_semana` (R-02):** el CHECK de semana ISO (`2026-W51`) era erróneo, porque la 4.13 guarda la fecha del lunes. Ahora la columna es `fec_semana date`, con CHECK `ISODOW = 1`. `fecha` pasa a `stp_estatus timestamptz`.
- **Cuentas sin `usuario_id`:** no son huérfanas, son cuentas sin firma, como la del jefe. Así queda en `conteos-previos-carga.sql`.
- **Hash de contraseñas:** están en formato werkzeug y Spring no los lee. Se resolvió con el login institucional, aprobado el 18/12/2026: salen `cve_hash_clave`, `num_intentos`, `stp_bloqueo_hasta`, `ind_cambiar_clave` y `sicet_restablecimiento`.

## Regla propuesta a imss-bd

«Todo UNIQUE de negocio en una tabla con baja lógica es un índice único parcial `WHERE stp_baja IS NULL`,
o bien el servicio reactiva la fila». Esta propuesta se tramita con `base-proponer-mejora`; no la decide
este proyecto.

## Comprobado en PostgreSQL 16 local (base vacía)

- V1 corre sin errores.
- V2 corre dos veces sin error.
- Resultado:
  - 32 tablas.
  - 0 nombres de 63 caracteres o más.
  - 0 nombres de constraint generados.
  - 0 FK sin índice.
  - 0 tipos prohibidos.
  - 0 FK a transaccionales que no sean `bigint`.
- El CHECK de la hora rechaza `25:00`.
- Un día de envío dado de baja se puede volver a dar de alta.
- Un upsert repetido sobre `sicet_frase` deja una sola fila.
- `retencion-bajas.sql`:
  - con `-v dias=90`, borra la frase dada de baja hace 100 días;
  - sin la variable, se detiene.
- `sicet_archivo` rechaza las rutas `/etc/passwd`, `SICE/../x` y `SICE\x`.
- `conteos-previos-carga.sql` corre sobre la copia de una base de demostración vacía.
- No se probó con Flyway.
