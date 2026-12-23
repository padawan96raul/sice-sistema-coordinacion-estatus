# Migración de SICE a Java y Angular

Decidido el 18/12/2026: SICE pasa de la app Flask local (`06_CODIGO/estatus-correos`) a microservicios
Java 21 / Spring Boot 4 y un portal Angular 21, para que otros sistemas institucionales lo usen por API.
La app Flask sigue siendo la que se usa hasta que el nuevo stack corra en paralelo un ciclo de estatus
y los correos coincidan (paso 5 de `docs/migracion/plan-migracion.md`).

Cada micro sale del arquetipo del plugin `imss-desarrollo` y, cuando exista su repo en TFS, se mueve
allá con su historia (cada micro es un repo independiente, rama `develop`). Mientras, vive en esta carpeta.

| Componente | Estado |
|---|---|
| `mssice-proyectos/` | Proyectos y destinatarios: consultar, alta, edición, pausa y baja lógica |
| `mssice-cuentas/` | Login con Directorio Activo, emisor del token de SICE y administración de cuentas (jefe) |
| `mssice-tfs/` | Datos de TFS: sincroniza la consulta de hallazgos con una cuenta de servicio, importa CSV/TSV/XLSX o texto pegado |
| `mssice-envios/` | Correo de estatus: captura del avance (ejecución, resumen, enlaces y nota), formato de Excel del avance (descargar y cargar), vista previa, descarga del `.eml` para Outlook, envío por relay SMTP (apagado por variable) e historial
| `mssice-equipo/` | Tablero del equipo: KPI, avance por operativo, proyecto y sprint, alertas de estatus sin actualizar, hallazgos abiertos, tendencia semanal y opiniones de pantalla |
| `guisice-portal/` | Portal Angular 21: login con usuario de red, Proyectos, Equipo, Cuentas, Datos de TFS y Correo de estatus |

## API de `mssice-cuentas` (`/mssice-cuentas/v1`)

| Método y ruta | Quién | Qué hace |
|---|---|---|
| `POST /auth/login` `{usuario, password}` | cualquiera | Valida con el Directorio Activo, busca la cuenta de SICE y regresa access (15 min) y refresh (20 min) |
| `POST /auth/refresh` `{refreshToken}` | cualquiera | Nuevo par; el refresh usado queda revocado |
| `POST /auth/logout` | con sesión | Revoca el access |
| `GET /auth/perfil` | con sesión | Nombre, correo y rol para el encabezado |
| `GET /cuentas`, `GET /cuentas/{id}` | jefe | Cuentas vigentes, primero las pendientes |
| `POST /cuentas` | jefe | Alta de un usuario de red con su rol (reactiva si estaba de baja) |
| `PUT /cuentas/{id}` | jefe | Nombre, correo, rol o aprobar pendiente; no el rol propio |
| `DELETE /cuentas/{id}` | jefe | Baja lógica; no la propia |

`/auth` usa el sobre `mensaje / respuesta / estatus / code` que espera el portal; `/cuentas`, el `ResponseServiceDto`.

## API de `mssice-proyectos` (`/mssice-proyectos/v1/proyectos`)

| Método y ruta | Quién | Qué hace |
|---|---|---|
| `GET /` `?busqueda&pagina&tamano` | operativo, jefe | Los proyectos propios (operativo) o de todos (jefe), paginado, máximo 200 |
| `GET /{id}` | operativo, jefe | Un proyecto con sus destinatarios; el de otro operativo responde 404 |
| `POST /` | operativo | Alta con nombre y al menos un destinatario (201) |
| `PUT /{id}` | operativo dueño | Reemplaza el proyecto y sus destinatarios |
| `PATCH /{id}/pausa?pausado=true\|false` | operativo dueño | Pausa o reanuda los envíos (`ind_pausado`) |
| `DELETE /{id}` | operativo dueño | Baja lógica (`stp_baja`) |

Contrato completo en Swagger: `/mssice-proyectos/swagger-ui.html` con el micro arriba.

## API de `mssice-tfs` (`/mssice-tfs/v1/proyectos/{id}/tfs`)

| Método y ruta | Quién | Qué hace |
|---|---|---|
| `GET /` | operativo dueño, jefe | URL de la consulta, última sincronización, error y elementos por tipo |
| `PUT /configuracion` `{ref_consulta_url, ref_enlace_tfs}` | operativo dueño | Valida la URL (forma y servidor permitido) y la guarda |
| `POST /sincronizar` | operativo dueño | Trae los hallazgos de la consulta guardada con la cuenta de servicio y reemplaza los anteriores |
| `POST /importar` (multipart `tipo`, `archivo` o `texto`) | operativo dueño | Carga HU, hallazgos, tareas o casos de un CSV/TSV/XLSX o de la tabla pegada |
| `GET /elementos?tipo&pagina&tamano` | operativo dueño, jefe | Elementos vigentes, paginado, máximo 200 |

Cargar tareas actualiza las tareas de origen TFS del estatus; cargar casos, el conteo de casos por área.

**Capturas para el correo** (`…/tfs/capturas`): `GET` (dueño o jefe), `PUT /imagen` y `DELETE /imagen`, `POST /dashboards`
(multipart `titulo`, `url`, `archivo`) y `DELETE /dashboards/{idArchivo}` (operativo dueño), `GET /{idArchivo}/contenido` (la imagen).
PNG o JPEG de hasta 5 MB, hasta 5 dashboards; el archivo va al NFS (`NFS_RUTA/SICE/<NFS_AMBIENTE>/…`) y sus metadatos y SHA-256 a
`sicet_archivo`. `mssice-envios` las pone en el anexo del correo junto con el gráfico de asignación y la dona de hallazgos.

Fuera de un proyecto, `/mssice-tfs/v1/tfs/sincronizacion` (solo jefe): `GET` da el periodo de la sincronización automática
(`num_minutos`, `ind_configurado`, `ind_programador`, `ind_tfs_habilitado`) y `PUT {num_minutos}` lo guarda en `tfs_sync_minutos`
(entero de 0 a 1440; 0 = solo antes de cada envío; otro valor responde 400 `MINUTOS_INVALIDOS`). En el portal es la tarjeta
**Sincronización automática de TFS** de Equipo.

## API de `mssice-envios` (`/mssice-envios/v1`)

| Método y ruta | Quién | Qué hace |
|---|---|---|
| `GET /proyectos/{id}/correo/vista-previa` | operativo dueño, jefe | Asunto, Para, CC, HTML y texto del correo de la semana, con avisos |
| `POST /proyectos/{id}/correo/eml` | operativo dueño | Descarga el `.eml` (borrador de Outlook) y lo registra como el estatus de la semana |
| `POST /proyectos/{id}/correo/enviar` `{ind_solo_a_mi}` | operativo dueño | Envía por el relay SMTP; 503 mientras `ENVIO_SMTP_HABILITADO=false` |
| `GET /envios?idProyecto&pagina&tamano` | operativo (los suyos), jefe | Historial de envíos, paginado, máximo 200 |
| `GET /proyectos/{id}/avance` | operativo dueño, jefe | Actividades de la semana, tabla de ejecución, casos, resumen, enlaces y nota, con los porcentajes que saldrían en el correo; lo de TFS viene marcado |
| `PUT /proyectos/{id}/avance` | operativo dueño | Reemplaza el avance, la nota y las actividades y casos manuales; 400 `AVANCE_INVALIDO` con el renglón que no cumple |
| `GET /proyectos/{id}/avance/formato` | operativo dueño, jefe | Descarga el «Formato de ejecución de CP» (`.xlsx`) con la tabla guardada |
| `POST /proyectos/{id}/avance/excel` (multipart, `archivo`) | operativo dueño | Carga el formato lleno (o el SGMP_PC_DA_DisEjePbaQA) y reemplaza la tabla de ejecución; 400 `FORMATO_INVALIDO` con la lista de errores |
| `GET /frases` | operativo, jefe | Frases sugeridas de tarea, observación y nota (las de la 4.13 mientras nadie guarde) |
| `PUT /frases` `{tarea, observacion, nota}` | jefe | Reemplaza las listas que cambiaron; 400 `FRASES_INVALIDAS` |
| `GET /copia-jefe` | jefe | Si cada correo de estatus lleva al jefe de área en CC, a quién va hoy y avisos |
| `PUT /copia-jefe` `{ind_activa, ref_para}` | jefe | Encendida o apagada y a quién (vacío = los jefes con correo en su cuenta); 400 `CORREO_INVALIDO` |

El canal es el `.eml`: en un pod no hay Outlook, y así el correo sale del buzón de la persona. El relay solo escribe a
`ENVIO_DOMINIOS_PERMITIDOS`. Detalles y pendientes en `mssice-envios/CONVENCIONES.md`.

**Avance del correo** (`avance.py` de la 4.13): se guarda en `sicet_proyecto.ref_avance` con las mismas claves de la 4.13, así que
lo migrado se lee igual, y la nota en `des_nota`. El correo pinta la tabla de ejecución (en amarillo lo que no llega a 100 %), el
resumen con el % total a reportar (promedio ponderado por peso; «Diseño» y «Ejecución» salen de la tabla) y los enlaces con su
recordatorio, en el orden y con los estilos en línea de la 4.13. Los cálculos se comprobaron contra `calcular_avance` de la 4.13.

**Formato de Excel del avance** (`formato_excel.py` de la 4.13): el portal descarga el «Formato de ejecución de CP» con sus
criterios, la hoja «Resumen por HU» llena con la tabla guardada y la hoja «Casos de prueba». Al cargarlo lleno (o el formato
institucional SGMP_PC_DA_DisEjePbaQA) se valida completo antes de guardar: si algo no cumple no se guarda nada y el modal lista los
errores con su hoja, fila y columna. Si cumple, reemplaza solo la tabla de ejecución; el resumen, los enlaces y la nota se quedan.

**Programador semanal** (`PROGRAMADOR_HABILITADO=true`, apagado por omisión en `.env.example`): cada minuto busca los proyectos
a los que hoy les toca su envío semanal (`sicet_dia_envio`, tipo `semanal`) y ya pasó su `ref_hora_envio`, toma cada uno con un
candado en la base (UPDATE condicional de `fec_ultimo_envio`) y lo envía por el relay con disparo `programado`. Con varios pods
solo uno lo envía. Si el relay está apagado, el micro no arranca.

**Sincronización automática de TFS** (`mssice-tfs`, la misma variable `PROGRAMADOR_HABILITADO`): cada minuto sincroniza la
consulta de hallazgos de los proyectos cuya última sincronización tiene más de `tfs_sync_minutos` (`sicep_parametro`; sin fila,
60; `0` apaga lo periódico) y, si el proyecto tiene «sincronizar antes de enviar» (`ind_sync_antes`), en los 15 minutos previos
a su envío semanal. Toma cada proyecto con un UPDATE condicional de `stp_ultima_sync`, sincroniza como usuario `programador` y
guarda el error en `des_error_sync`, igual que el botón. Si `TFS_HABILITADO=false`, el micro no arranca.

## API de `mssice-equipo` (`/mssice-equipo/v1`)

| Método y ruta | Quién | Qué hace |
|---|---|---|
| `GET /equipo/resumen` | operativo (lo suyo), jefe (todo el equipo) | KPI, operativos, proyectos con avance, sprint y próximo envío, sprints y alertas |
| `GET /equipo/incidencias?cveCuenta&idProyecto&severidad&estado&asignado&pagina&tamano` | operativo (los suyos), jefe | Hallazgos abiertos de mayor a menor severidad, paginado, máximo 200 |
| `GET /equipo/incidencias/filtros` | operativo, jefe | Severidades, estados y asignados para los filtros |
| `GET /equipo/proyectos/{id}/semanas` | operativo dueño, jefe | Estatus de las últimas 12 semanas; el de otro operativo responde 404 |
| `POST /evaluaciones` `{cve_pantalla, cve_opinion, des_comentario}` | operativo, jefe | Opinión sobre una pantalla (`util`, `mejorar`, `descartar`) |
| `GET /evaluaciones?pantalla&pagina&tamano` | jefe | Opiniones, más recientes primero |
| `GET /equipo/resumen-jefe` | jefe | El resumen del equipo como saldría hoy: asunto, destinatarios, HTML, programación y avisos |
| `POST /equipo/resumen-jefe/enviar` | jefe | Envía el resumen ahora por el relay; 503 con el relay apagado |
| `PUT /equipo/resumen-jefe/configuracion` `{ind_activo, num_dias, ref_hora, ref_para}` | jefe | Guarda los parámetros `resumen_*` |

Las alertas son las de la 4.13: «enviado sin cambios» y «por enviar sin cambios» en las próximas `aviso_horas` (48). La huella
que compara es la misma que guarda `mssice-envios`. Detalles y pendientes en `mssice-equipo/CONVENCIONES.md`.

**Resumen al jefe**: el correo de la 4.13 (`correo_equipo.html`) con los datos del tablero. Sale por el mismo relay y las mismas
variables `ENVIO_SMTP_*`. Programado con `PROGRAMADOR_HABILITADO=true` y los parámetros de la 4.13 en `sicep_parametro`:
`resumen_activo` (1), `resumen_dias` (0 = lunes; por omisión 4, viernes), `resumen_hora` (19:00), `resumen_para` (si falta, el
primer jefe vigente con correo) y `resumen_ultimo` (candado del día). El jefe los cambia en Equipo → Resumen al jefe → Configurar.

## Cómo se verificó el avance del correo

- `mvn test` de `mssice-envios`: 64 pruebas en ese momento (hoy 79). 20 son del avance: el cálculo contra la salida de la 4.13 con el mismo JSON (62 %, 81 %,
  diseño 27.5, total 66.73 en promedio y 61.93 por CP), el armado del correo, la validación, el servicio y su capa web (401, 403, 404, 400).
- Contra PostgreSQL 16 y el login real (directorio de prueba), 33 de 33 comprobaciones: sin avance propone las tres actividades y la
  vista previa lo avisa; la jefa no guarda (403), otro operativo recibe 404 y sin token 401; 2.5 CP y una dirección `javascript:`
  responden 400 sin tocar la base; al guardar quedan el JSON con las claves de la 4.13, la nota y la auditoría; la vista previa
  trae las tres tablas y los enlaces; guardar lo mismo deja el mismo JSON, así que la huella de «sin cambios» no se mueve.
- En el portal (Playwright): captura de dos renglones, actividades y un enlace; un número mal escrito se detiene en la pantalla; un
  avance de 120 lo rechaza el micro con su mensaje en el modal; al guardar salen 62 % y 100 %, el total 81 % y el 66.73; «Guardar y
  ver el correo» abre la vista previa con las tablas. La jefa la ve deshabilitada y sin botones; otro operativo, «No existe el proyecto».

**Actividades de la semana y casos** (`guardar_tareas_casos` de la 4.13): se capturan en la pantalla del avance y se guardan con el mismo
botón. Las de TFS se ven pero no se editan (las reescribe cada sincronización). Con «limpiar concluidas», al enviar por el relay o el
programador se quitan las concluidas que no se repiten cada semana; el `.eml` no limpia.

## Cómo se verificó la copia al jefe de área

- `mvn test` de `mssice-envios`: 120 pruebas (12 nuevas: 5 de la capa web, incluido el 403 al operativo al leer y al guardar, y 7 del
  servicio y del reparto de CC).
- Contra PostgreSQL 16 y el login real (`e2e-copia-jefe`), 24 de 24 comprobaciones: sin parámetros va encendida a la jefa; Ana recibe
  403 y no escribe nada; en la vista previa de Ana la jefa sale una sola vez en CC (ya era CC del proyecto) y nunca en Para; apagada,
  la lista no entra en CC; encendida, entra al final, en minúsculas y sin repetir; un dominio externo se guarda, la consulta lo avisa y
  el envío responde 400 `DESTINATARIO_NO_PERMITIDO` (sin salir nada ni quedar en el historial); correo inválido y falta de
  `ind_activa` dan 400. Los parámetros se borraron al final.
- En el portal (Playwright): la jefa ve la tarjeta en Equipo, no puede guardar un correo inválido, guarda la lista con el aviso del
  dominio y la apaga; Ana no ve la tarjeta ni recibe el modal de error.

## Cómo se verificó las frases sugeridas

- `mvn test` de `mssice-envios`: 108 pruebas (11 nuevas: 5 de la capa web, incluido el 403 al operativo, y 6 del servicio).
- Contra PostgreSQL 16 y el login real (`e2e-frases`), 26 de 26 comprobaciones: sin filas llegan las de la 4.13; el operativo lee y
  recibe 403 al guardar sin tocar la base; la jefa guarda (sin repetidas ni vacías, con su usuario en la auditoría, y la primera vez
  la lista nula guarda las predeterminadas); una lista vacía se respeta y la anterior queda de baja; la nota sin cambios no se
  reescribe; el avance de Ana trae las frases y el de la jefa no; una frase de 1001 caracteres da 400; diez guardados simultáneos
  dejan una sola lista vigente.
- En el portal (Playwright): la jefa ve la opción Frases y guarda; Ana no la ve y la ruta la regresa; en Avance, las sugerencias de
  la descripción son las guardadas, los botones de observación se encienden al enfocar una observación y agregan la frase (con su
  salto de línea) y los de nota la agregan a la nota.
- Corregido de paso: el alto fijo de 39 px de `.form-control` (estilos del arquetipo) aplastaba todos los textarea a un renglón.

## Cómo se verificó la captura de actividades y casos

- `mvn test` de `mssice-envios`: 97 pruebas (91 al cerrar esta función, 6 de la revisión del 21/12/2026). 12 nuevas: validación de actividades y casos, el servicio (orden, lo de TFS que no se toca,
  guardar lo mismo no reescribe, ejemplos y sugerencias), la capa web y «limpiar concluidas» al registrar el envío.
- Contra PostgreSQL 16 y el login real, 37 de 37 comprobaciones: con dos actividades y dos casos de TFS, guardar deja tres manuales en
  orden con su auditoría y no cambia las de TFS aunque el cuerpo las traiga; guardar lo mismo no crea renglones; un estado inexistente,
  uno vacío o 2.5 CP responden 400 sin tocar la base; la jefa lee (403 al guardar) y otro operativo recibe 404; la vista previa trae las
  actividades con los marcadores llenos; el `.eml` no limpia y el envío por el relay quita solo la concluida que no se repite, guarda la
  foto semanal con lo enviado y la vista previa siguiente dice «sin cambios».
- En el portal (Playwright): agregar actividades con sugerencia, estado y «cada semana», un caso con un conteo mal escrito (se detiene en
  la pantalla), guardar, recargar y quitar; las de TFS se ven atenuadas con su número. La jefa las ve sin poder editar.

## Cómo se verificó la carga del avance Excel

- `mvn test` de `mssice-envios`: 79 pruebas. 15 son del formato: el lector contra la salida de `formato_excel.leer` de la 4.13 con
  los mismos libros (resumen, detalle por caso y SGMP con celdas combinadas y dos ciclos, válidos y con errores), ida y vuelta con
  un formato generado por la 4.13 y con el que genera el micro, CSV, `.xls` rechazado, zip roto, 301 renglones, conteos de más de
  100 000; el servicio (lo demás del avance se conserva, 12 errores y «… y N más.») y la capa web (descarga, multipart, 401, 403).
- La 4.13 lee el formato que genera el micro y el micro lee el que genera la 4.13.
- Contra PostgreSQL 16 y el login real, 31 de 31 comprobaciones: un archivo de más de 10 MB responde 413; la jefa no carga (403),
  otro operativo recibe 404 y sin token 401; un formato con errores responde 400 y no toca la base; al cargar quedan el JSON con las
  claves de la 4.13, la nota intacta y la auditoría; el archivo descargado se vuelve a cargar; el correo trae la tabla.
- En el portal (Playwright): descarga del formato; el modal muestra un error por renglón, alineado a la izquierda, y la tabla no
  cambia; con cambios sin guardar pide confirmación y cancelar los conserva; al confirmar carga un SGMP y muestra los renglones y
  el pie «Diseño: 6 de 7 CP (85.71%)». La jefa descarga y no ve la carga.

## Cómo se verificó el programador (envío semanal y resumen al jefe)

- `mvn test`: `mssice-envios` 44 pruebas en ese momento (6 del programador; hoy 64 con el avance) y `mssice-equipo` 52 (16 del resumen al jefe y su configuración, 5 de su capa web).
- Contra PostgreSQL 16, el login real y un SMTP simulado en 127.0.0.1 (nunca un relay real), con **dos pods de cada micro**:
  el estatus del proyecto con día y hora de hoy llegó **una sola vez** al buzón simulado, con disparo `programado` en el
  historial; el resumen programado llegó una vez, quedó en el historial con proyecto nulo y escribió `resumen_ultimo` con el
  usuario `app` de la base. Con el programador encendido y el relay apagado, los dos micros se niegan a arrancar.
- Sincronización automática de TFS (`e2e-prog-tfs`, 16 comprobaciones en verde), con **dos pods** y el TFS simulado: cada
  proyecto se consultó **una sola vez**; los hallazgos quedaron con usuario `programador`; la consulta inexistente dejó su error
  en `des_error_sync` y no se reintentó en el siguiente ciclo; con `tfs_sync_minutos=0` solo se sincronizó el proyecto con envío
  semanal hoy en 8 minutos y `ind_sync_antes`; con `TFS_HABILITADO=false` el micro no arranca. **Nunca se llamó a un TFS real.**
- Periodo de la sincronización (`e2e-sync-tfs-config`, 14 comprobaciones en verde): 401 sin token, 403 al operativo, 60 por
  omisión, 400 sin guardar nada con 1441, -1, vacío y 2.5 (Jackson convertía 2.5 en 2: el micro recibe `BigDecimal` y exige
  entero), 15 guardado con la auditoría del jefe, de nuevo 60 al darlo de baja y 0 reactivado. En el portal (Playwright): la jefa
  ve el aviso de programador apagado, 2000 deja Guardar deshabilitado y 30 se guarda; Ana no ve la tarjeta ni recibe un error.
- `e2e-config-resumen`: 12 llamadas en verde (403 al operativo, hora y correo inválidos con 400 sin guardar nada, valores
  normalizados con auditoría, `resumen_para` reactivado y vacío que vuelve al primer jefe).
- `e2e-resumen`: 20 llamadas en verde (401, 403 al operativo, vista previa, envío manual que llega al buzón y marca el día,
  destinatario fuera de los dominios con 400 y su aviso en la vista previa).

## Cómo se verificó `mssice-equipo`

- `mvn test`: 31 pruebas (8 de la capa web, 6 del servicio con reloj fijo, 6 de cálculo, 10 del contrato de respuesta, 1 de
  OpenAPI). La huella se prueba con el mismo vector aquí y en `mssice-envios` (que pasó a 38 pruebas).
- Contra PostgreSQL 16 y el login real: 33 llamadas en verde. Entre ellas, las dos alertas del proyecto que Ana ya había
  descargado sin cambios (próximo envío el martes 17:30, hora de México), la huella igual a la que guardó `mssice-envios`, los
  hallazgos abiertos contra un conteo directo en SQL, Ana y Luis viendo solo lo suyo, 404 a la tendencia ajena, opinión fuera
  del catálogo (400) y la lista de opiniones negada al operativo (403).

## Correcciones de la revisión de código (21/12/2026)

- Guardar el avance y cargar el formato bloquean el proyecto antes de leer lo actual (dos pestañas ya no duplican las actividades).
- Un PUT sin `ind_limpiar_concluidas` conserva lo guardado en vez de mandar un nulo sin tipo a PostgreSQL.
- El lector de `.xlsx` (envios y tfs) tiene tope de filas, columnas y tamaño descomprimido.
- La huella de «sin cambios» cuenta los casos manuales (envios y equipo, mismo vector de prueba).
- En el portal, un conteo de CP con coma o punto («1,000») se rechaza con un mensaje en vez de guardarse como 1.
- Verificado: `mvn test` de envios (97), tfs (61) y equipo (52); `ng test` (143) y `ng build`; las consultas nuevas contra
  PostgreSQL 16 dentro de una transacción revertida. No se repitió el recorrido completo con dos peticiones simultáneas.

## Cómo se verificó `mssice-tfs`

- `mvn test`: 61 pruebas (7 del controller, 6 del conector contra un TFS simulado, 12 del lector de archivos, 3 de
  reglas de la 4.13, 10 del contrato de respuesta, 1 de OpenAPI, 13 de la sincronización automática y 9 de su periodo).
- Cargas simultáneas (`e2e-carrera-tfs`): 60 «Sincronizar» del mismo proyecto al mismo tiempo, repartidos en dos pods, todos 200,
  con 3 hallazgos vigentes y ningún error. Sin el bloqueo por proyecto, la misma prueba dio 45 respuestas 500 por el índice único.
- Contra PostgreSQL 16, el login real (directorio LDAP de prueba) y un TFS simulado en la misma máquina: 27 llamadas
  reales en verde (servidor no permitido, sincronizar y volver a sincronizar, consulta inexistente con el error guardado,
  CSV de tareas con un renglón sin ID, casos pegados contados por área, `.xls` rechazado, jefa solo lectura, otro
  operativo 404). El token de la cuenta de servicio no aparece en el log. Con `TFS_HABILITADO=false` sincronizar
  responde 503 y la importación sigue. **Nunca se llamó a un TFS real.**
- Falta: dashboards e imagen con OCR. La pantalla del portal ya está (Datos de TFS).

## Cómo se verificó

- `mvn test`: 21 pruebas (10 del controller de proyectos, 10 del contrato de respuesta, 1 de OpenAPI).
- Contra PostgreSQL 16: Flyway aplicó V1 y V2 con el usuario owner, el micro corrió con el usuario app
  (que no puede borrar), y 21 llamadas reales con tokens firmados respondieron lo esperado: dueño, jefe,
  otro operativo, sin cuenta en SICE, validaciones, pausa, baja, token falso y tope de página.

## Cómo se verificó `mssice-cuentas`

- `mvn test`: 34 pruebas (13 del login de punta a punta en la capa web, 4 de cuentas, 6 del bind LDAP contra un
  directorio en memoria, 10 del contrato de respuesta, 1 de OpenAPI).
- Contra PostgreSQL 16 y un directorio LDAP de prueba con personas ficticias: 26 llamadas reales en verde (login,
  sin cuenta, dominio, contraseña vacía, rotación del refresh, logout, el refresh rechazado por `mssice-proyectos`,
  alta, baja y reactivación de cuentas, reglas del jefe sobre sí mismo). Con el directorio apagado responde 503.
- Portal en el navegador con el login real (nada simulado): entra el operativo, entra la jefa, el usuario sin
  cuenta ve el motivo y la contraseña se borra tras un intento fallido.
- Deuda conocida: un access cerrado con logout sigue sirviendo en `mssice-proyectos` hasta que vence.

## Portal `guisice-portal`

- Pantalla **Proyectos**: el operativo ve, registra, edita, pausa y da de baja los suyos; el jefe ve los de
  todo el equipo con su responsable, sin botones de escritura (la autorización real la hace el micro).
- Pantalla **Cuentas** (solo jefe): alta de usuarios de red con su rol, edición, aprobar pendientes y baja con confirmación;
  el jefe no cambia su propio rol ni se da de baja. El operativo no ve la opción y la ruta lo regresa.
- Pantalla **Avance del correo** (enlace «Avance» en cada proyecto y «Capturar avance» en Correo, ruta `privado/proyectos/:id/avance`):
  título, actividades de la semana (estado, observaciones y «cada semana»; las de TFS en lectura), tabla de ejecución, casos de prueba
  por módulo, resumen de actividades con su fuente y peso, enlaces con su recordatorio y nota. Los porcentajes los
  calcula el micro al guardar; con cambios sin guardar la pantalla lo avisa y no muestra porcentajes viejos. El jefe la ve en lectura.
  La tarjeta **Formato de Excel** descarga el formato (los dos roles) y carga el formato lleno (solo el operativo dueño, con
  confirmación si hay cambios sin guardar).
- Pantalla **Datos de TFS** (enlace «TFS» en cada proyecto, ruta `privado/proyectos/:id/tfs`): conteos por tipo con su última
  carga, consulta y enlace de TFS, última sincronización y su error, botón **Sincronizar hallazgos**, carga de archivo
  (XLSX, CSV, TSV) o tabla pegada con su resultado (cargados, omitidos, columnas reconocidas, hoja) y los elementos
  paginados por tipo con enlace a TFS. Escribe solo el operativo dueño; el jefe la ve en lectura; un proyecto ajeno
  muestra el 404 del micro. Con `TFS_HABILITADO=false` el botón se apaga y la carga de archivos sigue.
- Pantalla **Correo de estatus** (enlace «Correo» en cada proyecto, ruta `privado/proyectos/:id/correo`): asunto, Para y CC,
  avisos («antes de enviar»), vista previa en un iframe sin permisos (`sandbox` vacío) o como texto, y el historial paginado.
  El operativo dueño **descarga el .eml** para abrirlo en Outlook; **Enviar desde SICE** y **Enviarme una prueba** se
  encienden solo si el relay está habilitado y piden confirmación que nombra a los destinatarios. El jefe la ve en lectura.
- Pantalla **Equipo** (menú, ruta `privado/equipo`): indicadores, alertas de estatus con enlace al correo del proyecto, operativos
  (solo jefe), proyectos con avance, próximo envío y alerta, tendencia de 12 semanas por proyecto, sprints, hallazgos abiertos
  con filtros y paginador, y «¿Te sirve esta pantalla?». El jefe ve además las opiniones. El operativo ve lo suyo.
- En **Equipo**, el jefe ve además la tarjeta **Resumen al jefe**: programación, último envío, destinatarios, avisos, la vista
  previa en un iframe sin permisos, **Configurar** (activo, días, hora y destinatarios) y **Enviar ahora** con confirmación que
  nombra el asunto y a quién va.
- Pantalla **Frases** (menú, solo jefe, ruta `privado/frases`): una lista por renglón para tareas, observaciones y nota, con aviso
  mientras sean las de la 4.13. En Avance, botones con las frases de observación (a la última observación enfocada) y de nota.
- Tarjeta **Copia al jefe de área** en Equipo (solo jefe): encendida o apagada y a quién; vacío, los jefes con correo en su cuenta.
- `npx ng build` en verde y `npx ng test`: 158 pruebas (proyectos, equipo, copia al jefe, cuentas, TFS, correo, avance, frases, guard de rol, interceptor y login).
- Recorrido en navegador contra `mssice-proyectos` y PostgreSQL 16, con login simulado: alta con dos
  destinatarios (el correo se guarda en minúsculas), pausa y vista del jefe.
- Login con usuario y contraseña de red contra `mssice-cuentas`, y recorrido real de Cuentas (directorio LDAP de prueba):
  aprobar, alta, duplicado, edición propia bloqueada, baja confirmada y acceso negado al operativo.
- Recorrido real de Datos de TFS (los tres micros, PostgreSQL 16 y TFS simulado en 127.0.0.1): URL rechazada en el
  modal, guardar consulta, sincronizar 3 hallazgos, pegar HU, archivo de tareas con un renglón omitido, consulta que
  TFS no encuentra (error en la página y en el resumen), vista del jefe sin escritura y 404 a otro operativo.
- Recorrido real del Correo (cuentas, proyectos y envíos con PostgreSQL 16 y un SMTP simulado en 127.0.0.1): vista previa,
  descarga del .eml (`X-Unsent: 1`, nombre con fecha), relay apagado (503 y botones apagados), envío confirmado, relay caído
  (502 y renglón «Error» en el historial), vista del jefe sin escritura y 404 a otro operativo. `mssice-envios` además pasó
  31 verificaciones por API, entre ellas el rechazo de un dominio fuera de `ENVIO_DOMINIOS_PERMITIDOS` sin enviar nada.
- Recorrido real de Equipo (cuentas, proyectos y equipo con PostgreSQL 16): la jefa ve las dos alertas con su hora en México,
  la tendencia y el filtro por estado; Ana opina y la jefa ve la opinión; Luis no ve las alertas ni los hallazgos de Ana.
- Corregido: la baja de proyectos no se ejecutaba al confirmar (la acción estaba en `funcionConfirmar`, que el modal reemplaza).
- En tu PC: Node 22+, `npm ci` y `npx ng serve` (el proxy está en `proxy.conf.json`; su host es [POR DEFINIR]).

## Cómo se verificaron el anexo de TFS y las capturas (22/12/2026)

- `mvn test`: `mssice-tfs` 73 pruebas (12 nuevas de capturas: capa web con 401/403/400 y servicio con un NFS temporal) y `mssice-envios`
  126 (6 nuevas: conteos y orden del gráfico, «Otros», PNG de la dona, `.eml` `multipart/related` y lector de capturas). Portal: 166 en
  `ng test` (8 nuevas) y `ng build` en verde.
- Contra PostgreSQL 16 con los micros reales: 35 de 35 comprobaciones (403, 404, 400, ruta y SHA-256 en el NFS, reemplazo con baja y nueva
  versión, `ref_dashboards`, vista previa con imágenes en línea, `.eml` con tres `Content-ID`, aviso de archivo faltante).

## Demostración

`demo/` arma SICE completo para enseñarlo sin servidores: un ZIP para Windows con un icono «SICE demo» (`demo/armar-paquete.sh`) y un
Docker Compose (`demo/compose/`). Los dos usan datos «(demo)», un directorio de prueba y un buzón simulado: no envían correos ni
consultan TFS ni el Directorio Activo (RN-22). Instrucciones en `demo/LEEME.md`.

## Levantarlo en tu PC

Necesitas JDK 21, Maven y PostgreSQL. Crea la base y los usuarios con
`<arquetipos>/bd/usuarios-y-perfiles.sql` cambiando `abc` por `sice` y `tramites` por `estatus`.
Copia `.env.example` a `.env`, pon ahí las contraseñas y el `JWT_SECRET` (nunca en el repo), y corre
`./run.sh` (Git Bash) o `.\run.ps1` (PowerShell). Sin `mssice-cuentas` no hay quien emita tokens.

Cada micro trae su `Dockerfile` (el mismo en los cinco) para OpenShift; las imágenes base se pasan con `--build-arg`
(`docs/migracion/guia-despliegue.md`, sección 2 y P-9).

## Las migraciones V1 y V2

Son copia de `docs/migracion/sql/`. Mientras no se haya desplegado en ningún ambiente, un cambio al DDL
se hace allá y se vuelve a copiar. Ya desplegadas, no se editan: lo que falte va en una `V3__...sql` nueva.
