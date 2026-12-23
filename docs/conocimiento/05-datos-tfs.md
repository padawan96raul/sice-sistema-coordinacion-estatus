# SICE · Datos de TFS

## Propósito
Traer hallazgos, HU, tareas y casos de TFS, y las imágenes de sus dashboards, para el correo y el dashboard del proyecto.

## Pantalla
`/proyectos/<pid>/importar` (traer de TFS ahora, subir CSV o XLSX, pegar texto, pegar o subir la captura de la
consulta), `/proyectos/<pid>/imagen-tfs`, `/proyectos/<pid>/dashboard-tfs/<n>`.

## API
`GET/POST /proyectos/<pid>/importar` y las dos imágenes en `GET`. Conector `tfs_windows.py`: consultas
autenticadas con el usuario de Windows y captura de dashboards con Edge o Chrome sin ventana; `ocr.py`: OCR de Windows.

## Datos
`tfs_items` (`tipo` hallazgo | hu | tarea | caso, `tfs_id`, `titulo`, `estado`, `asignado`, `severidad`,
`prioridad`, `area`, `etiquetas`, `iteracion`, `url`); en `proyectos`: `tfs_consulta_url`, `tfs_dashboards`
(`Título | URL`), `tfs_imagen`, `tfs_ultima_sync`, `tfs_error`.

## Reglas
- F-034: el archivo necesita columna de título; el ID numérico se infiere.
- F-032: «La imagen pesa más de 8 MB.» · «La imagen debe ser PNG o JPG (por ejemplo, una captura de pantalla).»
- «Los archivos .xls (Excel 97-2003) no se pueden leer. Ábrelo en Excel…»
- «El proyecto no tiene URL de consulta ni de dashboards de TFS.»
- «La conexión con TFS usando tu usuario de Windows solo funciona en Windows.»
- «La URL de la consulta no trae el identificador de la consulta. Abre la consulta…»
- «TFS devolvió una página web en lugar de datos. Revisa la URL de la consulta.»
- RN-17: un hallazgo está cerrado si su estado está en `tfs_estados_cerrados`.
- RN-22: la demostración nunca consulta TFS.

## Lo que salió bien
Leer TFS con el usuario de Windows eliminó los tokens personales (PAT) que se guardaban hasta la versión 2.

## Retos
Sin red institucional no hay TFS: por eso existen la carga de archivos, el texto pegado y el OCR como caminos alternos.

## Pendientes
- DU-07: versión soportada de TFS/Azure DevOps Server.
- `tfs.py` conserva el parámetro del token, sin uso: la app nunca lo llena.

## Relacionados
`04-proyectos.md`, `07-correo-y-envio.md`, `09-mantenimiento.md`.
