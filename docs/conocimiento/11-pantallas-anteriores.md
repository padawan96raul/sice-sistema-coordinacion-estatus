# SICE · Pantallas anteriores

## Propósito
Pantallas de versiones previas que siguen activas por URL para quien las usa.

## Pantalla
`/proyectos` (panel por remitente), `/dashboard` (KPIs globales, primeros 60 hallazgos abiertos), `/rapido`
(actualización rápida de todos los proyectos), `/frases`, `/usuarios/nuevo` y `/usuarios/<uid>/editar`.

## API
`GET` y, en `/rapido`, `/frases` y `/usuarios/*`, también `POST`.

## Datos
`proyectos`, `tareas`, `frases` (`tipo` tarea | observación | nota), `usuarios`.

## Reglas
- «Cambios guardados.» · «Frases guardadas.» · «Usuario guardado.» · «Captura nombre y un correo válido.»
- F-103: una tarea nueva en la actualización rápida entra «En proceso».
- F-105: dar de baja un remitente elimina sus proyectos.

## Lo que salió bien
No se rompieron los accesos directos de quien ya los usaba.

## Retos
Conviven con las pantallas por rol de la 4.0 y duplican funciones.

## Pendientes
Decidir cuáles se retiran. Decide: dueño funcional `[POR DEFINIR]`.

## Relacionados
`04-proyectos.md`, `06-estatus-semanal.md`.
