# 02 · Formatos de intercambio

Todos los ejemplos son **ficticios** (datos de la demostración: nombres con «(demo)» y dominio `ejemplo.mx`). Se generaron ejecutando el código del paquete; no son copias de datos reales.

| Formato | Lee / produce | Función | Ejemplo | Esquema |
|---|---|---|---|---|
| Estado del operativo (`estado.json`) | Produce (operativo) / lee (jefe) | F-085, F-060 | ejemplos/estado_operativo.ejemplo.json | esquemas/estado_operativo.schema.json |
| Carpeta del equipo (estructura y nombres) | Produce / lee | F-085, F-066 | ejemplos/carpeta_equipo.ejemplo.txt | — (texto) |
| Avance del proyecto (`avance_json`) | Produce / lee | F-021…F-029 | ejemplos/avance_proyecto.ejemplo.json | esquemas/avance_proyecto.schema.json |
| Formato Excel de ejecución del sistema | Produce / lee | F-027, F-028 | ejemplos/formato_ejecucion_cp.ejemplo.xlsx | Criterios en la hoja «Criterios de aceptación» |
| Formato SGMP Diseño y Ejecución | Lee | F-028 | ejemplos/sgmp_diseno_ejecucion.ejemplo.xlsx | Reglas en 03_FORMATOS_DOCUMENTOS |
| Resultado de leer SGMP | Interno | F-028 | ejemplos/sgmp_resultado_lectura.ejemplo.json | esquemas/sgmp_resultado_lectura.schema.json |
| Export de TFS (CSV/XLSX/pegado) | Lee | F-034, F-035 | ejemplos/tfs_hallazgos.ejemplo.csv | Columnas por sinónimo (abajo) |
| Items de TFS normalizados | Interno | F-034 | ejemplos/tfs_items_normalizados.ejemplo.json | esquemas/tfs_items_normalizados.schema.json |
| Correo de estatus (HTML) | Produce | F-040 | ejemplos/correo_estatus.ejemplo.html | Plantilla `templates/correo.html` |
| Correo de estatus (.eml) | Produce | F-044, F-047 | ejemplos/correo_estatus.ejemplo.eml | RFC 5322 + MIME, `X-Unsent: 1` |
| Resumen del equipo (HTML) | Produce | F-067, F-068 | ejemplos/resumen_equipo.ejemplo.html | Plantilla `templates/correo_equipo.html` |
| Reuniones de la daily | Lee (Outlook) | F-014 | ejemplos/outlook_dailys.ejemplo.json | esquemas/outlook_dailys.schema.json |
| Pasos de la guía | Produce | F-093 | ejemplos/guia_pasos.ejemplo.json | esquemas/guia_pasos.schema.json |
| Evaluación de funciones (CSV) | Produce | F-095 | ejemplos/evaluacion_sistema.ejemplo.csv | Columnas: Fecha, Cuenta, Pantalla, Opinión, Comentario (UTF-8 con BOM) |
| Respaldo al limpiar | Produce / lee | F-053, F-054 | ejemplos/respaldo_limpieza.ejemplo.json | esquemas/respaldo_limpieza.schema.json |
| Base de datos SQLite | Persistencia | Todas | — | esquema_bd.sql |
| Marcadores y convenciones | Lenguaje de texto | F-041 | marcadores.md | — |

## Columnas reconocidas del export de TFS (importacion.SINONIMOS)

| Campo | Encabezados aceptados (sin acentos ni mayúsculas) |
|---|---|
| tfs_id | id, work item id, id de elemento de trabajo, identificador, folio, no, num, numero, #, id hallazgo, id caso, id cp |
| titulo (obligatorio) | title, titulo, nombre, descripcion, hallazgo, resumen, summary, nombre del caso, caso de prueba |
| estado | state, estado, estatus, status, estado actual |
| severidad | severity, severidad, criticidad, impacto, gravedad |
| prioridad | priority, prioridad |
| asignado | assigned to, asignado a, asignado, responsable, owner, desarrollador, atiende |
| tipo | work item type, tipo de elemento de trabajo, tipo, type, tipo de hallazgo |
| area | area path, ruta de area, area, modulo, funcionalidad, hu, historia de usuario, cu, componente, submodulo |
| etiquetas | tags, etiquetas, etiqueta |
| iteracion | iteration path, ruta de iteracion, iteracion, iteration, sprint, fase |
| creado | created date, fecha de creacion, fecha de registro, fecha de alta, fecha de deteccion, fecha |
| modificado | changed date, fecha de cambio, fecha de modificacion, fecha de actualizacion, fecha de cierre |

Si no hay columna de ID, se toma una columna 100 % numérica y sin repetidos. Fechas: ISO, `dd/mm/aaaa hh:mm [a.m./p.m.]` o número de serie de Excel.

## Validación

- Cada `*.ejemplo.json` valida contra su esquema (`05_HERRAMIENTAS/validar_paquete.py`).
- Los .xlsx de ejemplo se aceptan con `05_HERRAMIENTAS/validar_formato_excel.py`.
