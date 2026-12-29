# Convenciones de SICE

Este archivo lo genero el arquetipo de portales. CLAUDE.md y AGENTS.md remiten a el dentro de este
repositorio, y **gana sobre las skills del plugin**: aqui va lo que es cierto de ESTE
sistema y de ningun otro.

Las convenciones generales del instituto NO van aqui: ya estan en el plugin `imss-desarrollo`,
en las skills `frontend-imss`, `backend-imss` y `estandares-bd`. Repetirlas crea dos copias que
se desincronizan.

> Llena los marcadores `< >` y borra lo que no aplique. Un `CLAUDE.md` con marcadores sin
> llenar es peor que no tenerlo: afirma cosas falsas con autoridad.

## Qué es este proyecto

Sistema de Coordinación de Estatus

| | |
|---|---|
| Portal | `guisice-portal` (Angular 21 zoneless, PrimeNG, Elf) |
| Micro de login | `mssice-cuentas` |
| Micro de cuentas | `mssice-cuentas` (`/v1/cuentas`, solo jefe; pantalla **Cuentas**) |
| Proxy de desarrollo | `https://sice-ds.ejemplo.mx` — [POR DEFINIR]: lo derivó el generador; el host real lo asigna infraestructura |
| Otros micros | `mssice-proyectos`, `mssice-tfs`, `mssice-envios` y `mssice-equipo` (pantallas **Proyectos**, **Datos de TFS** (con sus capturas para el correo), **Avance del correo**, **Correo de estatus**, **Frases**, **Plantillas** y **Equipo**) |
| Mi conexión | `mssice-cuentas` (`/v1/mi-conexion`, todos los roles; pantalla **Mi conexión**, la contraseña del Instituto para TFS y el correo) |

## Con qué se verifica

Lee también `BASE_FRONTEND.md`: describe las imágenes del contenedor, los adaptadores de sesión y
el contrato HTTP con errores estables, escrituras y snapshots sin caché, además de
la política de inactividad. El cierre por inactividad está desactivado hasta que el proyecto defina
sus tiempos; los claims y el contrato HTTP del login se adaptan explícitamente.

```bash
npm ci
npm test                 # Karma + Jasmine
npx ng build             # el build de produccion es el unico que ejerce el modo estricto
npx ng serve             # usa proxy.conf.json
```

**Un cambio no esta terminado hasta que `ng build` y `ng test` pasan y leiste la salida.**

## Roles

Los que emite `mssice-cuentas` en el claim `roles`, y que tienen que coincidir **exactamente** con
`security/CodigoRol.java` del micro:

| Rol | Qué puede hacer |
|---|---|
| `ROLE_OPERATIVO` | Ve su tablero en Equipo y opina sobre la pantalla; ve sus proyectos; los registra, edita, pausa y da de baja; configura, sincroniza y carga sus datos de TFS; elige los días del envío semanal, el equipo en copia y una plantilla para llenar el correo; captura el avance de su correo (con las frases sugeridas) y lo carga desde el formato de Excel; se envía una prueba; guarda su contraseña del Instituto en Mi conexión |
| `ROLE_JEFE` | Ve el tablero del equipo con las opiniones de pantalla y el resumen por correo (vista previa, configuración y «Enviar ahora») y cambia cada cuántos minutos se sincroniza TFS; ve los proyectos de todo el equipo con su responsable, sin modificarlos, y sus datos de TFS y su avance en lectura (descarga el formato de Excel, no lo carga); administra las cuentas (alta, edición, aprobar, baja), salvo su propio rol y su propia baja; administra las frases sugeridas y las plantillas de correo del equipo y la copia al jefe de área en los correos de estatus; guarda su contraseña del Instituto en Mi conexión |

El front solo decide qué pinta. **La autorizacion real la hace el back** con `@PreAuthorize`: si
el front deja ver algo que el back rechaza, el usuario recibe un 403 lejos de donde se causo.

## Decisiones ya tomadas

Cosas que alguien va a querer "arreglar" y no hay que tocar. Anota el por qué:

- El login depende del modo que da `GET /v1/auth/modo` (`ModoAutenticacionService`; si falla, se supone `directorio`):
  - `directorio` (OpenShift): usuario de red y Directorio Activo — **por qué:** SICE no guarda contraseñas ahí (AGENTS.md, 18/12/2026).
    Sin primer acceso, cambio ni restablecimiento.
  - `local` (servidor del equipo en la PC del jefe, decisión del 22/12/2026): «Solicita tu cuenta» (`registro`), cambio de contraseña
    obligatorio con la temporal (`cambiar-contrasena`, con `canActivateCambio`: el token de primer acceso no trae roles y el resto del
    portal lo rechaza), «Cambiar contraseña» en el menú y, en Cuentas, la temporal del alta y de «Restablecer contraseña» se muestra
    una sola vez hasta «Ya la entregué». La política (8 a 72, letra y número) se repite en el portal y la valida el micro.
- El login manda `{usuario, password}` y muestra el `mensaje` del back (sin cuenta, pendiente, bloqueado, contraseña vencida).
  El interceptor lee `businessMessage` y, si no viene, `mensaje` (el sobre de `/v1/auth`).
- `UsuarioSesion.matricula` guarda el usuario de red (sale del `sub`); el nombre del campo viene del arquetipo.
- Fondo del login en CSS (guinda): la plantilla apuntaba a `/img/BG.svg`, que no existe.
- Las pantallas de un solo rol usan `exigirRol(...)` (`core/auth/guardian-rol.ts`) en la ruta y `roles` en la opción del menú — **por qué:**
  quien no tiene el rol ni ve la opción ni entra por URL; igual el micro responde 403.
- Las confirmaciones pasan la acción como **segundo argumento** de `ModalDialogService.showDialog(modelo, confirmado => ...)` — **por qué:**
  el servicio del arquetipo reemplaza `funcionConfirmar` del modelo; puesta ahí, la acción nunca corre (pasó con la baja de proyectos, 18/12/2026).
- Bootstrap 5.3.8 de npm, solo dentro de `.portal` (`shared/styles/bootstrap-portal.scss`) — **por qué:** cargado global descuadra la barra de gob.mx.
- La pantalla de TFS es hija de Proyectos (`RUTA.PRIVADO.TFS`, enlace con `rutaTfs(id)`) y sin guard de rol — **por qué:** la leen
  el jefe y el operativo dueño; a otro operativo el micro le responde 404 y la pantalla lo muestra.
- Sus lecturas van sin caché (`{ cache: false }`) — **por qué:** una sincronización o una carga cambian los conteos al momento.
- La importación es multipart por `mutar` con `FormData` — **por qué:** el interceptor no pone el `Content-Type` JSON a un `FormData`
  y el navegador arma el boundary.
- El correo se descarga como `.eml` con `ApiTableroService.descargar` (POST, `responseType: 'blob'`) — **por qué:** en un pod no hay
  Outlook; el `.eml` lleva `X-Unsent: 1` y la persona lo envía desde su buzón. El nombre sale de `filename*` del Content-Disposition.
- El interceptor lee el sobre JSON de un error que llega como Blob (`leerErrorBlob`) — **por qué:** sin eso, una descarga fallida
  mostraba un mensaje genérico en vez del `businessMessage` del micro.
- La vista previa del correo va en un `iframe` con `sandbox=""` y `bypassSecurityTrustHtml` — **por qué:** el correo trae estilos en
  línea (Outlook ignora hojas de estilo) y el sanitizador de Angular los quitaría; el sandbox vacío no deja correr scripts ni tocar la sesión.
- «Enviar desde SICE» pide confirmación que nombra a los destinatarios — **por qué:** una aprobación vale para un envío (regla 14).
- La pantalla **Equipo** es una sola para los dos roles y sin guard — **por qué:** `mssice-equipo` filtra por el token; el operativo
  ve lo suyo y el jefe a todo el equipo. Solo el jefe ve la tabla de operativos y las opiniones (el micro le responde 403 al operativo).
- Equipo usa los tipos en snake_case del micro sin renombrar (`equipo.model.ts`) — **por qué:** son lecturas que se pintan tal cual.
- Las fechas de Equipo van como `dd/MM HH:mm`, sin nombre del día — **por qué:** el portal no registra un locale en español
  (`LOCALE_ID`) y el `DatePipe` pintaría «Tue». Registrar `es-MX` para todo el portal es una decisión aparte.
- La tendencia es una tabla con una barra de avance de una sola tinta, no una gráfica — **por qué:** con 12 semanas y una serie,
  la tabla se lee igual y no necesita leyenda, tooltip ni vista alterna para accesibilidad.
- El **Resumen al jefe** es una tarjeta de Equipo que solo pide y pinta el jefe (`isJefe`), con la vista previa en el mismo tipo de
  iframe con `sandbox=""` que el correo de estatus y «Enviar ahora» con confirmación que nombra asunto y destinatarios — **por qué:**
  regla 14; el micro también exige el rol (403 al operativo). **Configurar** abre un formulario con lo guardado (días 0 = lunes,
  hora con `type=time`, Para vacío = el primer jefe con correo); sin días no deja guardar. El micro valida otra vez.
- **Sincronización automática de TFS** es una tarjeta de Equipo (`equipo/componentes/sincronizacion-tfs`) que solo se pinta para el jefe,
  aunque el dato es de `mssice-tfs` (`API.TFS.SINCRONIZACION`) — **por qué:** es una configuración del equipo, no de un proyecto, y Equipo
  ya es donde el jefe configura el resumen. Componente aparte para no crecer `equipo.ts`. Valida 0 a 1440 entero antes de guardar y avisa
  cuando el programador o TFS están apagados en el ambiente.
- **Copia al jefe de área** es otra tarjeta de Equipo (`equipo/componentes/copia-jefe`, `API.ENVIOS.COPIA_JEFE`) que solo se pinta para el
  jefe — **por qué:** el responsable decidió el 22/12/2026 que es una configuración del equipo que guarda el jefe. Valida los correos con
  la misma regla del micro antes de guardar y pinta los avisos del micro (sin correo de jefe, dominio no permitido, apagada).
- **Avance del correo** (`features/private/avance`, `RUTA.PRIVADO.AVANCE`) es hija de Proyectos como TFS y Correo, sin guard de rol, con
  enlace desde la fila del proyecto y desde Correo — **por qué:** la leen el jefe y el dueño; el micro decide (`ind_editable`) y el jefe la
  ve con el `fieldset` deshabilitado. **Los porcentajes no se calculan en el portal**: los manda el micro al guardar (`calculo`); con cambios
  sin guardar se ocultan y la pantalla lo avisa — **por qué:** las reglas de la 4.13 (redondeo al par, fuentes diseño/ejecución, promedio
  ponderado) viven en un solo lugar. Los números se editan como texto y se convierten al guardar (aceptan coma decimal; los conteos de CP, solo dígitos, porque «1,000» se leía como 1); los rangos los
  valida el micro y su 400 lo muestra el interceptor. Los `<select>` marcan su opción con `[selected]`: `[value]` en el `<select>` no
  se aplica cuando las opciones salen de un `@for` (pasó en el recorrido: todas las fuentes decían «Lo capturo»).
- La tarjeta **Formato de Excel** del avance va fuera del `fieldset` — **por qué:** el jefe también descarga el formato; «Cargar Excel
  lleno» solo se pinta si `ind_editable`. La descarga es `ApiTableroService.descargar(url, undefined, nombre, 'GET')` (el método
  aceptó GET) y la carga es multipart por `mutar` con `FormData` (parte `archivo`), como la importación de TFS. La validación del
  formato la hace el micro; si falla, el interceptor muestra su lista de errores. Con cambios sin guardar, cargar pide confirmación
  — **por qué:** la carga reemplaza la tabla de ejecución y se perderían.
- El modal respeta los saltos de línea del mensaje (`white-space: pre-line`) y, si trae más de una línea, lo alinea a la izquierda
  (`modal-mensaje-lista`) — **por qué:** el 400 `FORMATO_INVALIDO` es una lista de errores; centrada y en un solo párrafo no se leía.
- **Actividades de la semana** y **Diseño de casos de prueba** son tarjetas de Avance y se guardan con el mismo «Guardar» — **por qué:**
  así lo hacía el formulario de la 4.13 y el micro lo guarda en una transacción. Las filas de TFS se pintan aparte, atenuadas y sin
  campos, y no se mandan — **por qué:** mssice-tfs las reescribe en cada sincronización. El estado sale de `estados_tarea` del micro, no
  de una lista en el portal; una actividad nueva empieza «En proceso» como en la 4.13. Las sugerencias van en un `<datalist>`.
- **Frases** (`features/private/frases`, `RUTA.PRIVADO.FRASES`) es del jefe (`exigirRol(ROL.JEFE)` y `roles` en el menú) — **por qué:**
  una sola lista para el equipo, decidido el 21/12/2026; el micro responde 403 al operativo. Una frase por renglón y `\n` escrito dentro
  de la frase para un salto de línea, como el `frases.json` de la 4.13. Los topes (100 por tipo, 1000 caracteres) se avisan antes de
  guardar, y el micro valida otra vez.
- En Avance, las frases de observación se **agregan al final** de la última observación enfocada (`obsActiva`) y las de nota al final de
  la nota, en un renglón nuevo — **por qué:** diferencia con la 4.13, que insertaba en el cursor del último campo; con `[value]` y
  señales, insertar en el cursor obliga a leer el DOM. Los botones de observación están deshabilitados hasta enfocar una observación.
- **Capturas para el correo** es una tarjeta de Datos de TFS (`tfs/componentes/capturas-tfs`): la imagen de la consulta y hasta 5
  dashboards, que el correo pone en su anexo — **por qué:** en un pod no hay navegador con el usuario de Windows para capturarlos solos
  como la 4.13; la persona los sube. Solo el operativo sube y quita (`isEditable`); el jefe las ve. Las miniaturas se piden con
  `descargar(..., 'GET')` y se pintan como `blob:` que se revocan al destruir el componente — **por qué:** el `<img src>` no lleva el
  token. Tipo y tamaño se revisan antes de subir y el micro valida otra vez por la firma del archivo.
- `textarea.form-control { height: auto; }` en `override-bootstrap.css` — **por qué:** el arquetipo fija `.form-control` a 39 px y eso
  ignoraba el `rows` de todos los textarea.
- **Aviso de «Mi conexión»** (`#aviso-conexion` en `Private`): se muestra en todas las pantallas, menos en la propia Mi conexión,
  mientras `GET /v1/mi-conexion` diga `ind_pedir` (sin capturar, rechazada por TFS o el correo, o con más de 30 días), con el motivo
  que redacta el back y la liga «Capturar mi contraseña» o «Actualizar mi contraseña». Se vuelve a consultar en cada navegación y
  cuando Datos de TFS o Correo reciben `CONTRASENA_INSTITUCIONAL_RECHAZADA` — **por qué:** la contraseña del Instituto cambia cada
  mes y la persona se entera aunque no esté en la pantalla que falló. `MiConexionService` consulta sin caché ni spinner.
- **«No salieron»** es un grupo de alertas de Equipo (`#alertas-no-salieron`, `alertas.no_salieron` de `mssice-equipo`): el estatus
  que falló (con su fecha y el detalle que guardó el historial) o el envío programado de hoy que no quedó registrado, con enlace a
  Correo de estatus para enviarlo a mano. El jefe ve de quién es; la regla vive en el SQL del micro.
- El campo de la contraseña en Mi conexión se vacía al guardar y nunca se llena con lo guardado: el back no la devuelve.
- `guardarArchivo` (`shared/utils/descarga.utils.ts`) guarda un Blob con su nombre; lo usan el `.eml` de Correo y el `.xlsx` del avance.
- La letra va en `.portal` con respaldo `'Noto Sans', Arial, sans-serif` — **por qué:** si Google Fonts no carga, el navegador caía a una letra con remates.

## Deuda conocida

- El bundle inicial (≈890 kB) pasa el aviso de 800 kB; `crypto-js` no es ESM (viene del arquetipo).

## Lo que no se hace aquí

- No arma ni envía correos: lo hace `mssice-envios`. El portal muestra la vista previa, baja el `.eml` y pide el envío (desde el buzón de la persona o por el relay).
- No habla con TFS: lo hace `mssice-tfs` con la cuenta del Instituto de la persona o la de servicio. El portal solo manda la URL de la consulta y los archivos.
