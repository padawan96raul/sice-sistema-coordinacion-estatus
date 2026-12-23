# Guía de despliegue de SICE en OpenShift

> Borrador del 21/12/2026 para que Operación lo revise. **No se ha desplegado en ningún ambiente.** Esta guía no trae
> valores de secretos ni hosts reales: donde falta un dato dice `[POR DEFINIR]`, y cada credencial se nombra por la
> clave que lleva en el Secret de OpenShift.

| | |
|---|---|
| Sistema | SICE · Sistema de Coordinación de Estatus |
| Componentes | Base PostgreSQL (migraciones V1 y V2), `mssice-cuentas`, `mssice-proyectos`, `mssice-tfs`, `mssice-envios`, `mssice-equipo` y `guisice-portal` |
| Ambientes | DS, QA y PR. Bases `sicesdds`, `sicesdqa` y `sicesdpr` |
| Plataforma | OpenShift, un Deployment por componente, ConfigMap y Secret por ambiente (igual que en GPIA) |
| Pipeline | Se supone GitLab CI. **El repositorio todavía no trae `.gitlab-ci.yml`**: `[POR DEFINIR]` |
| Dónde está el código | `migracion/` de este repositorio, rama `migracion-java` |

Mientras dure el paso 5 de [`plan-migracion.md`](plan-migracion.md) (un ciclo de estatus en paralelo), **la aplicación Flask
sigue siendo la que envía los correos**. Por eso, en QA y PR el relay y el programador se despliegan apagados (sección 4.4).

## 1. Prerrequisitos

Ninguno de estos depende del código; los da la Solicitud de Arquitectura (`plan-migracion.md`, sección 5).

| # | Qué | Quién | Estado |
|---|---|---|---|
| P-1 | Namespace de OpenShift por ambiente | Infraestructura | `[POR DEFINIR]` |
| P-2 | Servidor PostgreSQL (el DDL se probó en la 16; la versión de producción está pendiente) con las tres bases | DBA | `[POR DEFINIR]` |
| P-3 | Esquema del módulo. Las migraciones usan el marcador `estatus`; si el DBA asigna otro nombre, se cambia en V1 y V2 **antes** del primer despliegue | DBA | `[POR DEFINIR]` |
| P-4 | Usuarios por ambiente: `sice<amb>owner`, `sice<amb>app` (sin DELETE) y `sice<amb>lectura`, creados con `<arquetipos>/bd/usuarios-y-perfiles.sql` | DBA | `[POR DEFINIR]` |
| P-5 | Acceso al Directorio Activo desde el namespace (LDAP o LDAPS) | Infraestructura | `[POR DEFINIR]` |
| P-6 | Relay SMTP institucional: host, puerto, cuenta y buzón remitente | Arquitectura | `[POR DEFINIR]` |
| P-7 | Cuenta de servicio de TFS con su token, y que OpenShift llegue al servidor de TFS | Administración de TFS | `[POR DEFINIR]` |
| P-8 | Host del portal y forma de enrutar `/mssice-*` al micro que toca (sección 3) | Infraestructura | `[POR DEFINIR]` |
| P-9 | Las dos imágenes base de los micros: una de compilación con JDK 21 y Maven 3.9 (`BUILDER_IMAGE`) y una de ejecución con Java 21 (`RUNTIME_IMAGE`), de preferencia por digest. El `Dockerfile` de cada micro no trae valor por omisión y no construye sin ellas | Arquitectura | `[POR DEFINIR]` |
| P-10 | Imágenes de Node y Nginx aprobadas, de preferencia por digest (el portal trae unas observadas en `config/imagenes-contenedor.json`) | Arquitectura | `[POR DEFINIR]` |
| P-11 | Volumen NFS por ambiente (R-11), montado en `mssice-tfs` (lectura y escritura) y `mssice-envios` (lectura) en la ruta de `NFS_RUTA`. Lo usan las capturas de TFS y los dashboards del correo; sin él, esas dos funciones responden error y lo demás sigue | Infraestructura | `[POR DEFINIR]` |
| P-12 | Confirmar las siglas SICE con el CAT | Responsable del sistema | `[POR CONFIRMAR]` |

Herramientas de quien despliega: `oc` con permiso de edición en el namespace, JDK 21 y Maven (si la imagen se construye
fuera del pipeline), y `psql` para el DBA.

## 2. Qué se construye

| Componente | Cómo se construye | Puerto del contenedor | Ruta base |
|---|---|---|---|
| `mssice-cuentas` | `Dockerfile` del micro (multietapa: `mvn clean package` con pruebas → `/deployments/app.jar` en la imagen de ejecución) | 8080 (`PORT`) | `/mssice-cuentas` |
| `mssice-proyectos` | igual | 8080 (`PORT`) | `/mssice-proyectos` |
| `mssice-tfs` | igual | 8080 (`PORT`) | `/mssice-tfs` |
| `mssice-envios` | igual | 8080 (`PORT`) | `/mssice-envios` |
| `mssice-equipo` | igual | 8080 (`PORT`) | `/mssice-equipo` |
| `guisice-portal` | `Dockerfile` del portal (build multietapa: `npm ci`, `ng build --configuration production`, Nginx) | 8080 | `/` |

- `mvn clean package` corre las pruebas; **no se omiten** (`-DskipTests` no es parte del proceso). Al 21/12/2026 pasan:
  cuentas 34 y proyectos 21 (última corrida, 18/12/2026), tfs 73, envios 126 y equipo 52 (22/12/2026); el portal, 166 en `ng test` y
  `ng build` en verde.
- Imagen de un micro, desde su carpeta:
  `docker build --build-arg BUILDER_IMAGE=<P-9> --build-arg RUNTIME_IMAGE=<P-9> -t <registro>/mssice-<micro>:<versión> .`
  (o el equivalente del pipeline, con las mismas dos `build-arg`). Solo `pom.xml` y `src/` entran al build (`.dockerignore`).
  Maven baja las dependencias durante el build: si el namespace no sale a Maven Central, la imagen de compilación trae el
  `settings.xml` del repositorio interno (`[POR DEFINIR]` con Arquitectura). La imagen corre como `1001:0`, funciona con el UID
  arbitrario de OpenShift, fija `PORT=8080` y toma `JAVA_OPTS` (por omisión `-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError`).
  Se probó el 22/12/2026 con imágenes públicas en lugar de las de P-9 (Maven 3.9 con Temurin 21 y Temurin 21 JRE): los cinco
  construyen con sus pruebas; la de `mssice-envios` corrió con el UID 123456, validó V1 y V2 contra PostgreSQL 16 y respondió
  `health` 200 y 401 sin token; sin variables se detiene y nombra la que falta.
- El jar arranca con `java -jar <jar>`; todas las variables de la sección 4 son obligatorias y **ninguna tiene valor por
  omisión**: si falta una, el micro no arranca y el log nombra la propiedad.
- Las cinco copias de `V1__sice_ddl.sql` y `V2__sice_semillas_catalogos.sql` en `src/main/resources/db/migration` son
  idénticas byte a byte a las de `docs/migracion/sql/` (comprobado con SHA-256 el 21/12/2026). Si alguna cambia, Flyway ve un
  checksum distinto y ese micro no arranca: se corrige con una migración nueva, nunca editando una aplicada.

## 3. Enrutamiento

El portal llama a los micros con rutas relativas (`/mssice-cuentas/v1/...`, `/mssice-envios/v1/...`; ver
`guisice-portal/src/app/shared/constants/api.ts`). En producción no existe el proxy de `ng serve`, así que el host del portal
tiene que mandar cada prefijo a su Service:

| Prefijo | Service |
|---|---|
| `/` | `guisice-portal` (8080) |
| `/mssice-cuentas` | `mssice-cuentas` |
| `/mssice-proyectos` | `mssice-proyectos` |
| `/mssice-tfs` | `mssice-tfs` |
| `/mssice-envios` | `mssice-envios` |
| `/mssice-equipo` | `mssice-equipo` |

Se puede hacer con una Route por prefijo sobre el mismo host o con un reverse proxy; cuál usa la plataforma es `[POR DEFINIR]`
con Infraestructura (P-8). El `nginx.conf` del portal **no** hace de proxy hoy.

La carga de archivos (Excel del avance y archivos de TFS) llega hasta `IMPORTACION_MAX_ARCHIVO`: el límite de cuerpo del router
o del proxy tiene que ser al menos ese.

## 4. Variables por componente

Solo nombre y propósito. Lo marcado **Secret** va en el Secret de OpenShift del ambiente; lo demás, en el ConfigMap. Los valores
de ejemplo para la PC del desarrollador están en el `.env.example` de cada micro y no se copian a OpenShift.

### 4.1 Comunes a los cinco micros

| Variable | Propósito | Dónde | Notas por ambiente |
|---|---|---|---|
| `PORT` | Puerto HTTP del contenedor | ConfigMap | Igual al `containerPort` del Deployment |
| `TZ` | Zona horaria | ConfigMap | `America/Mexico_City`: los envíos programados y las alertas se calculan en hora de México |
| `SICE_BD_URL` | JDBC de la base, con `currentSchema=<esquema>` | ConfigMap | Base del ambiente y el esquema de P-3. Sin usuario ni contraseña en la URL |
| `SICE_BD_USER` | Usuario con el que trabaja el micro | **Secret** | Siempre `sice<amb>app`, nunca el owner ni `postgres` (BD-USR-02) |
| `SICE_BD_PASSWORD` | Su contraseña | **Secret** | |
| `POOL_MIN_IDLE`, `POOL_MAX_SIZE`, `POOL_IDLE_TIMEOUT`, `POOL_LIFETIME`, `POOL_CONNECTION_TIMEOUT` | Pool de conexiones (Hikari) | ConfigMap | `[POR DEFINIR]` con el DBA según las conexiones que admita el servidor: cinco micros × réplicas × `POOL_MAX_SIZE` |
| `JWT_SECRET` | Llave HS256 de los tokens | **Secret** | **La misma en los cinco micros** del ambiente y **distinta en cada ambiente**. Si no coincide, todo responde 401 |
| `JWT_ISSUER` | Emisor del token | ConfigMap | Igual en los cinco micros |
| `FLYWAY_MODO` | `migrar`, `validar` o `apagado` | ConfigMap | Ver sección 5 |
| `FLYWAY_BASELINE` | `true` solo si la base ya tenía las tablas | ConfigMap | `false` en una base nueva |
| `FLYWAY_USER` | Usuario de Flyway | **Secret** | Con `migrar`: el owner. Con `validar`: el usuario `app` |
| `FLYWAY_PASSWORD` | Su contraseña | **Secret** | |
| `JPA_SHOW_SQL` | Imprime el SQL en el log | ConfigMap | `false` en QA y PR |
| `DOCS_ENABLED`, `SWAGGER_ENABLED` | Publican OpenAPI y Swagger UI | ConfigMap | `false` en PR (como GPIA) |
| `SWAGGER_ROUTE` | Ruta de Swagger UI | ConfigMap | |
| `HEALTH_DETAILS` | Detalle de `/actuator/health` | ConfigMap | `never` en QA y PR |
| `SICE_LLAVE_CREDENCIALES` | Llave AES-256 (32 bytes en Base64) de «Mi conexión»: cifra la contraseña del Instituto de cada persona | **Secret** | Solo `mssice-cuentas`, `mssice-tfs` y `mssice-envios`, **la misma en los tres** y distinta en cada ambiente. Sin ella el micro no arranca. Cambiarla invalida las contraseñas guardadas: SICE las vuelve a pedir |

### 4.2 Solo `mssice-cuentas`

| Variable | Propósito | Dónde |
|---|---|---|
| `JWT_MINUTOS_ACCESO`, `JWT_MINUTOS_REFRESH` | Vigencia del token y de su renovación | ConfigMap. `[POR DEFINIR]`; en las pruebas se usaron 15 y 20. El access dura poco porque los demás micros no consultan los revocados |
| `SICE_AUTENTICACION` | `directorio` en OpenShift (Directorio Activo). `local` solo en el servidor del equipo en una PC | ConfigMap |
| `AD_URL` | Servidor del Directorio Activo | ConfigMap (P-5) |
| `AD_PRINCIPAL` | Plantilla del usuario con `{usuario}` | ConfigMap |
| `AD_EXIGIR_TLS` | Exige LDAPS o StartTLS | ConfigMap. `true` en QA y PR: la contraseña de red viaja en el bind |
| `AD_TIMEOUT_MS` | Tiempo máximo del bind | ConfigMap |

SICE no guarda contraseñas: el Directorio Activo solo autentica y el rol sale de `sicet_cuenta` (decisión del 18/12/2026).

### 4.3 Solo `mssice-tfs`

| Variable | Propósito | Dónde |
|---|---|---|
| `TFS_HABILITADO` | Prende la conexión con TFS. Con `false`, sincronizar responde 503 y la carga de archivos sigue | ConfigMap |
| `TFS_TOKEN` | Token de la cuenta de servicio (P-7). Puede ir vacío: entonces cada proyecto se sincroniza solo con la cuenta del Instituto de su dueño («Mi conexión») | **Secret** |
| `TFS_API_VERSION` | Versión de la API REST de TFS | ConfigMap |
| `TFS_HOSTS_PERMITIDOS` | Hosts de TFS a los que se puede mandar el token (la URL la escribe la persona) | ConfigMap |
| `TFS_TIMEOUT_MS` | Tiempo máximo de una llamada | ConfigMap |
| `IMPORTACION_MAX_ARCHIVO` | Tamaño máximo de un archivo importado (p. ej. `10MB`) | ConfigMap |
| `NFS_RUTA` | Carpeta donde está montado el NFS de SICE (P-11). El micro escribe en `SICE/<NFS_AMBIENTE>/` | ConfigMap, con el volumen montado en lectura y escritura |
| `NFS_AMBIENTE` | `DS`, `QA` o `PR`: la carpeta del ambiente dentro del NFS | ConfigMap |
| `PROGRAMADOR_HABILITADO` | Sincronización automática; con `true` y `TFS_HABILITADO=false` el micro no arranca | ConfigMap |

### 4.4 `mssice-envios` y `mssice-equipo` (relay SMTP)

Las dos usan el **mismo Secret** del relay.

| Variable | Propósito | Dónde |
|---|---|---|
| `ENVIO_SMTP_HABILITADO` | Prende el relay. Con `false`, «Enviar desde SICE» responde 503 y el `.eml` sigue | ConfigMap |
| `ENVIO_SMTP_HOST`, `ENVIO_SMTP_PUERTO`, `ENVIO_SMTP_STARTTLS` | Relay (P-6) | ConfigMap |
| `ENVIO_SMTP_USUARIO`, `ENVIO_SMTP_PASSWORD` | Cuenta del relay; vacías si no pide autenticación | **Secret** |
| `ENVIO_TIMEOUT_MS` | Tiempo máximo de conexión y envío | ConfigMap |
| `ENVIO_REMITENTE` | Buzón remitente | ConfigMap |
| `ENVIO_DOMINIOS_PERMITIDOS` | Dominios a los que se puede escribir; uno fuera detiene el envío completo | ConfigMap. En DS y QA, solo el dominio de pruebas: así un ambiente de prueba no escribe a personas reales (RN-22) |
| `PROGRAMADOR_HABILITADO` | Envío semanal (envios) o resumen al jefe (equipo). Con `true` y el relay apagado, el micro no arranca | ConfigMap |
| `IMPORTACION_MAX_ARCHIVO` | Solo envios: tamaño máximo del Excel del avance | ConfigMap |
| `NFS_RUTA` | Solo envios: la misma carpeta del NFS que usa `mssice-tfs`, para leer las capturas del correo | ConfigMap, con el volumen montado en solo lectura |

Si quien envía guardó su contraseña del Instituto en «Mi conexión», `mssice-envios` se autentica en `ENVIO_SMTP_HOST` con su cuenta y
el correo sale de su buzón; si no, sale por el relay con `ENVIO_SMTP_USUARIO`. Por eso el host tiene que aceptar autenticación de
usuarios del Instituto (puerto de envío con STARTTLS, normalmente 587) — `[POR DEFINIR]` con Infraestructura (P-6).

**Durante el paso 5** (paralelo con la app Flask): `ENVIO_SMTP_HABILITADO=false` y `PROGRAMADOR_HABILITADO=false` en envios y
equipo, para que nadie reciba dos correos. Prenderlos es una decisión del responsable del sistema y una aprobación vale para un
envío (regla común 14).

### 4.5 `guisice-portal`

No lee variables al correr: todo se resuelve en el build. Lo único que cambia por ambiente es la ruta de la sección 3. Las
imágenes se pasan como argumentos del build: `NODE_IMAGE` y `NGINX_IMAGE` (P-10).

### 4.6 Lo que no va en variables

`tfs_sync_minutos`, `aviso_horas`, `tfs_estados_cerrados` y la configuración del resumen al jefe viven en `sicep_parametro`
y se cambian desde el portal. Las frases sugeridas viven en `sicet_frase` y las administra el jefe desde la pantalla Frases.

## 5. Base de datos

| Ambiente | `FLYWAY_MODO` | `FLYWAY_USER` | Quién aplica V1 y V2 |
|---|---|---|---|
| DS | `migrar` en `mssice-cuentas`; `validar` en los otros cuatro (propuesta) | owner en cuentas; `app` en los demás | El primer arranque de `mssice-cuentas` |
| QA y PR | `validar` en los cinco | `app` | El DBA, con `psql` y el owner |

Por qué solo un micro migra en DS (propuesta, a confirmar con el DBA): los cinco traen las mismas migraciones y Flyway las
serializa con su candado, pero así el owner queda en un solo Secret.

Pasos del DBA en QA y PR:

1. Respaldo de la base del ambiente (`pg_dump` con el owner). En el primer despliegue la base está vacía; el respaldo sirve a
   partir del segundo.
2. Aplicar en orden, dentro de una transacción y con `ON_ERROR_STOP`:
   `docs/migracion/sql/V1__sice_ddl.sql` y después `V2__sice_semillas_catalogos.sql`.
3. Registrar las dos versiones en `flyway_schema_history` del esquema (o arrancar una sola vez un micro con `migrar` y el owner,
   lo que el DBA prefiera). Sin ese registro, `validar` no deja arrancar a ningún micro.
4. Dar los permisos al usuario `app` sobre el esquema y sus secuencias (SELECT, INSERT, UPDATE; sin DELETE).

**Resultado esperado**: 32 tablas en el esquema, los 15 catálogos `sicec_*` con sus filas y ninguna tabla en `public`.

```sql
SELECT count(*) FROM information_schema.tables WHERE table_schema = '<esquema>';   -- 32 más flyway_schema_history
SELECT version, success FROM <esquema>.flyway_schema_history ORDER BY installed_rank;  -- 1 y 2, true
```

La primera cuenta de jefe se da de alta con un INSERT del DBA en `sicet_cuenta` (usuario de red y rol `jefe`), porque la
pantalla Cuentas exige ya ser jefe. El script exacto es `[POR DEFINIR]`.

## 6. Orden de despliegue

Cada paso se verifica antes de seguir.

| # | Paso | Resultado esperado |
|---|---|---|
| 1 | Base de datos (sección 5) | Las consultas de la sección 5 dan lo esperado |
| 2 | ConfigMaps y Secrets del ambiente | `oc get configmap,secret` los lista; ningún valor de secreto en el ConfigMap |
| 3 | `mssice-cuentas` | Log `Started MssiceCuentasApplication`; health `UP`; en DS, Flyway aplicó 2 migraciones |
| 4 | `mssice-proyectos` | Health `UP`; Flyway validó (sin migraciones pendientes) |
| 5 | `mssice-tfs` | Health `UP`. Con `TFS_HABILITADO=true`, una sincronización de prueba (sección 7) |
| 6 | `mssice-envios` | Health `UP`; con el relay apagado, «Enviar desde SICE» deshabilitado en el portal |
| 7 | `mssice-equipo` | Health `UP` |
| 8 | `guisice-portal` | La raíz responde el HTML de SICE; un asset inexistente responde 404, no el HTML |
| 9 | Rutas (sección 3) | `/mssice-cuentas/actuator/health` responde por el host del portal |

Si un micro no arranca, el log dice qué falta: una variable sin definir nombra la propiedad; una migración distinta dice
«Validate failed». No se arregla cambiando `FLYWAY_MODO` a `migrar` en QA o PR.

## 7. Verificación después del despliegue

Con un usuario de red de pruebas por rol. Nada de esto envía correos ni toca datos reales.

| # | Qué | Cómo | Esperado |
|---|---|---|---|
| V-1 | Salud | `curl https://<host>/<micro>/actuator/health` para los cinco | `{"status":"UP"}`. Solo comprueba que el proceso responde; la base se comprueba en V-3 |
| V-2 | Sin sesión | `curl https://<host>/mssice-proyectos/v1/proyectos` | 401 con el sobre JSON |
| V-3 | Login | Entrar al portal con el usuario de red del jefe | Entra; arriba dice su nombre y «Jefe de área» |
| V-4 | Lectura | Proyectos, Equipo y Frases | Cargan sin el modal de error |
| V-5 | Rol | Entrar con un operativo y abrir `.../privado/frases` por URL | Lo regresa a Proyectos; el menú no muestra Cuentas ni Frases |
| V-6 | Escritura | El operativo registra un proyecto «(demo)», captura su avance y descarga el `.eml` | 200; el `.eml` abre en Outlook como borrador |
| V-7 | Relay apagado | En Correo de estatus | «Enviar desde SICE» deshabilitado con su aviso |
| V-8 | TFS (si está prendido) | «Sincronizar hallazgos» en un proyecto de prueba con una consulta de un host permitido | Conteos y hora de la última sincronización; con un host fuera de la lista, 400 |
| V-9 | Documentación en PR | `curl https://<host>/mssice-cuentas/<SWAGGER_ROUTE>` y `.../docs/api-docs` | 404 |

Al terminar, se da de baja el proyecto «(demo)» desde el portal.

## 8. Reversa

| Caso | Qué hacer | Cómo saber que funcionó |
|---|---|---|
| Un micro o el portal falla después de subir una versión nueva | `oc rollout undo deployment/<componente>` (o volver a la etiqueta de imagen anterior en el pipeline) | `oc rollout status` termina; la verificación de la sección 7 pasa otra vez |
| La versión nueva trae una migración (V3 en adelante) y falla | No se revierte en caliente: Flyway solo avanza. El DBA restaura el respaldo del paso 5.1 o aplica una migración correctiva; después se regresa la imagen anterior | `flyway_schema_history` sin la versión fallida y los micros validan |
| **Primer despliegue** (no hay versión anterior) | `oc scale deployment/<componente> --replicas=0` para los seis. La app Flask sigue en uso en cada PC (paso 5 del plan) | Nadie depende de SICE en OpenShift; los operativos siguen con su app local |
| Se prendió el relay o el programador y no debía | `ENVIO_SMTP_HABILITADO=false` y `PROGRAMADOR_HABILITADO=false` en el ConfigMap y `oc rollout restart` de envios y equipo | El portal muestra el relay apagado; ningún envío nuevo con disparo `programado` en el historial |
| Se filtró un secreto | Rotarlo en su origen (DBA, AD, TFS, relay), actualizar el Secret y reiniciar los micros que lo usan. Si es `JWT_SECRET`, todas las sesiones se cierran | Los tokens viejos responden 401 |

La baja de datos nunca es DELETE desde la aplicación (el usuario `app` no lo tiene). La retención de bajas la corre el owner con
`docs/migracion/sql/mantenimiento/retencion-bajas.sql`.

## 9. Contactos por rol

| Rol | Para qué | Quién |
|---|---|---|
| Responsable del sistema | Decide prender el relay y el programador, y retirar la app Flask | `[POR DEFINIR]` |
| Dueño técnico | Dudas del código y de esta guía | `[POR DEFINIR]` |
| DBA | Migraciones, usuarios, respaldo y restauración | `[POR DEFINIR]` |
| Infraestructura / OpenShift | Namespace, rutas, NFS, imágenes | `[POR DEFINIR]` |
| Administración de TFS | Cuenta de servicio y su token | `[POR DEFINIR]` |
| Mesa de correo | Relay SMTP | `[POR DEFINIR]` |

## 10. Pendientes que bloquean o cambian esta guía

- `.gitlab-ci.yml` o pipeline: no existe en el repositorio. Los `Dockerfile` de los micros sí, esperando las imágenes de P-9.
- Enrutamiento de `/mssice-*` (P-8) y límite de cuerpo para las cargas.
- Las sondas de OpenShift usarían `/actuator/health`, que hoy solo responde `ping`. Si Arquitectura pide que la readiness
  revise la base, se prende el indicador `db` de Actuator en un cambio aparte.
- Programador: hoy es `@Scheduled` dentro de envios, tfs y equipo con candado en la base (varias réplicas no duplican envíos).
  Si la plataforma prefiere un CronJob, cambia el código (`plan-migracion.md`, sección 4).
- La captura automática de dashboards y el OCR de la imagen de la consulta (la 4.13 los hacía en la PC): `[POR DEFINIR]`; hoy la persona
  sube las capturas en Datos de TFS.
- Carga de los datos de cada PC (paso 6 del plan): `docs/migracion/carga/` y `mapeo-carga-4.13.md`; va después del paralelo.
- Script de la primera cuenta de jefe (sección 5).
