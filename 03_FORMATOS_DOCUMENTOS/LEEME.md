# 03 · Documentos, plantillas y criterios de revisión

| ID | Documento | Uso en el proceso | Plantilla | Criterios de revisión |
|---|---|---|---|---|
| DOC-01 | Correo de estatus semanal | PR-07, PR-08 (entregable al PM) | plantillas/plantilla_correo_estatus.jinja.html (y .txt) | Sección «Criterios DOC-01» |
| DOC-02 | Formato Excel de ejecución de casos de prueba | PR-06 (entrada) | plantillas/formato_ejecucion_cp_PLANTILLA.xlsx | Sección «Criterios DOC-02» (también dentro del libro) |
| DOC-03 | SGMP_PC_DA_DisEjePbaQA · Diseño y Ejecución de Pruebas | PR-06 (entrada institucional) | **No incluida**: el único archivo disponible contiene datos de un proyecto. Ejemplo ficticio de estructura en 02_FORMATOS_JSON/ejemplos/sgmp_diseno_ejecucion.ejemplo.xlsx | Sección «Criterios DOC-03» |
| DOC-04 | Resumen de avance del equipo | PR-10 (entregable al jefe) | plantillas/plantilla_resumen_equipo.jinja.html | Sección «Criterios DOC-04» |
| DOC-05 | SGMP_PC_F05 | Mencionado como estándar posible | **No incluida** [por definir] | [por definir] |
| DOC-06 | Evaluación de funciones (CSV) | PR-12 | Generada por el sistema | Columnas fijas (ver 02) |
| DOC-07 | Tema visual IMSS (Cartillas) | Todas las pantallas | tema-imss/tema.css y tema-imss/componentes.css (originales) | tema-imss/LEEME.md |

Las plantillas `.jinja` son las del código (Jinja2). Se renderizan con `app.py`; no se llenan a mano.

## Criterios DOC-01 · Correo de estatus

| # | Criterio | Fuente |
|---|---|---|
| 1 | Saludo con nombre del destinatario y saludo según la hora. | correo.html / saludo_para |
| 2 | Introducción con el nombre del proyecto. | INTRO_DEFAULT |
| 3 | «Avance de Tareas»: tabla Descripción, Estado, Observaciones. | correo.html |
| 4 | Tabla de CP identificados/diseñados con totales, si hay casos. | correo.html |
| 5 | «Ejecución de casos de prueba» por HU con totales; % < 100 resaltado. | correo.html |
| 6 | «Resumen Diario de Actividades y Avance» con % Total a reportar (2 decimales). | correo.html |
| 7 | Anexo de TFS (hallazgos por asignación y estado, abiertos, imagen o dashboards) si está activo. | correo.html |
| 8 | Nota, enlaces numerados con «**» y recordatorio. | correo.html |
| 9 | Cierre y firma del remitente. | correo.html |
| 10 | Sin marcadores sin reemplazar (`{...}`). | rellenar |
| 11 | Para/CC correctos: líder envía; integrantes y jefe en copia. | cc_con_integrantes |
| 12 | Solo estilos en línea (Outlook); sin hojas de estilo externas. | Regla RN-23 |

## Criterios DOC-02 · Formato Excel del sistema

| Hoja | Columna | Obligatorio | Tipo | Criterio de aceptación | Ejemplo ficticio |
|---|---|---|---|---|---|
| Resumen por HU | HU / CU / Módulo / Funcionalidad | Sí | Texto | De 1 a 150 caracteres. No se puede repetir en otra fila. | Agendar cita (Sprint 2) |
| Resumen por HU | Total CP | Sí | Número entero | Mayor que 0. Es el total de casos de prueba de la HU. | 40 |
| Resumen por HU | Exitosos | Sí | Número entero | 0 o más. Exitosos + Fallidos no puede ser mayor que Total CP. | 30 |
| Resumen por HU | Fallidos | Sí | Número entero | 0 o más. Exitosos + Fallidos no puede ser mayor que Total CP. | 4 |
| Resumen por HU | Pendientes | No | Número entero | Si se deja vacío se calcula como Total − Exitosos − Fallidos. Si se captura, Exitosos + Fallidos + Pendientes debe ser igual a Total CP. | 6 |
| Resumen por HU | % Ejecución | — | Fórmula | Se calcula sola: (Exitosos + Fallidos) ÷ Total CP. No se captura. | 85% |
| Resumen por HU | Observaciones | No | Texto | Hasta 500 caracteres. | Issues abiertos |
| Casos de prueba | ID del caso | Sí | Texto | Único en toda la hoja. | CP-001 |
| Casos de prueba | HU / CU / Módulo / Funcionalidad | Sí | Texto | A qué HU pertenece el caso. Los casos con el mismo nombre se suman en una fila del resumen. | Agendar cita |
| Casos de prueba | Nombre del caso de prueba | Sí | Texto | De 1 a 200 caracteres. | Agendar cita en horario matutino |
| Casos de prueba | Criterio de aceptación | Sí | Texto | Qué debe pasar para que el caso se considere aprobado. | La cita se guarda y se envía la confirmación al correo |
| Casos de prueba | Resultado | Sí | Lista | Uno de: Exitoso, Fallido, Pendiente, No aplica. «No aplica» no cuenta en el total. | Exitoso |
| Casos de prueba | Observaciones | No | Texto | Hasta 500 caracteres. | Falla en el mensaje |

Reglas generales:


1. También puedes cargar directamente el formato institucional «SGMP_PC_DA_DisEjePbaQA» (Diseño y Ejecución de Pruebas): ver las reglas de la sección «Formato SGMP».
2. Llena la hoja «Resumen por HU» o la hoja «Casos de prueba» (si llenas las dos, manda «Casos de prueba»).
3. No cambies los nombres de las hojas ni de los encabezados (fila 3).
4. Empieza a capturar en la fila 4; las filas vacías se ignoran.
5. Si alguna fila no cumple los criterios, el archivo completo se rechaza y el sistema te dice qué fila y qué columna corregir; no se guarda nada a medias.
6. Al cargarlo, la tabla «Ejecución de casos de prueba» del estatus se reemplaza con lo del archivo.
7. Guarda el archivo como .xlsx (Libro de Excel).

## Criterios DOC-03 · SGMP Diseño y Ejecución (lectura del sistema)

| Hoja | Columna | Obligatorio | Tipo | Criterio de aceptación | Ejemplo ficticio |
|---|---|---|---|---|---|
| Formato SGMP (Diseño y Ejecución) | Caso de prueba | Sí | Texto | Empieza con el ID del caso (CP001-…, CP 12 –…). La celda puede estar combinada en varias filas (una por paso); el caso termina donde empieza el siguiente. Un ID sin descripción ni estatus (ej. «CP033-») cuenta como CP identificado por diseñar: no entra en la ejecución pero baja el % de Diseño. | CP001-Verificar que permita visualizar la solicitud |
| Formato SGMP (Diseño y Ejecución) | Estatus | Sí | Lista | Uno de: Exitoso, Fallido, Pendiente, No aplica (sin importar mayúsculas, acentos o punto final). Vacío o «[Selecciona]» cuenta como Pendiente. Si el caso tiene estatus por paso: algún Fallido → Fallido; si no, algún Pendiente → Pendiente; si todos son No aplica → No aplica; si no, Exitoso. «No aplica» no cuenta en el Total CP. | Exitoso |
| Formato SGMP (Diseño y Ejecución) | Observaciones | No | Texto | Si contiene la HU (HU001, HU 10, HU010 BIS) el caso se agrupa en esa HU; si no, va a «Sin HU». | HU001 |
| Formato SGMP (Diseño y Ejecución) | Encabezados | Sí | Texto | En las primeras 15 filas de la hoja debe estar la fila con «Caso de prueba» y «Estatus». Se leen todas las hojas que la tengan (por ejemplo, una por ciclo); las demás se ignoran. | — |
1. También puedes cargar directamente el formato institucional «SGMP_PC_DA_DisEjePbaQA» (Diseño y Ejecución de Pruebas): ver las reglas de la sección «Formato SGMP».

Reglas derivadas: RN-06, RN-07, RN-08, RN-09, RN-10 del MD maestro. El sistema lee además «Sprint/Ciclo» (fila sobre su valor) para nombrar el ciclo.

## Criterios DOC-04 · Resumen del equipo

| # | Criterio |
|---|---|
| 1 | KPIs: operativos, proyectos activos, incidencias abiertas, correos de la semana. |
| 2 | Tabla por proyecto activo: operativo, proyecto, sprint, Análisis, Diseño, Ejecución, Total, incidencias abiertas, último estatus. |
| 3 | Alertas: correos enviados sin actualizar y próximos que saldrán igual. |
| 4 | Operativos sin publicar en más de un día. |
