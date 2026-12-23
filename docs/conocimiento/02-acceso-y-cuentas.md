# SICE · Acceso y cuentas

## Propósito
Que cada persona entre con su cuenta y vea solo lo de su rol: el operativo sus proyectos; el jefe al equipo.

## Pantalla
`/login`, `/primera-cuenta` (solo si no hay cuentas), `/registro`, `/recuperar`, `/restablecer/<token>`,
`/mi-cuenta`, `/cuentas` (solo jefe), `/logout`.

## API
`GET/POST` en cada ruta anterior. El control de acceso está en `exigir_sesion` (`before_request`): los
endpoints que empiezan con `equipo_`, `cuentas_` o `resumen_` son solo del jefe (`SOLO_JEFE_PREFIJOS`).
Todos los formularios llevan token CSRF.

## Datos
`cuentas` (usuario único sin distinguir mayúsculas, `hash` de la contraseña, `rol`, `activo`, `pendiente`,
`intentos`, `bloqueado_hasta`, `cambiar_clave`, `usuario_id` → remitente) y `restablecimientos`
(`token_hash`, `expira`, `usado`).

## Reglas
- RN-18: contraseña de 8 o más, con letras y números, distinta del usuario; 5 intentos fallidos bloquean 5 min.
  «Cuenta bloqueada temporalmente por intentos fallidos. Intenta después de {hora}.»
- «Usuario o contraseña incorrectos.» (mismo mensaje exista o no el usuario).
- RN-19: debe quedar un jefe activo. Un jefe nuevo queda pendiente si ya hay uno:
  «Tu cuenta de jefe de área está pendiente de aprobación. Pide a un jefe de área del sistema que la apruebe en «Cuentas».»
- F-005 y F-006: enlace de recuperación de un solo uso, válido 30 min, guardado como hash.
- «La contraseña actual no es correcta.» · «Las contraseñas nuevas no coinciden.» ·
  «Contraseña actualizada. Te enviamos un correo de confirmación.»
- Alta por el jefe: «Cuenta «{usuario}» creada. Entrega la contraseña temporal a la persona; el sistema le pedirá cambiarla al entrar.»

## Lo que salió bien
Hash de contraseñas con werkzeug, comparación de CSRF en tiempo constante y el mismo tiempo de respuesta
cuando el usuario no existe.

## Retos
El rol se decide por prefijo del nombre del endpoint: una ruta nueva del jefe con otro nombre queda abierta
al operativo. Lo cubre `01_acceso.robot` («El operativo no puede abrir pantallas del jefe»).

## Pendientes
Ninguno abierto.

## Relacionados
`08-equipo-jefe.md`, `12-base-de-datos.md`.
