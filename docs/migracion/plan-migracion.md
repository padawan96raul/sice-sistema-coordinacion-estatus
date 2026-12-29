# Plan de migración de SICE al stack institucional (Plan B)

**Estado:** en curso. El 18/12/2026 la persona responsable decidió migrar a Java (Spring Boot) y Angular para
que otros sistemas usen SICE por API. Ya existe `mssice-proyectos` en `migracion/` (ver `migracion/LEEME.md`).
Siguen pendientes la consulta al CAT y la Solicitud de Arquitectura (sección 5).

**Fuentes:** imss-desarrollo (`backend-imss`, `frontend-imss`, `solicitud-arquitectura`), imss-bd
(`bd-estandares`, `bd-plan-migracion`), y la aplicación v4.13 (`06_CODIGO/estatus-correos`).
Lo que no tiene fuente se marca `[POR DEFINIR]` o `[POR CONFIRMAR]`.

## 1. De dónde partimos

| Hoy (v4.13) | Por qué no cumple el stack institucional |
|---|---|
| Flask 3 + Jinja, un proceso por PC en 127.0.0.1 (RN-20) | El stack pide microservicios Java 21 / Spring Boot 4 y un portal Angular 21 en OpenShift |
| SQLite `estatus.db` en cada PC | La norma imss-bd pide PostgreSQL con siglas, auditoría y baja lógica |
| Correo por Outlook COM (PowerShell) | Solo funciona en Windows con la sesión de la persona abierta |
| TFS con la sesión de Windows de la persona | No hay sesión de Windows en un pod |
| OCR de Windows y carpeta compartida del equipo | Dependen del equipo de cada persona |

## 2. Componentes destino

Los nombres siguen el patrón de los arquetipos (`ms<siglas>-<función>`, `gui<siglas>-<nombre>`);
`[POR CONFIRMAR]` con Arquitectura.

| Componente | Responsabilidad | Rutas de la v4.13 que absorbe |
|---|---|---|
| `mssice-cuentas` | Inicio de sesión contra el Directorio Activo, emisión del JWT, cuentas y roles de SICE | login, cuentas (restablecer desaparece) |
| `mssice-proyectos` | Proyectos, integrantes, agenda | proyectos, agenda |
| `mssice-tfs` | Sincronizar e importar de TFS, dashboards | sincronizar, importar, dashboards |
| `mssice-envios` | Avance del correo (actividades, casos, ejecución), frases sugeridas, copia al jefe de área, armar el correo, programar, enviar, historial, respaldos | avance, frases, vista previa, enviar, programador, historial |
| `mssice-equipo` | Tablero del jefe, estatus semanal, alertas, evaluaciones | equipo, tablero, guía |
| `guisice-portal` | Portal Angular 21 zoneless con PrimeNG y el sistema de diseño Cartillas | las 28 pantallas |

Todos los micros responden con el sobre `ResponseServiceDto`. La regla de 26 h (`equipo.py:244`) y
`AVISO_HORAS = 48` pasan a `mssice-equipo` como parámetros en `sicep_parametro`.

Opción más pequeña: un solo micro `mssice-estatus` con todo, más el portal. Es menos trabajo y basta para
un equipo de QA. Se decide en la Solicitud de Arquitectura.

## 3. Base de datos

- DDL propuesto, listo para Flyway: [`sql/V1__sice_ddl.sql`](sql/V1__sice_ddl.sql) y
  [`sql/V2__sice_semillas_catalogos.sql`](sql/V2__sice_semillas_catalogos.sql). Tiene 32 tablas: 16 transaccionales,
  1 de parámetros y 15 catálogos. Corrió sin errores en un PostgreSQL 16 local vacío, y además se comprobó:
  - ningún constraint con nombre generado (`_pkey`, `_fkey`, `_key`, `_check`);
  - toda FK tiene su índice;
  - no hay `text`, `json` ni `varchar` sin longitud;
  - el CHECK de baja rechaza `stp_baja` sin `cve_usuario_baja`;
  - identity `ALWAYS` rechaza un id escrito a mano.
- Ya lo revisó el agente `imss-bd:dba-postgresql`: aprobable con cambios, aplicados en [`revision-dba-ddl.md`](revision-dba-ddl.md). H-01 y H-02 aprobadas el 17/12/2026. Faltan el DBA humano y las decisiones H-10 y H-14.
- Correspondencia con SQLite:

| SQLite (4.13) | PostgreSQL (SICE) |
|---|---|
| `config` | `sicep_parametro` |
| `usuarios` + `cuentas` | `sicet_cuenta` (son 1 a 1) |
| `restablecimientos` | No pasa: login institucional |
| `proyectos` | `sicet_proyecto`, más `sicet_dia_envio` (antes `dias_envio`/`dias_daily`), `sicet_destinatario` (antes `para`/`cc`) y `sicet_estado_disenado` (antes `tfs_estados_disenado`) |
| `tareas` | `sicet_tarea` |
| `casos` | `sicet_avance_caso_area` |
| `historial` | `sicet_envio` |
| `tfs_items` | `sicet_item_tfs` |
| `estatus_semanal` | `sicet_estatus_semanal` |
| `respaldos` | `sicet_respaldo` |
| `evaluaciones` | `sicet_evaluacion` |
| `frases` | `sicet_frase` |
| `agenda` | `sicet_contacto` |
| `integrantes` | `sicet_integrante` |
| textos con lista cerrada | 14 catálogos `sicec_*` (rol, estado de tarea, origen, tipo de elemento de TFS, agrupación, tipo de frase, tipo de respaldo, disparo, estado de envío, opinión, día, saludo, tipo de destinatario, tipo de envío) |

- Los `DELETE` de la app (limpiar tareas, frases, respaldos viejos) pasan a baja lógica con `stp_baja`.
- Dar de baja un proyecto da de baja, en la misma transacción, a sus tareas, conteos de casos, elementos de TFS,
  integrantes, días, estatus semanales y respaldos vigentes. Lo hace el microservicio (sin triggers) y lleva prueba.
- Pendiente de diseño, `[POR DEFINIR]`:
  - separar la configuración de TFS de `sicet_proyecto` en su propia tabla (ficha 04);
  - pasar `ref_dashboards` a una tabla hija (H-13).
- Mapeo de carga columna por columna: [`mapeo-carga-4.13.md`](mapeo-carga-4.13.md).
- Retención de bajas: [`sql/mantenimiento/retencion-bajas.sql`](sql/mantenimiento/retencion-bajas.sql). La corre el owner; `app` no tiene DELETE.

### Carga de los datos de cada PC

Hoy cada analista tiene su `estatus.db`. Para pasarlas a una sola base:

1. Un script de carga lee cada `estatus.db` y escribe en PostgreSQL con `OVERRIDING SYSTEM VALUE`, o bien
   con ids nuevos y una tabla de correspondencia en memoria. Lo segundo evita choques entre PCs y es lo
   recomendado.
2. Las cuentas repetidas entre PCs se unen por `cve_cuenta` (en minúsculas).
3. Antes de cargar: respaldo de cada `estatus.db`, y conteo de filas por tabla antes y después.
4. Script de carga: [`carga/cargar_4_13.py`](carga/cargar_4_13.py), probado con la base de demostración ([`carga/LEEME.md`](carga/LEEME.md)).
5. Datos huérfanos (H-10 de la revisión DBA). Antes de cargar, contar:
   - `usuarios` sin cuenta y `cuentas.usuario_id` nulo;
   - `respaldos`, `historial`, `evaluaciones` e `integrantes` cuyo padre ya no existe.

   Una persona decide si cada grupo se descarta o se asigna a una cuenta «migración». En `sicet_envio`, el nulo
   en `id_proyecto` queda reservado al resumen del equipo.
6. Traducir los textos de la 4.13 a las cve de catálogo (`'En proceso'` → `en_proceso`, `'prueba a mí'` → `prueba_propia`)
   y `activo` → `NOT ind_pausado`.
7. De `config` no se cargan `clave_sesion` (es un secreto: va a un Secret de OpenShift) ni las rutas locales.
8. Se arma con `imss-bd:bd-plan-migracion`, con pasos idempotentes y reversa.

### Acceso: login institucional (aprobado el 18/12/2026)

- **Autenticación:** la hace el Directorio Activo del IMSS y SICE no guarda contraseñas. Salen del DDL el hash, los
  intentos, el bloqueo, el «cambiar contraseña» y la tabla de restablecimientos. Los hash de werkzeug de la 4.13 no
  se cargan.
- **Autorización:** se queda en SICE. `sicet_cuenta.id_rol` (operativo o jefe) y el acceso por proyecto no cambian.
- **Cómo:** `mssice-cuentas` valida usuario y contraseña de red y emite el JWT del micro.
  - Lo hace por el servicio institucional `mssdtc-directorio-activo`, que citan los plugins de imss-desarrollo
    (`dev-circuit-breaker`), o por LDAP directo `[POR CONFIRMAR con Arquitectura]`.
  - La llamada lleva circuit breaker por dominio (`imss-desarrollo:dev-circuit-breaker`).
- **Vincular cuentas:** cada cuenta de la 4.13 se vincula a su usuario de red con el CSV `--mapa-cuentas` del script
  de carga. El mismo mapa se usa en todas las PC; si no, una cuenta se duplica (comprobado en la prueba). La cuenta sin
  mapa queda `ind_pendiente` hasta que el jefe la vincule.
- **Pendientes `[POR DEFINIR]`:**
  - qué dominios del Directorio Activo usan los analistas;
  - si el alta de cuentas nuevas sigue pidiendo aprobación del jefe (hoy `pendiente`).

## 4. Integraciones que hay que reemplazar

| Hoy | Opción en el stack | Quién decide |
|---|---|---|
| Outlook COM (envía como la persona) | **Decidido el 22/12/2026:** SMTP autenticado con la cuenta del Instituto de cada persona («Mi conexión», guardada cifrada): el correo sigue saliendo de su buzón. Relay con cuenta de servicio solo para quien no la capture | Servidor, puerto y forma del usuario: Infraestructura — `[POR DEFINIR]` ([`solicitud-infraestructura.md`](solicitud-infraestructura.md)) |
| TFS con sesión de Windows | **Decidido el 22/12/2026:** la cuenta del Instituto de la persona dueña del proyecto («Mi conexión»; NTLM, Negotiate o Basic). Cuenta de servicio con token, opcional, de respaldo | Host y autenticación: Infraestructura y Administración de TFS — `[POR DEFINIR]` |
| OCR de Windows | Quitarlo, o un servicio de OCR institucional si existe | `[POR DEFINIR]` |
| Carpeta compartida del equipo (`equipo.py`) | Ya no hace falta: el tablero lee la base central | — |
| Archivos en disco: `tfs_imagen` (captura de TFS), capturas de dashboards y `ADJUNTOS/respaldos/<id>` (R-11) | **Aprobado el 17/12/2026:** NFS montado en el pod, como en GPIA (`gpia-archivos-proyecto`). La ruta es `NFS_RUTA/SICE/<AMBIENTE>/<tipo>/v<n>_<nombre>`, con el nombre limpio y validación de que la ruta quede dentro de la carpeta base. En `sicet_archivo` van la ruta relativa, MIME, tamaño y SHA-256. La dona del correo se genera al enviar y no se guarda | Decidido; falta el volumen NFS en la Solicitud de Arquitectura |
| Programador en hilo del proceso | Un CronJob de OpenShift, o `@Scheduled` con un candado para que corra en un solo pod | Arquitectura |

Regla que se conserva: una demostración nunca envía ni consulta sistemas reales (RN-22, regla común 14).

## 5. Para la Solicitud de Arquitectura (`imss-desarrollo:solicitud-arquitectura`)

- Servidor PostgreSQL y bases `sicesdds`, `sicesdqa` y `sicesdpr`, con usuarios `owner`, `app` y `lectura` por ambiente.
- Acceso al Directorio Activo para autenticar, por `mssdtc-directorio-activo` o por LDAP, con su cuenta técnica en un Secret de OpenShift.
- Namespace de OpenShift por ambiente.
- Volumen NFS por ambiente para los archivos de SICE (R-11), montado en el micro que los maneja.
- Canal de correo (relay o Graph) y su cuenta.
- Cuenta de servicio de TFS.
- Responsable técnico y responsable de negocio del sistema — `[POR DEFINIR]`.
- Confirmar las siglas SICE con el Centro de Administración de Tecnología (CAT) — `[POR CONFIRMAR]`.

## 6. Orden sugerido

Cómo se despliega cada componente: [`guia-despliegue.md`](guia-despliegue.md).

1. Aprobar el ADR-0001 o cambiarlo.
2. Hacer la revisión DBA del DDL y corregirlo.
3. Enviar la Solicitud de Arquitectura.
4. Construir el portal y los micros desde los arquetipos, empezando por cuentas y proyectos.
5. Correr en paralelo con la app local durante un ciclo de estatus. Comparar los correos generados; las
   pruebas `test_v*.py` sirven como oráculo. Guía y comparador: [`paralelo/`](paralelo/LEEME.md).
6. Cargar los datos de cada PC y retirar la app local.

## 7. Riesgos

- ~~**El correo deja de salir del buzón de la persona.**~~ Resuelto el 22/12/2026 con «Mi conexión»: sale de su buzón. Queda como
  riesgo nuevo que **el Directorio Activo bloquee la cuenta** si se prueba una contraseña vencida: SICE no vuelve a probar una
  contraseña rechazada hasta que la persona la cambie (corregido el 23/12/2026).
- **TFS on-premise solo es accesible en la red interna.** Hay que confirmar que OpenShift llega a él.
- **Los datos de cada PC pueden estar duplicados o no coincidir.** El paso 3 de la carga lo detecta.
