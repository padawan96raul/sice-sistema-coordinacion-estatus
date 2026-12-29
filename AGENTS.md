# AGENTS.md — Sistema de Coordinación de Estatus (SICE)

> Lo que diga este archivo **gana sobre los skills del catálogo**, porque es específico de este
> sistema. Sin datos personales, secretos ni URLs con credenciales. Lo que no sepas: `PENDIENTE`.

## Sistema
- Nombre y propósito en una frase: Sistema de Coordinación de Estatus (SICE). Arma y envía cada semana el
  correo de estatus de cada proyecto de pruebas QA y consolida el avance del equipo para el jefe de área.
- Área dueña y dueño técnico (rol): área de QA; dueño técnico `PENDIENTE`.
- Etapa del ciclo de vida (E01–E13): `PENDIENTE`. Versión del aplicativo: 4.13.

## Stack
- Aplicación local por PC: Python 3.10+ y Flask 3 (`06_CODIGO/estatus-correos/app.py`), plantillas
  Jinja, tema IMSS (Cartillas) en `static/css/tema-imss.css`.
- Versión sin servidor (demostración): `06_CODIGO/version-html/index.html` (localStorage).
- Base de datos: SQLite local (`estatus.db`), una por PC. **Siglas del proyecto: SICE.** La norma de BD
  del IMSS (`imss-bd`) se aplica completa solo en la migración a PostgreSQL
  (`docs/migracion/`); en SQLite se usa como guía.
- Pruebas: `pruebas/test_v*.py` (Python) y `06_CODIGO/pruebas-robot` (Robot Framework + Browser).
- La app Flask **no es el stack institucional**. La migración a Spring Boot + Angular está en curso en `migracion/`.

## Roles reales
| Rol | Constante en el código | Qué puede hacer |
|---|---|---|
| Operativo (analista QA) | `operativo` | Registra proyectos, captura el estatus, carga TFS y envía su correo |
| Jefe de área | `jefe` | Ve equipo, dashboard, correos y alertas; administra cuentas; recibe el resumen |

## Con qué habla
| Sistema | Para qué | Quién lo mantiene |
|---|---|---|
| Outlook clásico (COM vía PowerShell) | Enviar o dejar en Borradores; leer el calendario de la daily | Cada operativo en su PC |
| TFS / Azure DevOps Server (usuario de Windows) | Consultas de hallazgos, HU, tareas y casos; captura de dashboards | `PENDIENTE` |
| OCR de Windows 10/11 | Leer hallazgos de una captura | Sistema operativo |
| Carpeta compartida del equipo (OneDrive, SharePoint o red) | Publicar `estado.json` y copias de correos para el jefe | `PENDIENTE` |
| Plugin `imss-qa` (`qa-estatus-semanal`, `qa-alertas-equipo`) | Las skills que operan este sistema | Marketplace `imss` |

## Decisiones ya tomadas
- Corre en la PC de cada operativo y solo escucha en 127.0.0.1 (RN-20) — así envía con su propio
  Outlook y lee TFS con su usuario de Windows, sin guardar contraseñas ni tokens — vigente desde la 2.9.
- El correo lleva estilos en línea y el sistema no (RN-23) — Outlook ignora las hojas de estilo.
- La demostración nunca envía correos ni consulta TFS (RN-22).
- Las skills del sistema viven en `imss-qa`, no en este repo — «cada pieza vive en un solo plugin» — 16/12/2026.
- **No se cambian de lugar** `01_PROCESO/MD_MAESTRO_Sistema_Correos_Estatus.md`,
  `03_FORMATOS_DOCUMENTOS/LEEME.md` ni los scripts de `05_HERRAMIENTAS/`: las skills de `imss-qa`
  los citan por ruta. Si se mueven, se actualizan esas skills en el mismo cambio.
- **Migrar a Java (Spring Boot) y Angular: decidido** por el responsable el 18/12/2026, para que otros sistemas
  usen SICE por API. Se construye en `migracion/` desde el arquetipo de `imss-desarrollo`; la app Flask sigue
  en uso hasta correr en paralelo un ciclo de estatus (`docs/migracion/plan-migracion.md`, paso 5).
- DDL SICE (revisión DBA H-01): el proyecto tiene una pausa reversible `ind_pausado`, distinta de la baja
  (`stp_baja`) — aprobado 17/12/2026.
- DDL SICE (revisión DBA H-02): la hora de envío es `ref_hora_envio varchar(5)` `HH:MM` con CHECK, no `time`
  — aprobado 17/12/2026.
- Migración (R-11): los archivos (capturas de TFS, dashboards, respaldos de TFS) van al NFS como en GPIA,
  `NFS_RUTA/SICE/<AMBIENTE>/<tipo>/`, con metadatos y SHA-256 en `sicet_archivo` — aprobado 17/12/2026.
- Migración: login institucional (Directorio Activo). SICE no guarda contraseñas ni tokens de restablecimiento.
  `cve_cuenta` es el usuario de red y el rol sigue siendo de SICE — aprobado 18/12/2026. **Sigue vigente para OpenShift.**
- **Servidor del equipo en la PC del jefe** (`SICE servidor`, paquete de Windows) — decidido por el responsable el 22/12/2026:
  mientras no haya OpenShift ni Directorio Activo disponibles, SICE corre en la PC del jefe y el equipo entra desde su navegador.
  En ese modo (`SICE_AUTENTICACION=local`) **SICE sí guarda contraseñas**, solo su huella BCrypt (`sicet_credencial`, migración V3):
  el jefe da de alta con contraseña temporal que se cambia al primer acceso y la restablece si se olvida; cualquiera puede solicitar
  cuenta y el jefe la aprueba; 5 intentos bloquean 15 minutos. Revoca para ese modo la decisión del 18/12/2026. **Excepción a RN-20:**
  el portal escucha en la red (puerto 8480); los micros y la base siguen en 127.0.0.1. La apertura del puerto la autoriza
  Infraestructura (`PENDIENTE`). En ese modo el correo se descarga como `.eml` salvo que se configure el servidor de correo.
- **TFS y correo con la cuenta del Instituto de cada persona** («Mi conexión») — decidido por el responsable el 22/12/2026: cada
  persona (operativo y jefe) captura su contraseña del Instituto en SICE; se guarda cifrada (AES-256-GCM, `sicet_conexion_institucional`,
  migración V4) con una llave que solo existe en la PC del jefe (`SICE_LLAVE_CREDENCIALES`; en el paquete, `datos-servidor/llave-credenciales.key`; la demo usa la suya en `datos/`)
  y nunca se muestra. Con ella SICE sincroniza los hallazgos de TFS y envía desde el buzón de la persona, también en automático.
  Cuando TFS o el servidor de correo la rechazan (cambio mensual), SICE avisa en todas las pantallas y la pide de nuevo; a los 30 días
  pide actualizarla. TFS se activa con `tfs.hosts` en `sice-servidor.properties`. Revoca para ese modo «no se consulta TFS».
  La demostración sigue sin tocar sistemas reales (RN-22): usa un TFS y un buzón simulados que piden la cuenta igual.
- **Al dar de baja una cuenta se borra su contraseña del Instituto guardada** — decidido por el responsable el 28/12/2026 como
  protocolo de seguridad: la conexión se da de baja y el secreto queda en NULL en la misma operación (migración V5, con CHECK).
  Si la cuenta se reactiva, la persona la vuelve a capturar. Los respaldos de `datos-servidor` hechos antes de la baja aún la
  contienen cifrada junto con su llave: se guardan con el mismo cuidado y caducan con el cambio mensual de contraseña.
- **Mejoras de seguridad y operación elegidas por el responsable el 29/12/2026**: «Quitar mi contraseña» (cada persona la borra);
  restablecer la contraseña de SICE también borra la del Instituto; aviso al jefe en Equipo y en su resumen de quién no tiene la
  contraseña del Instituto vigente; una baja de cuenta cierra la sesión en los cinco micros en ≤ 30 s (`CuentaVigente`); y respaldo
  automático diario de SICE servidor (zip con SHA-256, retención con `_to_delete`, restauración con SICE cerrado), sin la llave.
  Después («Hacer las tres», mismo día): la baja de un proyecto da de baja sus destinatarios, integrantes y días de envío (V6);
  Equipo y el resumen al jefe avisan los estatus que no salieron; y SICE servidor carga los datos de la 4.13 desde el paquete
  («Cargar datos de la 4.13.cmd»: simula, el jefe confirma, respalda antes; las cuentas llegan sin contraseña).

- **Nombre: SICE, Sistema de Coordinación de Estatus** (antes «Sistema de correos de estatus», siglas SCE). Aplica dentro
  del sistema (pantallas, correos, ventanas) y fuera (documentos, siglas de BD `sice`, micros `mssice-*`, portal
  `guisice-portal`, NFS `SICE/`). Acceso directo con icono: `06_CODIGO/estatus-correos/crear_acceso_directo.bat` — 18/12/2026.
  Siguen con su nombre anterior, a propósito: la carpeta del repo, `estatus-correos/`, `estatus.db` y
  `MD_MAESTRO_Sistema_Correos_Estatus.md` (las skills de `imss-qa` los citan por ruta).

## Plugins del marketplace `imss` en este repo
Se activan solos al abrir el repo (`.claude/settings.json`); se instalan con `instalacion/Instalar-IMSS-Claude.cmd`.

| Plugin | Para qué en SICE |
|---|---|
| `imss-base` | Reglas comunes y guardrails (secretos, datos personales, git). Siempre |
| `imss-qa` | Las skills que operan el sistema (`qa-estatus-semanal`, `qa-alertas-equipo`) y la matriz de cobertura |
| `imss-ux` | Pantallas con Cartillas y revisión de accesibilidad |
| `imss-documentacion` | Paquete de conocimiento (`docs/conocimiento/`), ADR y guías |
| `imss-bd` | Norma de BD y agente DBA para el DDL de `docs/migracion/sql/` |
| `imss-desarrollo` | Migración: micros Spring Boot (`migracion/mssice-*`), portal Angular, Solicitud de Arquitectura. No aplica a la app Flask |
| `gpia-conocimiento` | Referencia de GPIA: NFS, login, base de datos y lecciones, que la migración copia |

## Base de datos
- **Siglas del proyecto**: `sice` (`[POR CONFIRMAR]` con el CAT).
- **Motor y versión**: hoy SQLite local por PC. En la migración, PostgreSQL; la versión de producción es `PENDIENTE`. El DDL se probó en la 16.
- **Esquema del módulo**: `PENDIENTE`, lo asigna el DBA. En el DDL se usa el marcador `estatus`; nunca `public`.
- **Base por ambiente**: `sicesdds`, `sicesdqa`, `sicesdpr`.
- **Usuarios por ambiente**: `sice<amb>owner` (migraciones y DBA), `sice<amb>app` (el micro, sin DELETE), `sice<amb>lectura`. Las contraseñas van en el Secret de OpenShift.
- **Tablas principales**: `sicet_proyecto`, `sicet_cuenta`, `sicet_tarea`, `sicet_envio`, `sicet_estatus_semanal` y `sicet_item_tfs`. Las 32 tablas están en `docs/migracion/sql/V1__sice_ddl.sql`.
- **Catálogos**: los 15 `sicec_*` salen de las listas fijas del código de la 4.13 (`V2__sice_semillas_catalogos.sql`); los mantiene el equipo de SICE con migraciones versionadas.

## Datos
- Nivel máximo de información del repositorio: interna, solo con datos ficticios (nombres con «(demo)»,
  dominio `ejemplo.mx`). Ningún `estatus.db`, `estado.json` ni correo real entra al repo.
- Datos de prueba: `02_FORMATOS_JSON/ejemplos/` y la demostración (`demo.py`, puerto 5001).
- `PENDIENTE`: revisar a mano que `static/ejemplos/dashboard_*.png` no muestren datos reales.

## Cómo se verifica
- Instalar: `pip install -r 06_CODIGO/estatus-correos/requirements.txt`
- Humo: `python app.py --humo` (desde `06_CODIGO/estatus-correos`), con 0 fallas.
- Pruebas: `python -m pytest pruebas` (desde `06_CODIGO/estatus-correos`).
- Paquete: `python 05_HERRAMIENTAS/validar_paquete.py`.
- Pruebas de interfaz: con la demo abierta, `06_CODIGO/pruebas-robot/correr_pruebas.bat flask`.
- Micros Java: `mvn test` dentro de cada `migracion/mssice-*` (JDK 21).
- Portal: `npm ci`, `npx ng build` y `npx ng test` dentro de `migracion/guisice-portal` (Node 22+).
