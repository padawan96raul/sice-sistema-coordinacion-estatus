---
name: importar-datos-tfs
description: "[propuesto] Normaliza un export de TFS/Azure DevOps (CSV, XLSX o texto copiado) al modelo del sistema y revisa columnas faltantes. Úsala antes de cargar hallazgos, HU, tareas o casos."
---
# Importar datos de TFS

Estado: **[propuesto]**.

1. Ejecuta `python 05_HERRAMIENTAS/normalizar_tfs.py ARCHIVO [--texto] --url-base URL_COLECCION --proyecto PROYECTO`.
2. Revisa `resumen.columnas`. Si falta `asignado` (Assigned To), avisa: el dashboard no podrá mostrar responsables.
3. Si hay error «No encontré una columna de título», pide la fila de encabezados.
4. Indica el tipo correcto al cargar: hallazgo, hu, tarea o caso.
5. Carga en «Datos de TFS → Opción 2» del proyecto.

Sinónimos de columnas: `02_FORMATOS_JSON/LEEME.md`. Hallazgo cerrado = estado en la lista de Configuración (RN-17).
Límites: no accedas a TFS sin autorización; solo archivos entregados por el operativo.
