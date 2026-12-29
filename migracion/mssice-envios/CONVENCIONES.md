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

**API** (`/mssice-envios/v1`, `ResponseServiceDto`, snake_case):
`GET /proyectos/{idProyecto}/correo/vista-previa` · `POST /proyectos/{idProyecto}/correo/eml` (responde `message/rfc822`
como adjunto; en error, el sobre JSON) · `POST /proyectos/{idProyecto}/correo/enviar` (cuerpo opcional `{"ind_solo_a_mi": true}`) ·
`GET /envios?idProyecto&pagina&tamano`. Vista previa e historial: operativo dueño o jefe (el operativo solo ve sus envíos).
`.eml` y enviar: solo el operativo dueño.
`GET` y `PUT /proyectos/{idProyecto}/avance`: actividades de la semana (`tareas`), tabla de ejecución, casos (`casos`), resumen de
actividades, enlaces, nota e `ind_limpiar_concluidas`. Leer: dueño o jefe;
guardar: solo el operativo dueño (400 `AVANCE_INVALIDO` con el renglón que no cumple).
`GET /proyectos/{idProyecto}/avance/formato` (responde el `.xlsx` como adjunto; en error, el sobre JSON): dueño o jefe.
`POST /proyectos/{idProyecto}/avance/excel` (multipart, parte `archivo`): solo el operativo dueño; 400 `ARCHIVO_REQUERIDO` o
`FORMATO_INVALIDO`, 413 si pasa de `IMPORTACION_MAX_ARCHIVO`.
`GET /frases` (operativo y jefe; `ind_editable` solo para el jefe, `ind_predeterminadas` si nadie ha guardado) y `PUT /frases`
`{tarea, observacion, nota}`: solo el jefe; 400 `FRASES_INVALIDAS` (más de 100 frases por tipo o una de más de 1000 caracteres).
`GET /copia-jefe` y `PUT /copia-jefe` `{ind_activa, ref_para}`: solo el jefe (403 al operativo, también al leer); el GET trae además
`destinatarios` (a quién va hoy) y `avisos`; 400 `COPIA_INVALIDA` (falta `ind_activa`), `CORREO_INVALIDO` o `DEMASIADOS_DESTINATARIOS` (más de 20).

**Variables propias** (además de las del arquetipo): `ENVIO_SMTP_HABILITADO`, `ENVIO_SMTP_HOST`, `ENVIO_SMTP_PUERTO`,
`ENVIO_SMTP_USUARIO`, `ENVIO_SMTP_PASSWORD`, `ENVIO_SMTP_STARTTLS`, `ENVIO_TIMEOUT_MS`, `ENVIO_REMITENTE`,
`ENVIO_DOMINIOS_PERMITIDOS`, `PROGRAMADOR_HABILITADO`, `SICE_LLAVE_CREDENCIALES` (la llave de «Mi conexión», la misma de `mssice-cuentas`; Secret de OpenShift), `NFS_RUTA` (carpeta montada del NFS, la misma que escribe `mssice-tfs`), `IMPORTACION_MAX_ARCHIVO` (tamaño máximo del Excel que se carga, p. ej. `10MB`). Usuario y contraseña del relay son credencial: Secret de OpenShift. Vacíos si el relay no
pide autenticación.

**Decisiones tomadas**
- Una base y un esquema compartidos por los micros de SICE. Las migraciones V1 a V6 son copia de las de
  `mssice-proyectos` (mismo checksum): aquí corre con `FLYWAY_MODO=validar` — quién migra es `[POR DEFINIR]`.
- HS256 con el secreto de `mssice-cuentas`; solo tokens `type=access`. Un proyecto de otro operativo responde 404.
- **Canal principal: el `.eml`.** En un pod no hay Outlook (la 4.13 usaba COM en la PC de cada persona). El portal
  descarga un `.eml` con `X-Unsent: 1`; Outlook lo abre como borrador y la persona lo envía desde su buzón. Así el correo
  sigue saliendo a su nombre y nadie guarda credenciales de buzones.
- **Relay SMTP apagado** (`ENVIO_SMTP_HABILITADO=false`): enviar responde 503 `ENVIO_NO_HABILITADO`. Cuando Arquitectura
  entregue el relay, sale de `ENVIO_REMITENTE` con el nombre «SICE · <persona>» y `Reply-To` de la persona. Solo a los
  dominios de `ENVIO_DOMINIOS_PERMITIDOS` (400 `DESTINATARIO_NO_PERMITIDO`), para que DS y QA no escriban a buzones reales
  (RN-22). Una falla del relay se guarda en el historial con estado `error` y responde 502 (`ERROR_SMTP`) o 504.
- **Desde el buzón de la persona** («Mi conexión», decisión del 22/12/2026): todo envío SMTP pasa por `CanalSmtp`. Si quien envía
  (el dueño del proyecto, también en el programado) guardó su contraseña del Instituto, `CanalSmtp` la descifra y arma un
  `JavaMailSenderImpl` con el mismo host, puerto, STARTTLS y tiempos, `mail.smtp.auth=true` y su usuario: el correo sale con su
  nombre en `From`. Si no la guardó, sale por el relay como arriba. El historial dice por cuál salió.
  - El servidor la rechaza (`MailAuthenticationException`): se marca `stp_rechazo_correo`, el envío queda en el historial con estado
    `error` y responde 409 `CONTRASENA_INSTITUCIONAL_RECHAZADA` (en el programado, el error queda en el historial). El portal pide la nueva.
  - Si sale bien, se marca `stp_ultimo_uso`. La contraseña nunca va a un log ni a una respuesta.
  - **Una contraseña ya rechazada** (por el correo o por TFS: `ind_rechazada` de `deCuenta`) no se vuelve a probar: mismo 409, sin
    conectar y sin caer al relay, hasta que la persona la guarde otra vez — **por qué:** el envío semanal la probaría cada semana y el
    Directorio Activo bloquea la cuenta tras unos intentos fallidos. La marca solo se pone si sigue guardada la contraseña que se probó.
- **«Enviarme una prueba»** (`ind_solo_a_mi` en el envío): el mismo correo, solo a quien lo pide y sin CC, por el mismo canal. Queda
  en el historial con disparo `prueba_propia` y no da por hecho el envío de la semana ni limpia las actividades concluidas.
- **Copia al equipo** (`cc_con_integrantes` de la 4.13): los integrantes que el proyecto marca en `mssice-proyectos` (`sicet_integrante`)
  van en CC, sin repetir y sin la persona que envía, antes de la copia al jefe de área.
- El correo es un port de `correo.html`, `correo.txt`, `texto.py` y `avance.py` de la 4.13: estilos en línea (RN-23),
  semana «del 14 al 18 de diciembre», saludo por hora, porcentajes con redondeo half-even como `round()` de Python,
  hallazgos abiertos por severidad (máximo 10), solo enlaces http(s) y el HTML en ASCII con entidades.
- **Avance del correo** (`proyecto_avance` y `calcular_avance` de la 4.13): vive aquí porque este micro arma el correo con él. Se
  guarda en `sicet_proyecto.ref_avance` (excepción BD-TIP-05 aún `[PENDIENTE DE APROBAR]`) **con las claves de la 4.13**
  (`titulo`, `ejecucion.filas`, `modo_total`, `resumen.actividades`, `enlaces.lista`, `diseno_auto_v48`…), para leer igual lo migrado;
  la nota va en `des_nota`, con `stp_modifica` y `cve_usuario_modifica`. La lectura es tolerante como la 4.13 (JSON roto o vacío =
  sin avance; números como texto «98%» o «2,5»; el «Diseño» manual de antes de la v4.8 pasa a calcularse de la tabla).
- El cálculo va en Java (`AvanceCalculado`), no en SQL: es sobre un JSON que no se consulta por SQL (así lo dice su comentario en el
  DDL). Se prueba contra la salida de la 4.13 con el mismo JSON, con su redondeo al par y el `'%.2f'` sobre el valor binario exacto.
- El API usa nombres snake_case propios (`nom_fila`, `por_avance`…) y el mapeo a las claves de la 4.13 queda dentro del micro. Los
  números llegan como `BigDecimal` y se valida que sean enteros (CP) o de 0 a 100 con dos decimales (avance y peso): con `Integer`,
  Jackson convierte 2.5 en 2 sin avisar. Como en el formulario de la 4.13, los renglones sin nombre ni total, las actividades sin
  nombre y los enlaces vacíos no se guardan. Una dirección que no es http(s) responde 400 (la 4.13 la aceptaba; el correo de
  todos modos no la vuelve enlace).
- Diferencia intencional: un título de resumen vacío usa el de siempre; la 4.13 pintaba un encabezado vacío.
- El JSON se arma siempre igual y `jsonb` lo normaliza: guardar lo mismo deja el mismo texto y no mueve la huella de «sin cambios».
- Destinatarios: Para y CC del proyecto más los integrantes con copia (sin el líder ni la propia persona), sin repetidos.
  Si la cuenta no tiene correo o no hay Para, `.eml` y enviar responden 409.
- Descargar el `.eml` registra el envío con estado `borrador` y cuenta como el estatus de la semana, como el borrador de
  Outlook en la 4.13. «Prueba a mí» (disparo `prueba_propia`) no actualiza la semana ni la huella.
- **Huella del contenido** (sin cambios desde el último envío): SHA-256 de avance, nota, tareas manuales y casos manuales, 20 hex.
  Es un formato nuevo: la primera comparación después de migrar puede decir «cambió». Los casos van al final y solo si hay
  (revisión del 21/12/2026: antes, cambiar solo los casos decía «sin cambios»); un proyecto sin casos manuales conserva su huella.
  `mssice-equipo` la vuelve a calcular para sus alertas (`HuellaEstatus`). OJO: las dos copias se prueban con el mismo vector
  (`HuellaVectorTest` aquí, `CalculoTest` allá); si se cambia una, se cambia la otra en el mismo cambio.
- Los estados que cuentan como hallazgo cerrado salen del parámetro `tfs_estados_cerrados` y, si no existe, de la lista de
  la 4.13. Se evitó una V3 para no romper los checksums compartidos.
- **Programador semanal** (`ProgramadorEnvios`, `revisar_envios` de la 4.13): solo existe con `PROGRAMADOR_HABILITADO=true`, y
  entonces exige `ENVIO_SMTP_HABILITADO=true` o el micro no arranca (mejor no arrancar que creer que los correos salen). Cada
  minuto (`@Scheduled`, 30 s después de arrancar) busca los proyectos no pausados, de una cuenta vigente y aprobada, con un día
  `semanal` igual a hoy (0 = lunes, zona `TZ`), con `ref_hora_envio` ya pasada (HH:MM comparada como texto) y sin envío hoy.
  Los días `daily` no envían nada: son las juntas que el correo menciona.
- **Candado por proyecto en la base**, sin tabla nueva ni V3: `UPDATE sicet_proyecto SET fec_ultimo_envio = hoy WHERE … AND
  fec_ultimo_envio IS DISTINCT FROM hoy`. El pod que actualiza la fila envía; los demás reciben 0. Probado con dos pods.
- El envío programado sale como el manual (remitente «SICE · <persona>», `Reply-To` la persona, mismos destinatarios) con
  disparo `programado` y usuario `programador`. Cuenta sin correo, sin «Para» o un destinatario fuera de
  `ENVIO_DOMINIOS_PERMITIDOS` queda en el historial con estado `error`, igual que una falla del relay. **No se reintenta ese día**
  (el día ya quedó tomado): un reintento automático podría duplicar un correo que el relay sí aceptó.
- **Formato de Excel del avance** (`formato_excel.py` de la 4.13): Apache POI 5.4.1, la misma versión de `mssice-tfs`.
  `LibroArchivo` es copia del lector de `mssice-tfs` (no hay librería común entre micros; si se corrige uno, se corrige el otro).
  Topes del lector (los dos micros): 10 000 filas por hoja (filas con formato y sin datos más abajo se saltan; con datos, 400),
  200 columnas y 100 MB por parte del `.xlsx` descomprimida (`ZipSecureFile`, de toda la JVM): POI arma el libro en memoria y un
  archivo de 10 MB puede descomprimirse a cientos de MB.
  `GeneradorFormato` arma las tres hojas de la 4.13 con sus textos, fórmulas y validaciones; `FormatoEjecucion` lee el formato
  del sistema (resumen por HU o detalle por caso) y el SGMP_PC_DA_DisEjePbaQA, con los mismos sinónimos y mensajes de la 4.13.
  Se prueba contra la salida de `formato_excel.leer` con los mismos libros, en los dos sentidos.
- La carga reemplaza solo la tabla de ejecución (`ind_desde_excel`, `num_identificados` del SGMP): el título, el resumen, los
  enlaces y la nota se quedan, y la nota no se toca (`guardarSoloAvance`). El mensaje de éxito es el de la 4.13.
- Si algo no cumple no se guarda nada: 400 `FORMATO_INVALIDO` con los primeros 12 errores, uno por renglón, y «… y N más.».
- Diferencias intencionales con la 4.13: máximo 300 renglones, 100 000 CP por conteo, nombre de HU de 300 caracteres y la
  observación armada del SGMP recortada a 1 000 con «…»; el error repite un número como «0» donde la 4.13 decía «0.0».
- Igual que la 4.13: un renglón guardado con total 0 y pendientes no vuelve a cargarse desde el formato descargado (no cumple los
  criterios de aceptación); hay que corregirlo en el Excel.
- `ArchivoEml` pasó a `ArchivoDescarga`: lo usan el `.eml` y el `.xlsx`.
- **Guardar el avance y cargar el formato bloquean el proyecto** (`bloquearProyecto`, `SELECT … FOR UPDATE`, como mssice-tfs) antes de
  leer lo actual: dos guardados del mismo proyecto (dos pestañas) esperan su turno en vez de dejar dos listas de actividades vigentes.
  Sin `ind_limpiar_concluidas` en el cuerpo se conserva lo guardado; el service lo resuelve y la consulta recibe un booleano.
- **Actividades de la semana y casos manuales** (`guardar_tareas_casos` de la 4.13): van en el mismo GET/PUT del avance, para que el
  «Guardar» de la pantalla sea uno solo y en una transacción. Viven en `sicet_tarea` y `sicet_avance_caso_area` con origen `manual`.
  Una lista nula no se toca (el `t_presente` de la 4.13); una lista reemplaza solo las manuales, con baja lógica, y **solo si cambiaron**
  (guardar lo mismo no da de baja ni vuelve a insertar). Reglas de la 4.13: sin descripción ni observaciones, o un caso sin nombre, no se
  guarda. El estado sale de `sicec_estado_tarea` y es obligatorio (la 4.13 aceptaba texto libre; la tabla no). Hasta 100 actividades y
  300 casos.
- **Lo de TFS se ve y no se edita**: mssice-tfs vuelve a escribir esas filas (orden 1000 en adelante) en cada sincronización, así que un
  cambio hecho aquí se perdería en minutos. Diferencia con la 4.13, donde el formulario también reescribía las filas de TFS y la captura
  rápida corregía los conteos de sus casos hasta la siguiente carga. Si en el cuerpo vienen filas `tfs`, se ignoran.
- Un proyecto sin actividades ni avance capturado propone las tres de ejemplo de la 4.13 (`TAREAS_EJEMPLO`); no se guardan hasta que la
  persona guarda. Las sugerencias son las frases de tipo tarea de `sicet_frase` (sin filas, las de la 4.13) más lo que la persona ya
  escribió en sus proyectos, hasta 150.
- **Copia al jefe de área** (`cc_con_jefe` de la 4.13, donde cada PC guardaba su «Correo de mi jefe de área»): una configuración del
  equipo que **guarda el jefe** desde Equipo — decidido por el responsable el 22/12/2026. Parámetros `copia_jefe_activa` («1»/«0»; sin
  fila, **encendida**) y `copia_jefe_para` (correos separados por coma; vacío o sin fila, los jefes vigentes y aprobados con correo en su
  cuenta). Se agrega al final de CC en la vista previa, el `.eml`, el envío por relay y el programado, sin repetir a nadie de Para, CC,
  los integrantes ni a la persona; «solo a mí» no la lleva. Si está encendida y nadie tiene correo, la vista previa lo avisa y el correo
  sale sin esa copia. Un correo fuera de `ENVIO_DOMINIOS_PERMITIDOS` sí se guarda (la lista cambia por ambiente): la consulta lo avisa y
  el envío se detiene con `DESTINATARIO_NO_PERMITIDO`, como cualquier otro destinatario.
- **Frases sugeridas** (`sicet_frase`, `frases.json` de la 4.13): una sola lista para todo el equipo que **administra el jefe**
  (pantalla Frases del portal); el operativo solo las usa — decidido por el responsable el 21/12/2026. Tipos `tarea` (sugerencias de la
  descripción), `observacion` y `nota` (botones en Avance). Mientras la tabla no tenga ninguna fila, ni de baja, se usan las de la 4.13
  (`FrasesSugeridas.PREDETERMINADAS`, como la 4.13 sembraba su archivo una vez); después mandan las guardadas, aunque una lista quede
  vacía. Al guardar: se quitan espacios, vacías y repetidas; una lista nula no se toca (la primera vez se guardan las predeterminadas de
  ese tipo) y una lista igual a la vigente no se reescribe; si cambió, baja lógica de la anterior e inserción en orden. Dos guardados a
  la vez se ordenan con un candado de transacción (`pg_advisory_xact_lock`), porque el usuario de la aplicación no actualiza catálogos.
  Las frases de observación y nota llegan en el GET del avance (`frases`) solo a quien edita. Hueco conocido: si el primer guardado
  manda las tres listas vacías, la tabla sigue sin filas y vuelven las de la 4.13.
- **Anexo de TFS** (`correo.html` de la 4.13, con `ind_incluir_hallazgos`): «Gráfico asignación» (estado × responsable con totales;
  más de 7 responsables se juntan en 6 y «Otros»), la **dona** de hallazgos por estado (`DonaPng`, PNG dibujado en Java puro, sin AWT,
  para que corra igual en un pod sin fuentes), los hallazgos abiertos, la **imagen de la consulta** y los **dashboards** (título, imagen y
  «Ver en TFS»). Las imágenes van como partes `multipart/related` con `Content-ID` (`estado_hallazgos`, `estatus_tfs`, `dashboard_tfs_N`),
  como las incrustaba Outlook; la vista previa las pone en línea como `data:` (`htmlEnLinea`) porque el iframe no resuelve `cid:`.
- Las capturas las sube la persona en Datos de TFS (`mssice-tfs` las guarda en el NFS); aquí solo se leen (`LectorCapturas`, `NFS_RUTA`
  de solo lectura, ruta validada para no salir de la base). Si falta un archivo, el correo sale sin esa imagen y la vista previa avisa.
  Diferencia con la 4.13: allá se capturaban solas con el navegador y el usuario de Windows y se leían con OCR; en un pod no hay ni lo
  uno ni lo otro — la captura automática es `[POR DEFINIR]`.
- **Limpiar concluidas** (`ind_limpiar_concluidas`, se cambia desde la pantalla del avance): al registrar un envío con estado `enviado`
  (relay o programado) da de baja las actividades manuales concluidas que no se repiten. El `.eml` es un borrador y no limpia, como el
  borrador de Outlook en la 4.13. La huella se guarda ya sin ellas, para que la limpieza no cuente como un cambio de la persona.

**Una baja cierra la sesión** (29/12/2026): además de firma, emisor y `type=access`, el decodificador valida con `CuentaVigente`
(copia idéntica en los cinco micros) que el `sub` tenga una cuenta vigente en `sicet_cuenta` (`stp_baja IS NULL`). Solo se recuerda el
«vigente», 30 s por usuario, para no consultar la base en cada petición: una baja aplica en todos los micros en a lo más 30 s y una
cuenta reactivada entra al momento. Sin base, o si la consulta falla, el token no pasa (falla cerrado). Las pruebas de controller con
`jwt()` no pasan por el decodificador; las que usan un token real simulan `JdbcTemplate`.

**Imagen**: `Dockerfile` multietapa, el mismo en los cinco micros. Las imágenes base van en `--build-arg BUILDER_IMAGE` y
`RUNTIME_IMAGE`, sin valor por omisión, hasta que Arquitectura las apruebe (guía de despliegue, P-9). Corre como `1001:0`, con `PORT=8080`.

**Pendientes que afectan el código**
- Host, puerto, cuenta y buzón remitente del relay SMTP: `[POR DEFINIR]` con Arquitectura.
- La ruta del NFS por ambiente (P-11 de la guía de despliegue) la asigna Infraestructura — `[POR DEFINIR]`.
- **CronJob de OpenShift o `@Scheduled` dentro del micro**: hoy es `@Scheduled` con candado en la base, para no depender de un
  objeto nuevo en el namespace. Qué prefiere la plataforma es `[POR DEFINIR]` con Arquitectura (`plan-migracion.md`, sección 4).
- Si un pod muere entre tomar el día y entregar el correo, ese proyecto no se envía ese día (hueco conocido; queda sin fila en el
  historial). Desde el 29/12/2026 Equipo lo avisa («No salieron», motivo `sin_registro`, a los 15 minutos de su hora), igual que un
  envío que quedó en `error`, y la persona lo envía a mano.
- La sincronización automática de TFS (`revisar_sincronizaciones` de la 4.13) vive en `mssice-tfs`: sincroniza en los 15 minutos
  previos al envío de los proyectos con `ind_sync_antes`, así que este micro no lo llama. Si TFS falla, el correo sale con los
  últimos datos cargados (la 4.13 agregaba un aviso al mensaje; aquí el error queda en Datos de TFS).
- El resumen al jefe vive en `mssice-equipo`.
