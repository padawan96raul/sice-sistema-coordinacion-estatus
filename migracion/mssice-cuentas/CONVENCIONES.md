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
| Seguridad | Emisor del JWT HS256 de SICE (este micro) y OAuth2 Resource Server para sus propios endpoints |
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
`JPA_SHOW_SQL`, `SICE_AUTENTICACION`, `DOCS_ENABLED`, `SWAGGER_ENABLED`, `SWAGGER_ROUTE`, `HEALTH_DETAILS`, `FLYWAY_MODO`,
`FLYWAY_BASELINE`, `FLYWAY_USER`, `FLYWAY_PASSWORD`, `SICE_LLAVE_CREDENCIALES`.

**Ningún placeholder lleva valor por omisión**: nada de `${PORT:8080}` ni `${DOCS_ENABLED:true}`. Un
default es un valor de configuración versionado en el repo, y además silencia el arranque cuando falta
la variable: el servicio levanta con el valor equivocado en vez de fallar. Todas son obligatorias. Los
valores de ejemplo viven en `.env.example` y los de las pruebas en
`src/test/resources/config/application.yaml`; al agregar una variable, darla de alta en los tres lugares.

Este micro firma con `JWT_SECRET` y `JWT_ISSUER`; los demás micros deben tener exactamente los mismos o todo responde 401.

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

| Micro | Estado |
|---|---|
| `mssice-cuentas` | Login con Directorio Activo o con contraseñas propias (servidor del equipo), emisión del JWT, administración de cuentas y «Mi conexión»: la contraseña del Instituto de cada persona, cifrada, para TFS y el correo (V4), que se borra al dar de baja la cuenta (V5), cuando el jefe restablece su contraseña de SICE o cuando la persona la quita. 68 pruebas; probado con PostgreSQL 16, un LDAP de prueba y el servidor del equipo |
| `mssice-proyectos` | Proyectos y destinatarios: consultar, alta, edición, pausa y baja lógica (que también da de baja sus destinatarios, integrantes y días de envío, V6); días de la semana del envío semanal, integrantes del equipo en copia y plantillas de correo del equipo (V4). 33 pruebas; probado con PostgreSQL 16 |
| `mssice-tfs` | Datos de TFS: sincronizar la consulta de hallazgos con la cuenta del Instituto de quien registró el proyecto («Mi conexión») o con la cuenta de servicio, importar CSV/TSV/XLSX o texto pegado, consultar, sincronización automática (periódica y antes del envío, con su periodo editable por el jefe) y capturas para el correo (imagen de la consulta y dashboards, al NFS). 86 pruebas; probado con PostgreSQL 16 y un TFS simulado que pide la cuenta |
| `mssice-envios` | Correo de estatus: captura del avance (actividades de la semana, ejecución, casos, resumen, enlaces y nota), vista previa, descarga del `.eml` para Outlook, envío por SMTP desde el buzón de la persona («Mi conexión») o por el relay (apagado por variable), «Enviarme una prueba», formato de Excel del avance (descargar y cargar), envío semanal programado, copia al jefe de área y al equipo, frases sugeridas, anexo de TFS (gráfico de asignación, dona de hallazgos, imagen de la consulta y dashboards) e historial. 135 pruebas |
| `mssice-equipo` | Tablero del equipo: KPI, avance por operativo, proyecto y sprint, alertas de estatus sin actualizar, de estatus que no salieron y de contraseñas del Instituto sin capturar, rechazadas o por actualizar, hallazgos abiertos, tendencia semanal, evaluaciones de pantalla y resumen por correo al jefe (manual, programado y su configuración). 61 pruebas |

**API**
- `/v1/auth` (sobre `mensaje / respuesta / estatus / code`, camelCase, el que espera el portal del arquetipo):
  `POST login {usuario, password}`, `POST refresh {refreshToken}`, `POST logout`, `GET perfil`, `GET modo` (público: `{modo, registroAbierto}`).
  Solo con `SICE_AUTENTICACION=local` (en `directorio` responden 404 `NO_DISPONIBLE`): `POST registro {usuario, nombreCompleto, correo, password}`
  (público; crea la cuenta pendiente de aprobación) y `POST contrasena {passwordActual, passwordNueva}` (con token; devuelve un par nuevo).
- `/v1/cuentas` (sobre `ResponseServiceDto`, snake_case, solo `ROLE_JEFE`): `GET`, `GET/{id}`, `POST`, `PUT/{id}`, `DELETE/{id}` y, en modo local,
  `POST/{id}/contrasena` (restablecer: genera una temporal y, por seguridad, también quita la contraseña del Instituto guardada de esa
  persona, que la captura de nuevo). En modo local el alta y el restablecimiento devuelven `contrasena_temporal` una sola vez.
- `/v1/mi-conexion` (sobre `ResponseServiceDto`, snake_case, cualquier rol con sesión; siempre la cuenta del token): `GET` el estado
  (`ref_usuario`, `ind_capturada`, `stp_actualizada`, `num_dias`, `ind_vencida`, `stp_rechazo_tfs`, `stp_rechazo_correo`, `ind_pedir`,
  `des_motivo`), `PUT {ref_usuario, password}` y `DELETE` («Quitar mi contraseña»: la da de baja y deja el secreto en NULL, como la
  baja de la cuenta; sin una guardada responde 200 igual). La contraseña nunca vuelve en ninguna respuesta.

**Mi conexión** (decisión del 22/12/2026, AGENTS.md): cada persona guarda su contraseña del Instituto para que `mssice-tfs` lea TFS y
`mssice-envios` envíe desde su buzón. Va cifrada con AES-256-GCM en `sicet_conexion_institucional.ref_cifrado` (V4), con el formato
`v1:` + Base64 de IV (12 bytes) + cifrado + etiqueta (128 bits). La llave es `SICE_LLAVE_CREDENCIALES`: 32 bytes en Base64, la misma en
`mssice-cuentas` (cifra), `mssice-tfs` y `mssice-envios` (descifran). Sin ella, o si no mide 32 bytes, el micro no arranca y el mensaje
nombra la variable. En el servidor del equipo la genera el lanzador en `datos-servidor/llave-credenciales.key` (la demo, en `datos/`), con permisos solo del dueño; en
OpenShift va en un Secret. `CifradorConexion` es copia idéntica en los tres micros, cambiando solo el paquete.
- Usuario: `DOMINIO\usuario` o `usuario@dominio`, hasta 151 caracteres (50 + `\` + 100); contraseña de 1 a 256. Guardar limpia los rechazos.
- **Al dar de baja una cuenta se borra su contraseña** (protocolo de seguridad, decisión del responsable del 28/12/2026): `darDeBaja`,
  en la misma transacción, llama a `ConexionRepository.darDeBajaPorCuenta`, que da de baja la conexión y deja `ref_cifrado` en NULL
  (el usuario `app` no borra filas, BD-USR-02). El CHECK `sice_ch_conexion_institucional_secreto` de V5 impide una conexión de baja con
  secreto, y `sice_ch_conexion_institucional_formato` una contraseña en claro. Si la cuenta se reactiva, `GET /v1/mi-conexion` la da por
  no capturada y guardarla reactiva la misma fila. Reactivar la cuenta (alta del jefe o «Solicita tu cuenta») también llama a
  `darDeBajaPorCuenta`: así no hereda una contraseña guardada en el mismo instante de la baja (V5-01). `mssice-tfs` y `mssice-envios` filtran `ci.stp_baja IS NULL`. La V5 aplicó el mismo
  protocolo a las cuentas que ya estaban de baja (`cve_usuario_baja = 'MIGRACION'`).
- `ind_pedir` se enciende si no está capturada, si TFS o el correo la rechazaron después de guardarla (`stp_rechazo_*`, que marcan
  `mssice-tfs` y `mssice-envios`) o si tiene más de 30 días desde `stp_captura` (V5; no desde `stp_modifica`) (la contraseña del Instituto cambia cada mes). El portal muestra el aviso.
- Cambiar la llave invalida todas las contraseñas guardadas: SICE las pide de nuevo (el descifrado falla y se trata como rechazo).

**Token**: HS256, `iss=mssice-cuentas`, `sub` = usuario de red (`sicet_cuenta.cve_cuenta`), `jti`, `type` (`access`
o `refresh`), `primer_acceso=false`, `roles` = `ROLE_` + `sicec_rol.cve_rol` en mayúsculas y `datos`
(`usuario`, `nombreCompleto`, `cveRol`, `desRol`). Solo el access lleva `roles`; los demás micros rechazan `type≠access`.
Vigencias en `JWT_MINUTOS_ACCESO` y `JWT_MINUTOS_REFRESH` (15 y 20 sugeridos, como GPIA).

**Modo de autenticación** (`SICE_AUTENTICACION`, obligatoria): `directorio` en OpenShift; `local` solo en el servidor del equipo
(decisión del 22/12/2026, AGENTS.md). En `local`: huella BCrypt (factor 12) en `sicet_credencial` (V3), política de 8 a 72 caracteres
con letra y número, 5 intentos fallidos bloquean 15 minutos, la temporal se cambia al primer acceso (el access lleva `primer_acceso=true`
y **sin roles**: solo sirve para cambiarla) y el contador se lleva aunque la cuenta no exista, sin revelar si existe. El bean del
Directorio Activo no se crea en `local`.

**Directorio Activo**: bind LDAP simple con el usuario y la contraseña de quien entra (`AD_URL`, `AD_PRINCIPAL`
con el marcador `{usuario}`, `AD_EXIGIR_TLS`, `AD_TIMEOUT_MS`). No hay cuenta de servicio ni se guarda la
contraseña. Host y dominio `[POR DEFINIR]` con infraestructura.

**Prefijos de tabla**: `sicec_` catálogos, `sicet_` transaccionales, `sicep_` parámetros. Esquema `estatus`.

**Roles**: `ROLE_OPERATIVO` y `ROLE_JEFE` (de `sicec_rol`). El Directorio Activo solo autentica; el rol es de SICE.

**Decisiones tomadas**
- Login institucional con Directorio Activo; SICE no guarda contraseñas (AGENTS.md, 18/12/2026). Vigente en `directorio`;
  en el servidor del equipo (`local`) sí guarda su huella (22/12/2026).
- La cuenta se busca **después** del bind: sin contraseña válida no se revela si alguien tiene cuenta.
- El bloqueo por intentos lo hace el Directorio Activo; SICE no lleva contador propio. Se explican el bloqueo
  (código 775) y la contraseña vencida (532/773); «no existe», «incorrecta» y «deshabilitada» dan el mismo mensaje.
- Usuario de red sin dominio, `[a-z0-9._-]`: evita inyección en el principal LDAP. Contraseña vacía nunca llega al
  directorio (sería un bind anónimo).
- Refresh con rotación: el usado se revoca y un segundo uso responde 401. Al renovar se relee la cuenta, así
  una baja o un cambio de rol aplica en ≤ 15 minutos.
- Login sin `@Transactional`: el bind puede tardar y no debe tener tomada una conexión.
- Un alta de un usuario que estaba de baja reactiva la misma fila (`cve_cuenta` es único en toda la tabla).
- Un jefe no cambia su propio rol ni se da de baja.
- Las migraciones V1 a V6 son copia idéntica de las de `mssice-proyectos`; aquí se corre con `FLYWAY_MODO=validar`
  mientras se decide qué micro migra `[POR DEFINIR]`.

**Una baja cierra la sesión** (29/12/2026): además de firma, emisor y `type=access`, el decodificador valida con `CuentaVigente`
(copia idéntica en los cinco micros) que el `sub` tenga una cuenta vigente en `sicet_cuenta` (`stp_baja IS NULL`). Solo se recuerda el
«vigente», 30 s por usuario, para no consultar la base en cada petición: una baja aplica en todos los micros en a lo más 30 s y una
cuenta reactivada entra al momento. Sin base, o si la consulta falla, el token no pasa (falla cerrado). Las pruebas de controller con
`jwt()` no pasan por el decodificador; las que usan un token real simulan `JdbcTemplate`.

**Imagen**: `Dockerfile` multietapa, el mismo en los cinco micros. Las imágenes base van en `--build-arg BUILDER_IMAGE` y
`RUNTIME_IMAGE`, sin valor por omisión, hasta que Arquitectura las apruebe (guía de despliegue, P-9). Corre como `1001:0`, con `PORT=8080`.

**Deuda conocida**
- Lista de revocados en memoria (`ListaNegraTokens`), igual que GPIA: se pierde al reiniciar, no se comparte
  entre réplicas y los demás micros no la consultan (aceptan el access de un logout hasta que vence). Una baja de cuenta sí
  cierra la sesión en todos (`CuentaVigente`, 29/12/2026). El logout se resuelve con una tabla o caché compartida `[POR DEFINIR]`.
- Las cuentas `ind_pendiente` (cargadas de la 4.13 sin usuario de red) se aprueban con `PUT` desde la pantalla Cuentas del portal.
