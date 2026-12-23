# SICE · Configuración

## Propósito
Dejar listo, una vez, cómo sale el correo, a quién va la copia, dónde se publica para el jefe y de qué TFS se leen los datos.

## Pantalla
`/configuracion` (operativo), con secciones: envío de correos, mis datos de envío, copia a mi jefe, carpeta del
equipo y TFS. `/configuracion/prueba-dashboard.png` muestra la captura de prueba. El jefe configura la carpeta en `/equipo/carpeta`.

## API
`GET/POST /configuracion` (el campo `_seccion` dice qué parte se guarda). `GET/POST /equipo/carpeta` (jefe).

## Datos
Tabla `config` (clave-valor): `outlook_modo` (enviar | borrador), `modo_prueba` (1 por omisión), `copia_jefe`,
`equipo_carpeta`, `tfs_url`, `tfs_api`, `tfs_verificar_ssl`, `tfs_estados_cerrados`, `tfs_sync_minutos`,
`resumen_activo`, `resumen_para`, `resumen_dias`, `resumen_hora`. Remitente en `usuarios` (nombre, correo, firma).

## Reglas
- F-047: el modo prueba viene activado; el correo se guarda como `.eml` en `salida/` y no se envía.
- F-071: probar Outlook no envía nada.
- «Configuración guardada.»
- «Aviso: no encuentro la carpeta «{ruta}» en este equipo. Revisa la ruta o que OneDrive la tenga sincronizada.»
- RN-21: no se guardan contraseñas SMTP ni tokens; desde la 4.13 sus columnas y las claves `smtp_*` se eliminan.

## Lo que salió bien
Sin credenciales: Outlook usa la sesión de Windows y TFS el usuario de Windows.

## Retos
El sistema enviaba por SMTP hasta la versión 2. El README del código lo describía hasta la 4.12 (DU-04, corregido en la 4.13).

## Pendientes
- DU-06: compatibilidad con el «nuevo Outlook», que no tiene COM. Decide: dueño técnico `[POR DEFINIR]`.
- DU-07: versión de TFS/Azure DevOps Server soportada.

## Relacionados
`07-correo-y-envio.md`, `05-datos-tfs.md`, `08-equipo-jefe.md`.
