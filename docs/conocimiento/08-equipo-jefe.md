# SICE · Equipo del jefe de área

## Propósito
Que el jefe vea a todo su equipo sin entrar a la PC de nadie: avance, incidencias, correos enviados, atrasos y un resumen automático.

## Pantalla
`/equipo` (operativos y proyectos), `/equipo/operativo/<clave>`, `/equipo/operativo/<clave>/proyecto/<pid>`,
`/equipo/dashboard`, `/equipo/incidencias`, `/equipo/correos` (visor de copias), `/equipo/resumen`,
`/equipo/carpeta`. Solo rol `jefe`.

## API
Las rutas anteriores en `GET` (la carpeta también en `POST`), más `/equipo/correo/<clave>/<archivo>` y
`/equipo/img/<clave>/<archivo>` para leer copias e imágenes publicadas.

## Datos
Sin tablas propias: lee la **carpeta compartida del equipo**. Cada operativo publica ahí su `estado.json`,
copias `.html` de sus correos e imágenes (`equipo.py`), al enviar, al guardar y cada 10 min, solo si cambió la huella (F-085).

## Reglas
- RN-16: un operativo está «sin publicar» si su estado tiene más de 26 h (`equipo.py:244`).
- F-061: alertas de correos enviados sin cambios y de próximos envíos que saldrían igual, en una ventana de 48 h.
- F-068: el resumen automático va a «Para»; si está vacío, al correo de la cuenta.
  «Escribe a quién se envía el resumen (Configuración → Resumen automático).»
  «La carpeta del equipo no tiene publicaciones todavía; no hay nada que resumir.»
- F-066: correos del equipo en solo lectura.

## Lo que salió bien
La carpeta compartida dio una vista de equipo sin servidor central ni base compartida.

## Retos
Depende de que OneDrive o la red sincronicen: un estado viejo puede ser falta de sincronización y no un operativo atrasado.

## Pendientes
- DU-11: la versión HTML muestra el estatus de actualización por colores en «Correos del equipo» y Flask no. Decide: dueño funcional.
- DU-08: retención de copias de correos en la carpeta.

## Relacionados
`07-correo-y-envio.md`, `02-acceso-y-cuentas.md`. Skill `qa-alertas-equipo` (`imss-qa`) usa `05_HERRAMIENTAS/alertas_equipo.py`.
