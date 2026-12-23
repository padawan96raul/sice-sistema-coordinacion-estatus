# SICE · Proyectos, agenda y equipo del proyecto

## Propósito
Registrar cada proyecto con sus destinatarios, su programación de envío, su daily, su equipo y su TFS.

## Pantalla
`/mis-proyectos` (tarjetas con avance, equipo, último y próximo envío), `/proyectos/nuevo`,
`/proyectos/<pid>/editar`, `/agenda`. El operativo ve los proyectos donde es líder o integrante.

## API
`GET /mis-proyectos`; `GET/POST /proyectos/nuevo` y `/proyectos/<pid>/editar`; `GET/POST /agenda`.

## Datos
`proyectos` (44 columnas: destinatarios, asunto, textos, `dias_envio` = 3 (jueves) y `hora_envio` = 18:00
por omisión, `dias_daily`, `horario`, `activo`, configuración de TFS e importación, `avance_json`),
`integrantes` (`lider`, `copia`), `agenda` (correo único sin distinguir mayúsculas).

## Reglas
- «El nombre del proyecto y al menos un destinatario son obligatorios.»
- «Primero registra un usuario (remitente).» · «Proyecto guardado.»
- F-013: horario de la daily en una lista de 15 min (7:00 a 20:45), con fin mayor que inicio.
- F-014: la daily se sugiere leyendo 14 días del calendario de Outlook, solo lectura.
- F-017: si al crear o cambiar ya pasó la hora de hoy, el primer envío es la siguiente fecha.
- RN-13: el líder envía; los integrantes van en copia; el líder nunca va en copia. Si quien captura no es el líder, queda como integrante.
- F-083: una persona de la agenda solo se quita si no está en ningún proyecto.

## Lo que salió bien
La agenda (v4.12) evita capturar correos a mano en cada proyecto y propaga el cambio de nombre a los integrantes.

## Retos
`proyectos` acumula 44 columnas de varias versiones; la configuración de TFS y de importación vive en la misma tabla.

## Pendientes
Separar la configuración de TFS de `proyectos` (ver `docs/migracion/`).

## Relacionados
`06-estatus-semanal.md`, `05-datos-tfs.md`, `12-base-de-datos.md`.
