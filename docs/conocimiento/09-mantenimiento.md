# SICE · Mantenimiento del proyecto

## Propósito
Empezar una semana limpia sin perder la configuración, y poder deshacer.

## Pantalla
Acciones dentro de `/proyectos/<pid>/avance`, `/proyectos/<pid>/importar` y `/mis-proyectos`: limpiar estatus,
eliminar datos de TFS, deshacer, duplicar, pausar y eliminar.

## API
Acciones `POST` en esas pantallas (campo de acción del formulario).

## Datos
`respaldos` (`proyecto_id`, `tipo`, `fecha`, `datos` en JSON) y una copia de las imágenes en `adjuntos/respaldos/<id>`.

## Reglas
- F-053: limpiar borra avance, actividades, casos y nota; conserva destinatarios, programación y TFS.
- F-054: deshacer restaura el último respaldo. **Se guardan los últimos 10 por proyecto** (código, `app.py`; resuelve DU-13).
- F-055: tras un envío real se quitan las tareas concluidas que no son recurrentes, si el proyecto lo pide.
- F-020: eliminar pide confirmación; duplicar crea una copia inactiva.

## Lo que salió bien
Toda limpieza deja respaldo: nadie pierde la captura de la semana por un clic.

## Retos
Eliminar un proyecto es borrado físico con cascada a sus tareas, casos e items de TFS: no hay baja lógica.

## Pendientes
Baja lógica en la migración a PostgreSQL (`docs/migracion/`).

## Relacionados
`06-estatus-semanal.md`, `05-datos-tfs.md`, `12-base-de-datos.md`.
