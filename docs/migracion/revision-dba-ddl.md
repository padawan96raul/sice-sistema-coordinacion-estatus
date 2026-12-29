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

## Revisión de la V4 (plantillas y «Mi conexión»), 23/12/2026

- **Revisor:** agente `imss-bd:dba-postgresql`, en solo lectura y sin ejecutar nada. Revisó
  [`sql/V4__sice_plantillas_y_conexion.sql`](sql/V4__sice_plantillas_y_conexion.sql) contra la norma imss-bd y contra el código de los micros.
- **Veredicto:** aprobable con cambios. Hubo 0 hallazgos bloqueantes, 1 alto, 2 medios y 4 bajos.
- **No se aplicó nada al DDL.** La corrección propuesta es una **V5 nueva**: V4 ya está aplicada en la demo y en la PC del jefe, y
  editarla rompería el checksum de Flyway. Falta que la revisen el DBA y el responsable.

| ID | Sev. | Hallazgo | Propuesta | ¿Decide una persona? |
|---|---|---|---|---|
| V4-01 | ALTA | A `sicet_conexion_institucional` le faltan `stp_baja` y `cve_usuario_baja`, con su CHECK (BD-CTL-01, BD-BAJ-03) | Agregarlos en V5 | El DBA |
| V4-02 | MEDIA | La contraseña cifrada se queda aunque la cuenta se dé de baja; el usuario `app` no borra | `ref_cifrado` anulable, CHECK «solo la fila vigente tiene secreto» y, al dar de baja la cuenta, dar de baja la conexión y vaciar `ref_cifrado` en la misma transacción | **Sí, el responsable:** es una regla de negocio |
| V4-03 | MEDIA | El rol de lectura (reportes, soporte) vería `ref_cifrado`. Sin la llave no se descifra, pero no lo necesita | `GRANT SELECT` por columnas, sin `ref_cifrado`. Lo corre el DBA fuera de Flyway | El DBA |
| V4-04 | BAJA | `ref_cifrado varchar(1000)` puede quedar corto con 256 caracteres de 3 bytes (≈1067) | `varchar(1100)` | — |
| V4-05 | BAJA | `ref_usuario varchar(150)`, pero el servicio acepta hasta 151 (50 + `\` + 100): da 500 en vez de 400 | `varchar(151)` o acotar la validación | — |
| V4-06 | BAJA | Los 30 días de vigencia salen de `stp_modifica`; si alguien llena la auditoría en los UPDATE de tfs/envios, la vigencia se reinicia sin cambiar la contraseña | Columna propia `stp_captura` | — |
| V4-07 | BAJA | `sicex_bt_plantilla_correo_n_nombre_vigente` mide 42 caracteres; lo recomendado es hasta 40 (BD-NOM-03) | Renombrarlo (opcional) | Opcional |

**Lo que no encontró mal:** los nombres, el identity con `SEQUENCE NAME`, los tipos (todo texto con longitud, `stp_` con zona horaria,
sin `text`, ENUM ni JSON), las FK sin `CASCADE` y con índice, los seis campos y los CHECK de las plantillas, el índice único parcial
sobre `lower(nom_plantilla)` y la semilla.

**Lo que encontró fuera del DDL, corregido el mismo día en el código:**

- **Riesgo de bloquear la cuenta del Instituto.** El programador de TFS y el envío semanal volvían a probar una contraseña ya rechazada
  en cada vuelta. Ahora `deCuenta` trae `ind_rechazada` y ni TFS ni el correo se conectan hasta que la persona la guarda otra vez.
- **Rechazo falso.** Una sincronización que todavía usaba la contraseña anterior podía marcar como rechazada la recién guardada.
  `marcarRechazo` ahora exige que siga guardada la misma contraseña (`AND ref_cifrado = :refCifrado`).
- Las dos se comprobaron en PostgreSQL 16 con V1 a V4. La segunda dio `UPDATE 0` con la contraseña vieja y `UPDATE 1` con la vigente.
  Hay pruebas nuevas en `mssice-tfs` y `mssice-envios`.

**Quedan como recomendación:**
- Ligar el cifrado AES-GCM a `id_cuenta` con datos asociados, para que el secreto no pueda copiarse de una fila a otra.
- `sicet_credencial` de la V3 tiene el mismo faltante que V4-01.

### Estado tras la V5 (29/12/2026)

El responsable decidió V4-02 el 28/12/2026: **al dar de baja una cuenta se borra su contraseña del Instituto**, como protocolo de
seguridad. Se hizo [`sql/V5__sice_conexion_baja.sql`](sql/V5__sice_conexion_baja.sql), copiada idéntica en los cinco micros.

| ID | Estado |
|---|---|
| V4-01 | Corregido en V5: `stp_baja` y `cve_usuario_baja`, con el CHECK de coherencia |
| V4-02 | Corregido en V5 y en `mssice-cuentas`: la baja de la cuenta da de baja la conexión y deja `ref_cifrado` en NULL en la misma transacción. Un CHECK impide que una conexión de baja conserve el secreto. La V5 aplicó lo mismo a las cuentas que ya estaban de baja |
| V4-03 | **Pendiente del DBA**: el `GRANT` por columnas va fuera de Flyway |
| V4-04, V4-05 | Corregidos en V5: `varchar(1100)` y `varchar(151)` |
| V4-06 | Corregido en V5: `stp_captura` propia. Los 30 días salen de ahí |
| V4-07 | No se aplicó (era opcional): renombrar un índice ya creado no cambia nada funcional |
| (recomendación) | Agregado en V5: un CHECK de formato `v1:` impide guardar una contraseña en claro |

**Comprobado:**
- En PostgreSQL 16, con V1 a V5 sobre datos:
  - la cuenta que ya estaba de baja perdió su secreto al migrar;
  - los tres CHECK rechazaron una baja con secreto, una reactivación sin secreto y una contraseña en claro;
  - la reactivación con un secreto nuevo pasó.
- En la demo, con Flyway aplicando la V5 sobre datos existentes:
  - baja de la cuenta → la contraseña desaparece;
  - reactivación → SICE la pide de nuevo y TFS responde `CONEXION_INSTITUCIONAL_REQUERIDA`;
  - al capturarla otra vez, TFS vuelve a leer.

**Falta:** que el DBA humano revise la V5 y aplique V4-03.

## Revisión previa de la V5 (29/12/2026)

Revisión previa para el DBA, con la norma de `bd-estandares` (protocolo de auditoría y matriz de severidad).
**No sustituye al DBA humano.**

**Alcance:**
- Archivos: `sql/V5__sice_conexion_baja.sql` y `sicet_conexion_institucional` como queda tras V4 + V5.
- Base: PostgreSQL 16, siglas `sice`, esquema marcador `estatus`.
- Estado de la tabla: nueva, aún no desplegada en QA ni en PR.

| ID | Severidad | Objeto | Evidencia | Impacto | Corrección | Regla | Estado |
|---|---|---|---|---|---|---|---|
| V5-01 | MEDIA (probable) | Reactivación de la cuenta | Estática. El access token dura 15 min y los micros no consultan la lista de revocados. Si la persona guarda su contraseña en el mismo instante en que el jefe la da de baja, la fila puede quedar vigente con secreto bajo una cuenta de baja. El CHECK es por fila y no ve `sicet_cuenta`. TFS y el correo no la usan, porque filtran `c.stp_baja`, pero al reactivar la cuenta volvería a servir | La contraseña sobreviviría a la baja en una carrera de milisegundos | Al reactivar una cuenta, por el alta del jefe o por «Solicita tu cuenta», se da de baja cualquier conexión vigente en la misma transacción | Sin ID (escenario adverso «reactivación tras una baja» del protocolo) | **Corregido en `mssice-cuentas`** (3 pruebas) |
| V5-02 | BAJA | `sice_ch_conexion_institucional_formato` | Estática. Al agregarse, el CHECK valida las filas existentes: un `ref_cifrado` fuera de formato detiene la migración y los micros no arrancan | Riesgo bajo: toda fila de V4 la escribió `CifradorConexion` (`v1:` + Base64 estándar) | Antes de aplicar V5 en un ambiente con datos, correr la consulta previa de abajo | Sin ID | Abierto, para el DBA |
| V5-03 | INFORMATIVA | Tuplas muertas | Conocimiento de PostgreSQL: tras el UPDATE, la versión anterior de la fila, con el cifrado, sigue en disco hasta que pasa el VACUUM | Sin la llave no se descifra | Dejar el autovacuum. Tras una baja masiva, `VACUUM sicet_conexion_institucional` | Sin ID | Informativo |
| V5-04 | INFORMATIVA | `stp_captura NOT NULL` sin `DEFAULT` | Estática | Es intencional: la escribe el servicio, y un INSERT que la omita falla en vez de iniciar 30 días falsos | — | — | Conforme |
| V5-05 | INFORMATIVA | Carga inicial con `cve_usuario_baja = 'MIGRACION'` | Estática | Usa el mismo usuario que las semillas de V2 | — | — | Conforme |

**Conformidades:**
- BD-CTL-01: la tabla ya tiene los seis campos de control.
- BD-BAJ-03: CHECK del par de baja y del de modificación.
- BD-BAJ-04: reactivar vacía el par de baja y llena el de modificación (`ConexionServiceImpl.guardar` sobre la fila existente).
- BD-NOM-14: nada en `public`.

**Consulta previa (V5-02)**, de solo lectura. Debe dar 0:

```sql
SELECT count(*) FROM estatus.sicet_conexion_institucional WHERE ref_cifrado !~ '^v1:[A-Za-z0-9+/]+={0,2}$';
```

**V4-03 (permisos del rol de lectura):**
- Script para el DBA en [`sql/mantenimiento/permisos-lectura-conexion.sql`](sql/mantenimiento/permisos-lectura-conexion.sql), con los marcadores `{{ESQUEMA}}` y `{{ROL_LECTURA}}`. Lo corre fuera de Flyway, después de la V5.
- Probado en PostgreSQL 16 con los roles del arquetipo, corriéndolo dos veces:
  - el rol de lectura lee las 13 columnas y se le niega `ref_cifrado`;
  - para ese rol, `SELECT *` sobre esta tabla deja de funcionar: se nombran las columnas;
  - el rol de la aplicación sigue leyendo el cifrado.

**Pruebas:**
- Hechas, por ejecución en PostgreSQL 16:
  - V1 a V5 sobre datos;
  - los tres CHECK;
  - el script de permisos;
  - la V5 aplicada por Flyway en la demo y en la PC del responsable.
- No hechas:
  - la V5 en una base del Instituto;
  - la carrera de V5-01 con dos sesiones reales (se cubrió con pruebas unitarias del servicio).

**Rollback:**
- El esquema se revierte quitando los tres CHECK y las tres columnas.
- **Las contraseñas borradas no se recuperan, y así se quiere.** Cada persona la vuelve a capturar.

**Visto bueno propuesto: apto para pruebas.** «Apto para producción» lo da el DBA tras ejecutar en su base de prueba.
