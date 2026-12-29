# Convenciones de los microservicios

Generado desde el arquetipo del plugin `imss-desarrollo` (carpeta `arquetipos`; en los comandos, `<arquetipos>`). Reglas para extender los micros de este proyecto.
Este micro es un repo git independiente. CLAUDE.md y AGENTS.md remiten a este documento.

## Stack fijo

| | |
|---|---|
| Java | 21 |
| Spring Boot | 4.0.6 |
| BD | PostgreSQL, esquema `estatus` vía `currentSchema` en la URL |
| OpenAPI | springdoc 3.0.3, compatible con Boot 4.0.x |
| Seguridad | OAuth2 Resource Server, JWT HS256 con secreto compartido con `mssice-cuentas` |
| Migraciones | Flyway, en `src/main/resources/db/migration` (`V<n>__<que_hace>.sql`) |
| Build | Maven, `mvn test` |

Del artifactId se derivan los nombres: `ms<proyecto>-<modulo>` → paquete
`mx.gob.imss.ms<proyecto>.<modulo>`, clase `Ms<Proyecto><Modulo>Application`, context-path
`/ms<proyecto>-<modulo>`.

## Generar un micro nuevo

**El comando cambia segun el shell**, y esto hace perder tiempo seguido:

| Shell | Comando |
|---|---|
| **PowerShell** | `<arquetipos>\gen-micro.ps1 "<esta-carpeta>" <artifactId> "<titulo>" "<descripcion>"` |
| **Git Bash** | `bash <arquetipos>/gen-micro.sh "<esta-carpeta>" <artifactId> "<titulo>" "<descripcion>"` |
| **cmd.exe** | `powershell -ExecutionPolicy Bypass -File "<arquetipos>\gen-micro.ps1" ...` |

En PowerShell **no uses `bash`**: el del PATH resuelve al de WSL y falla con
`execvpe(/bin/bash) failed`. Para eso existe el envoltorio `.ps1`. Y entrecomilla siempre la ruta
destino: lo que rompe no es la direccion de la diagonal, es un espacio sin comillas.

Nace con el andamiaje y una vertical de ejemplo que compila y pasa pruebas. Esa vertical es el molde:
se borra al escribir la primera real.

## Estructura de capas

```
mx.gob.imss.<proyecto>.<modulo>
├── <...>Application
├── config/        ClienteConfig (RestClient + paginación), OpenApiConfig
├── constants/     ConstantsResponseService (mensajes y códigos), ConstantsUrlService
├── controller/    endpoints; NO tienen lógica, solo delegan y propagan el status
├── dto/           ResponseServiceDto, ResponseGenericoDto, PageResponseDto + DTOs del dominio
├── entity/        entidades JPA
├── exception/     IntentionalException, ApiExceptionHandler
├── helpers/       HelpersResponseService + <X>Mapper
├── projection/    interfaces de proyección de las @Query nativas
├── repository/    JpaRepository + @Query nativas
├── security/      SecurityConfig, CodigoRol
├── service/       interfaz del caso de uso
│   └── implement/ try/catch, validación, mapeo
└── util/          TokenUtil
```

## Reglas no negociables

**Todo responde en el mismo sobre.** `ResponseServiceDto` con `businessMessage`, `data`, `success`,
`code`. El service lo arma con `HelpersResponseService`; el controller solo hace
`ResponseEntity.status(response.getCode()).body(response)`. El status HTTP y `code` siempre coinciden.

En errores se añade `errorCode`, un identificador estable (p. ej. `RESOURCE_NOT_FOUND`); se omite
en éxito. `businessMessage` es texto para el usuario, no un código para decidir lógica. Una escritura
exitosa puede devolver `data: null`; una consulta de lista vacía devuelve su colección o página vacía.
Si se necesita 201, usar ese mismo code/HTTP. 204 no admite cuerpo y requiere acordar esa excepción.

`ApiExceptionHandler` normaliza errores MVC anteriores al service (parámetros, JSON, `@Valid`,
método, media type y rutas), preserva estado y headers y sirve de última frontera para excepciones
no traducidas. Los handlers de Spring Security cubren los filtros 401/403 con el mismo sobre.
No devolver stack trace, SQL ni valores rechazados al cliente. Las pruebas de `ContratoRespuestaTest`
cubren esas fronteras sin BD. OpenAPI, Actuator, archivos y streams conservan su contrato propio;
un error de proxy o de un stream ya comprometido no lo puede envolver un advice de MVC.

**Los errores de negocio son `IntentionalException`**, no excepciones genéricas. Llevan su `HttpStatus`
(`badRequest`, `notFound`, `forbidden`, `conflict`) y el service los traduce con
`buildIntentionalException`. Un `Exception` inesperado se loguea y sale como 500 con `buildError`.

**El `try/catch` vive en el service**, nunca en el controller.

**El JSON va en snake_case** vía `@JsonProperty` en cada campo del DTO, aunque el campo Java sea camelCase.

**Usa el nivel de consulta mas sencillo que resuelva el caso:** metodo derivado para filtros simples,
JPQL para consultas sobre el modelo y SQL nativo para reportes o capacidades de PostgreSQL que lo
requieran. Las nativas usan `@Query(nativeQuery = true)`, interfaces de `projection`, alias camelCase
entre comillas dobles (`AS "nombreCampo"`) y `countQuery` si paginan. Compruebalas contra PostgreSQL:
compilar no valida su SQL. Las entidades pueden usarse internamente al leer; el endpoint devuelve DTOs.

**Las reglas de cálculo viven en el SQL**, no en Java. Si una regla se puede expresar en el `SELECT`, va
ahí: se calcula una sola vez, cerca de los datos, y queda auditable.

**Columnas**: `cve_` (clave), `des_` (descripción), `num_` (cantidad), `fec_` (fecha), `stp_`
(timestamp), `ind_` (booleano), `id_` (llave numérica). Auditoría en toda tabla: `stp_alta`,
`cve_usuario_alta` (NOT NULL), `stp_modifica`, `cve_usuario_modifica`, `stp_baja`, `cve_usuario_baja`
— el texto literal de la norma `SGMP_NomenclaturaDB` p. 6, aprobada el 08/06/2026 y confirmada el
3/11/2026. Algunas tablas ya desplegadas usan `ref_usuario_*` con `stp_actualizacion` o
`stp_modificacion`: son variantes heredadas y se respetan donde ya están, porque son su contrato, pero
no se eligen para una tabla nueva. El borrado es lógico: `WHERE stp_baja IS NULL`.

**Las claves de catálogo son texto, nunca número** — se perderían los ceros iniciales.

**Paginación**: `PageResponseDto.de(pagina, mapper::aDto)` y tope de 200 renglones por página
(`Math.clamp`), para que nadie pida la tabla completa de un jalón.

**Los permisos se centralizan en `CodigoRol`.** Nunca escribir `hasAnyAuthority(...)` suelto en un
controller: después nadie sabe dónde está cada permiso.

## Variables de entorno

El `application.yaml` no trae valores: todos llegan del ambiente. `PORT`, `TZ`, `SICE_BD_URL`,
`SICE_BD_USER`, `SICE_BD_PASSWORD`, `POOL_MIN_IDLE`, `POOL_MAX_SIZE`,
`POOL_IDLE_TIMEOUT`, `POOL_LIFETIME`, `POOL_CONNECTION_TIMEOUT`, `JWT_SECRET`, `JWT_ISSUER`,
`JPA_SHOW_SQL`, `DOCS_ENABLED`, `SWAGGER_ENABLED`, `SWAGGER_ROUTE`, `HEALTH_DETAILS`, `FLYWAY_MODO`,
`FLYWAY_BASELINE`, `FLYWAY_USER`, `FLYWAY_PASSWORD`.

**Ningún placeholder lleva valor por omisión**: nada de `${PORT:8080}` ni `${DOCS_ENABLED:true}`. Un
default es un valor de configuración versionado en el repo, y además silencia el arranque cuando falta
la variable: el servicio levanta con el valor equivocado en vez de fallar. Todas son obligatorias. Los
valores de ejemplo viven en `.env.example` y los de las pruebas en
`src/test/resources/config/application.yaml`; al agregar una variable, darla de alta en los tres lugares.

`JWT_SECRET` y `JWT_ISSUER` deben ser idénticos a los de `mssice-cuentas` o todo responde 401.

## Migraciones de la base (Flyway)

Las tablas las crean las migraciones de `src/main/resources/db/migration`, nunca Hibernate
(`ddl-auto: none`). Cada cambio es un archivo nuevo `V<n>__<que_hace>.sql` en SQL de PostgreSQL, que
revisa la norma de base de datos como cualquier DDL.

| `FLYWAY_MODO` | Dónde | Qué hace al arrancar |
|---|---|---|
| `migrar` | DS y la base local | aplica las migraciones pendientes |
| `validar` | QA y PR | no cambia la base; si le falta o le sobra una migración, o una aplicada cambió, el servicio no arranca. El DBA aplica los scripts |
| `apagado` | pruebas | no toca la base |

Otro valor detiene el arranque. `FLYWAY_BASELINE=true` va **solo la primera vez** en una base que ya
tiene las tablas: registra la versión 1 sin ejecutarla y después aplica las siguientes.

**Cada ambiente tiene tres usuarios**: `<siglas><amb>owner`, `<siglas><amb>app` y `<siglas><amb>lectura`
(por ejemplo `abcdsowner`, `abcqaapp`). La base se llama `<siglas>sd<amb>`, en minúsculas y con 12
caracteres como máximo. Se crean con `<arquetipos>/bd/usuarios-y-perfiles.sql`.

| Variable | DS y base local | QA y PR |
|---|---|---|
| `SICE_BD_USER` | el usuario `app` | el usuario `app` |
| `FLYWAY_USER` | el `owner`, porque las migraciones crean objetos | el usuario `app`, porque solo valida |

- **La aplicación nunca se conecta como owner ni como `postgres`** (BD-USR-02). El usuario `app` solo
  lee, inserta y actualiza: no borra, no trunca y no crea objetos.
- Las migraciones no nombran la base ni los usuarios, y crean todo en el esquema del módulo, nunca en
  `public`. Así el mismo archivo corre en DS, QA y PR.

- **Una migración aplicada no se edita.** Flyway guarda su checksum: si cambia, el servicio no arranca
  en ningún ambiente. Lo que falte va en una migración nueva.
- Nunca `flyway clean`: la configuración lo trae apagado.
- La vertical de ejemplo trae `V1__catalogo_ejemplo.sql` (tabla `sicec_ejemplo`). Se borra junto con `Ejemplo*.java`.

## Levantar el micro

Copia `.env.example` a `.env`, llena los valores, y segun tu shell:

| Shell | Comando |
|---|---|
| **PowerShell** | `.\run.ps1` |
| **Git Bash** | `./run.sh` |

Los dos leen el `.env` tal cual —la URL de la base trae `&` y `=` adentro, y no hay que escaparlos— y
arrancan con `spring-boot:run`. En Git Bash, `TZ` no llega a los programas de Windows: `run.sh` lo
pasa a Java como propiedad del sistema; sin eso el servicio no arranca (`Invalid time zone
specification '${TZ}'`).

Saltarse las pruebas **para arrancar** no es saltarse la verificacion: es levantar la aplicacion. Para
verificar va `mvn test`, que es otra cosa y no se omite.

## Receta: agregar una vertical

Clonar una vertical existente como molde y recorrer las capas **en este orden**:

1. `entity/` — tabla y columnas, con auditoría
2. `projection/` — un getter por alias del `SELECT`
3. `dto/` — con `@JsonProperty` en snake_case
4. `helpers/<X>Mapper` — projection → DTO, sin lógica
5. `repository/` — `@Query` nativa (y `countQuery` si pagina)
6. `service/` + `service/implement/` — validación, mapeo, sobre de respuesta
7. `controller/` — `@PreAuthorize(CodigoRol.LECTURA)` a nivel clase, `@Tag`, `@Operation`, `@ApiResponses`
8. prueba del controller

Y verificar con `mvn test` antes de dar por hecha la vertical.

## Pruebas

Prueba de capa web por controller, sin BD. Nombres exactos en Boot 4 (**cambiaron respecto a Boot 3**):

```java
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;        // no org.springframework.boot.test.autoconfigure.web.servlet
import org.springframework.test.context.bean.override.mockito.MockitoBean;   // @MockBean ya no existe

@WebMvcTest(MiController.class)
@Import({SecurityConfig.class, HelpersResponseService.class})
class MiControllerTest {
    @Autowired MockMvc mockMvc;
    @MockitoBean MiService servicio;
    @Autowired HelpersResponseService helpers;
}
```

El token se simula con `jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))`; no hace falta
firmar nada. Importar `SecurityConfig` es lo que hace que la cadena de seguridad y `@PreAuthorize` sean
reales en la prueba, así que el 401 y el 403 se ejercitan de verdad en vez de saltarse.

Toda vertical cubre como mínimo: camino feliz, propagación del status del service (404 / 400), 401 sin
token y 403 con rol sin permiso. Si lleva filtros, además que el binding de la query string llegue
completo al service (`ArgumentCaptor`).

## Trampas que ya costaron tiempo

- **`hikari` va anidado en `spring.datasource`**, no en `spring.hikari`. Un nivel arriba Spring lo ignora
  en silencio y el pool se queda en los valores por omisión: sin error y sin warning.
- **Agregar un endpoint al `management.endpoints.web.exposure` lo expone sin token** si `SecurityConfig`
  abre `/actuator/**`. Solo `/actuator/health/**` e `/actuator/info` deben ser públicos (las probes de
  OpenShift cuelgan de health); lo demás pide autenticación.
- **`ddl-auto: none` no valida nada al arrancar.** Con la BD conectada el servicio levanta aunque las
  tablas no existan; el error aparece al pegarle al endpoint. Para cazar desajustes de entidades de
  golpe, poner `validate` en local un rato y regresarlo a `none`. **No cubre las tablas del SQL nativo**,
  que son strings: esas solo las caza una prueba de repositorio contra el esquema real.
- **`ind_activo` lo calcula la base** (`GENERATED ALWAYS AS (stp_baja IS NULL) STORED`, regla BD-BAJ-02):
  en la entidad va `insertable = false, updatable = false`. Si se escribe, PostgreSQL rechaza el INSERT.
- **El actuator no existe en un slice `@WebMvcTest`**: no se puede probar `/actuator/health` ahí.
- `Math.clamp` existe desde Java 21; no hace falta escribir el `min/max` a mano.
- En Windows `git` avisa de LF → CRLF. Si alguien trabaja en Linux o WSL, conviene un `.gitattributes`
  con `* text=auto eol=lf`.

---

## Específico de este proyecto

SICE (Sistema de Coordinación de Estatus). Migración de la app Flask 4.13 (`06_CODIGO/estatus-correos`)
al stack institucional, decidida el 18/12/2026. Plan: `docs/migracion/plan-migracion.md`.

**Micros y su estado**

| Micro | Estado |
|---|---|
| `mssice-proyectos` | Proyectos y destinatarios: consultar, alta, edición, pausa y baja lógica (que también da de baja sus destinatarios, integrantes y días de envío, V6); días de la semana del envío semanal, integrantes del equipo en copia y plantillas de correo del equipo (V4). 33 pruebas; probado con PostgreSQL 16 |
| `mssice-cuentas` | Login con Directorio Activo o con contraseñas propias (servidor del equipo), emisión del JWT, administración de cuentas y «Mi conexión»: la contraseña del Instituto de cada persona, cifrada, para TFS y el correo (V4), que se borra al dar de baja la cuenta (V5), cuando el jefe restablece su contraseña de SICE o cuando la persona la quita. 68 pruebas; probado con PostgreSQL 16, un LDAP de prueba y el servidor del equipo |
| `mssice-tfs` | Datos de TFS: sincronizar la consulta de hallazgos con la cuenta del Instituto de quien registró el proyecto («Mi conexión») o con la cuenta de servicio, importar CSV/TSV/XLSX o texto pegado, consultar, sincronización automática (periódica y antes del envío, con su periodo editable por el jefe) y capturas para el correo (imagen de la consulta y dashboards, al NFS). 86 pruebas; probado con PostgreSQL 16 y un TFS simulado que pide la cuenta |
| `mssice-envios` | Correo de estatus: captura del avance (actividades de la semana, ejecución, casos, resumen, enlaces y nota), vista previa, descarga del `.eml` para Outlook, envío por SMTP desde el buzón de la persona («Mi conexión») o por el relay (apagado por variable), «Enviarme una prueba», formato de Excel del avance (descargar y cargar), envío semanal programado, copia al jefe de área y al equipo, frases sugeridas, anexo de TFS (gráfico de asignación, dona de hallazgos, imagen de la consulta y dashboards) e historial. 135 pruebas |
| `mssice-equipo` | Tablero del equipo: KPI, avance por operativo, proyecto y sprint, alertas de estatus sin actualizar, de estatus que no salieron y de contraseñas del Instituto sin capturar, rechazadas o por actualizar, hallazgos abiertos, tendencia semanal, evaluaciones de pantalla y resumen por correo al jefe (manual, programado y su configuración). 61 pruebas |
| `guisice-portal` | Portal Angular 21: login, Proyectos, Equipo, Cuentas, Datos de TFS, Avance del correo (con su formato de Excel) y Correo de estatus |

**Prefijos de tabla**: `sicec_` catálogos, `sicet_` transaccionales, `sicep_` parámetros; secuencias
`sices_`, índices `sicex_`. Esquema `estatus` (marcador `[POR DEFINIR]`, lo asigna el DBA).

**Roles** del claim `roles`: `ROLE_OPERATIVO` (sus proyectos: lee y escribe) y `ROLE_JEFE` (los de todos:
solo lee, y administra cuentas en `mssice-cuentas`). Salen de `sicec_rol`; el Directorio Activo solo autentica.
El `sub` del token es el usuario de red, igual a `sicet_cuenta.cve_cuenta`.

**Fuentes del dominio**: `docs/migracion/sql/V1__sice_ddl.sql` y `V2__sice_semillas_catalogos.sql` (copiados
aquí como migraciones V1 y V2), las reglas de negocio de la 4.13 (`docs/qa/matriz-cobertura-v4.13.md`) y
el código Flask como oráculo.

**API** (`/mssice-equipo/v1`, `ResponseServiceDto`, snake_case):
`GET /equipo/resumen` (KPI, operativos, proyectos, sprints y alertas) · `GET /equipo/incidencias?cveCuenta&idProyecto&severidad&estado&asignado&pagina&tamano`
(hallazgos abiertos, de mayor a menor severidad, tope 200) · `GET /equipo/incidencias/filtros` · `GET /equipo/proyectos/{idProyecto}/semanas`
(últimas 12 semanas) · `POST /evaluaciones` (`cve_pantalla`, `cve_opinion`, `des_comentario`) · `GET /evaluaciones?pantalla&pagina&tamano`.
Todo lo lee el jefe (el equipo completo) o el operativo (solo sus proyectos, la misma respuesta filtrada). Opinar: cualquiera.
Leer las opiniones: solo el jefe. `GET /equipo/resumen-jefe` (vista previa del resumen al jefe), `POST /equipo/resumen-jefe/enviar` y
`PUT /equipo/resumen-jefe/configuracion` (`ind_activo`, `num_dias`, `ref_hora`, `ref_para`): solo el jefe. Este micro escribe `sicet_evaluacion` y, para el resumen, una fila de `sicet_envio` (proyecto nulo) y los parámetros
`resumen_*`.

**Variables propias**: las del relay, idénticas a `mssice-envios` (mismo Secret): `ENVIO_SMTP_HABILITADO`, `ENVIO_SMTP_HOST`,
`ENVIO_SMTP_PUERTO`, `ENVIO_SMTP_USUARIO`, `ENVIO_SMTP_PASSWORD`, `ENVIO_SMTP_STARTTLS`, `ENVIO_TIMEOUT_MS`, `ENVIO_REMITENTE`,
`ENVIO_DOMINIOS_PERMITIDOS`, y `PROGRAMADOR_HABILITADO`. `aviso_horas` (48) y `tfs_estados_cerrados` (la lista de la 4.13) salen
de `sicep_parametro`.

**Decisiones tomadas**
- Una base y un esquema compartidos por los micros de SICE. Las migraciones V1 a V6 son copia de las de
  `mssice-proyectos` (mismo checksum): aquí corre con `FLYWAY_MODO=validar` — quién migra es `[POR DEFINIR]`.
- HS256 con el secreto de `mssice-cuentas`; solo tokens `type=access`. Un proyecto de otro operativo responde 404.
- **Una sola pantalla para los dos roles**: el jefe ve a todo el equipo y el operativo ve lo suyo con los mismos cálculos.
  La 4.13 solo se la mostraba al jefe; filtrar por el `sub` del token evita un segundo endpoint.
- Los conteos (hallazgos, avance, envíos, errores, sprint) se calculan en una sola consulta nativa (`EquipoRepository.proyectos`).
  En Java quedan la huella, el próximo envío y los promedios, porque son port directo de la 4.13 y se prueban con valores fijos.
- **Avance del proyecto** como `analisis_proyecto` de la 4.13: HU cerradas si hay HU; si no, casos diseñados; si no, tareas
  concluidas. El del operativo es el promedio de sus proyectos activos y el del equipo, ese promedio ponderado por proyectos
  activos (`_resumen_equipo`). Redondeo half-even como `round()` de Python.
- **Sprint**: `nom_sprint_actual` del proyecto; si está vacío, el último tramo de la iteración más frecuente de sus elementos de
  TFS; si no hay, «Sin sprint» (`sprint_de`).
- **Alertas** (`alertas_equipo` de la 4.13), solo de proyectos no pausados:
  `enviado_sin_cambios` cuando el último envío completo (enviado o borrador, sin contar «prueba a mí») salió marcado sin cambios;
  `por_enviar_sin_cambios` cuando la huella actual es igual a la del último envío y el próximo envío está a `aviso_horas` o menos.
  Si aplican las dos, el proyecto muestra la segunda: es la que todavía se puede corregir.
- **Alerta de conexión** (29/12/2026, `alertas.conexion`): personas vigentes con al menos un proyecto activo no pausado cuya contraseña
  del Instituto no sirve, porque su TFS y su envío automático no salen: `sin_capturar` (no hay, o se dio de baja o se quitó),
  `rechazada` (TFS o el correo la rechazaron después de capturarla) o `vencida` (más de 30 días desde `stp_captura`, como `ind_pedir`
  de `mssice-cuentas`). Una sola consulta nativa (`EquipoRepository.conexionesPendientes`, probada en PostgreSQL 16), primero las
  rechazadas. Cuenta en `num_alertas`; el operativo solo ve la suya. El resumen por correo al jefe la incluye. Nunca expone la contraseña.
- **Estatus que no salieron** (29/12/2026, `alertas.no_salieron`): proyectos activos (no pausados, cuenta vigente) cuyo estatus no
  salió, en una sola consulta nativa (`EquipoRepository.enviosNoSalieron`, probada en PostgreSQL 16):
  - `error`: su último intento de los últimos 7 días (sin contar «prueba a mí») quedó en `error` y nada salió después;
  - `sin_registro`: el programador tomó el día (`fec_ultimo_envio` = hoy), hoy le toca, su hora pasó hace 15 minutos o más y no hay
    ningún envío registrado hoy — el hueco conocido de un pod que muere a medio envío. Antes de las 00:15 no se evalúa (la hora
    HH:MM se compara como texto).
  Un envío que sale bien quita el aviso. Cuenta en `num_alertas`; el operativo solo ve los suyos. El resumen por correo al jefe la
  incluye sin el detalle técnico del error (se ve en el historial).
- **La huella se calcula igual que en `mssice-envios`**, con los casos manuales (`casosManuales`) desde el 21/12/2026, (`HuellaEstatus` aquí, `PreparadorCorreo.huella` allá). No se puede
  calcular en SQL porque los separadores son caracteres de control. OJO: las dos copias se prueban con el mismo vector
  (`CalculoTest` y `HuellaVectorTest`); si se cambia una, se cambia la otra en el mismo cambio.
- **Próximo envío**: días de `sicet_dia_envio` (0 = lunes) a la hora `ref_hora_envio`, en la zona `TZ`. Si hoy toca, ya
  pasó la hora y no se ha enviado, el próximo es «ahora» (atrasado).
- Errores recientes: envíos con estado `error` entre los últimos 10 del proyecto. Envíos de la semana: desde el lunes.
- Los hallazgos abiertos son los que no están en `tfs_estados_cerrados` (sin mayúsculas ni espacios), ordenados por el número
  inicial de la severidad («1 - Crítica») o, si no tiene, por su nombre (`orden_severidad`).
- **Resumen al jefe** (`enviar_resumen_equipo` y `revisar_resumen_jefe` de la 4.13): el correo es un port de `correo_equipo.html`
  con estilos en línea y HTML en ASCII (`CorreoResumen`), calculado con el mismo tablero del jefe (`calcularResumen(null)`).
  **Diferencia con la 4.13**: las columnas análisis, diseño y ejecución (venían del `estado.json` de cada PC) se cambian por el
  avance del tablero con su fuente («3 de 4 HU cerradas») y el próximo envío; la línea «sin publicar su estatus» no aplica con
  una base central.
- Configuración: los parámetros de la 4.13 en `sicep_parametro`: `resumen_activo` ('1'), `resumen_dias` (0 = lunes, separados por
  coma; vacío o inválido = 4, viernes), `resumen_hora` (HH:MM; inválida = 19:00), `resumen_para` (coma, punto y coma o espacio; si
  falta, el primer jefe vigente con correo, por id) y `resumen_ultimo` («AAAA-MM-DD HH:MM»). El jefe los edita en Equipo (`PUT …/configuracion`): los cuatro en una
  transacción, con auditoría; si uno estaba dado de baja se reactiva. Los correos se guardan en minúsculas, sin repetidos y
  separados por «, » (máximo 20); vacío se guarda nulo (el primer jefe con correo). Un dominio fuera de `ENVIO_DOMINIOS_PERMITIDOS`
  sí se guarda, porque la lista cambia por ambiente: la vista previa lo avisa y el envío lo detiene.
- **Candado del día**: un upsert de `resumen_ultimo` que solo escribe si no es de hoy (`ON CONFLICT … WHERE`). El pod que escribe
  envía. Un envío manual exitoso también lo marca. Sin proyectos activos o sin destinatarios no se toma el día ni se envía (como la
  4.13). Un error del relay o un dominio no permitido queda en el historial y no se reintenta ese día (la 4.13 reintentaba cada 30 s).
- Programado solo con `PROGRAMADOR_HABILITADO=true`, que exige `ENVIO_SMTP_HABILITADO=true` o el micro no arranca. Manual: 503
  `ENVIO_NO_HABILITADO`, 409 `SIN_DESTINATARIOS` / `SIN_PROYECTOS`, 400 `DESTINATARIO_NO_PERMITIDO` / `DESTINATARIO_INVALIDO`,
  502 `ERROR_SMTP`, 504 `SMTP_TIEMPO_AGOTADO`. Remitente: `ENVIO_REMITENTE` con el nombre «SICE · Sistema de Coordinación de Estatus».

**Una baja cierra la sesión** (29/12/2026): además de firma, emisor y `type=access`, el decodificador valida con `CuentaVigente`
(copia idéntica en los cinco micros) que el `sub` tenga una cuenta vigente en `sicet_cuenta` (`stp_baja IS NULL`). Solo se recuerda el
«vigente», 30 s por usuario, para no consultar la base en cada petición: una baja aplica en todos los micros en a lo más 30 s y una
cuenta reactivada entra al momento. Sin base, o si la consulta falla, el token no pasa (falla cerrado). Las pruebas de controller con
`jwt()` no pasan por el decodificador; las que usan un token real simulan `JdbcTemplate`.

**Imagen**: `Dockerfile` multietapa, el mismo en los cinco micros. Las imágenes base van en `--build-arg BUILDER_IMAGE` y
`RUNTIME_IMAGE`, sin valor por omisión, hasta que Arquitectura las apruebe (guía de despliegue, P-9). Corre como `1001:0`, con `PORT=8080`.

**Pendientes que afectan el código**
- **CronJob de OpenShift o `@Scheduled`**: `[POR DEFINIR]` con Arquitectura, igual que el programador de `mssice-envios`.
- Si un pod muere después de tomar el día y antes de entregar el resumen, ese día no sale (hueco conocido).
- Gráficas (la 4.13 las dibujaba en SVG en el servidor): las pinta el portal con los datos de `/semanas` y `/resumen`.
- Exportar las evaluaciones a CSV y borrarlas todas (4.13): no están. Borrar choca con la regla de baja lógica — `[POR DEFINIR]`.
- Guía interactiva de la pantalla (4.13): no está.
