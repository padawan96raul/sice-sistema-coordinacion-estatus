# Sistema de Coordinación de Estatus · MD maestro

**Conteos:** 13 procesos · 93 funciones · 5 agentes · 4 skills · 12 herramientas · 7 conectores · 6 servicios · 11 interfaces · 15 dudas

Versión del aplicativo: **4.12** (`app.py`, `VERSION = "4.12"`).
Fuentes: código en `06_CODIGO/estatus-correos` (app.py, equipo.py, formato_excel.py, importacion.py, outlook.py, tfs*.py, ocr.py, demo.py, plantillas Jinja), README.md del código y pruebas automatizadas.
Convención: [inferido] = deducido del código, no escrito en un documento. [por definir] = falta en las fuentes; ver sección 9.

## 1. Propósito

- Genera y envía cada semana el correo de estatus de cada proyecto de pruebas QA con el formato institucional.
- Calcula el avance (análisis, diseño, ejecución) y lo anexa con datos de TFS.
- Consolida el avance de todos los operativos para el jefe de área.
- Sirve a: analistas de pruebas QA (operativos), jefe de área y destinatarios del estatus (PM / líder de proyecto).

## 2. Actores y roles

| ID | Actor | Rol en el sistema | Qué hace |
|---|---|---|---|
| AC-01 | Operativo (analista QA) | `operativo` | Registra proyectos, captura el estatus, carga datos de TFS, envía el correo. |
| AC-02 | Líder del proyecto | `operativo` marcado como líder | Envía el correo del proyecto. Los demás integrantes van en copia. |
| AC-03 | Integrante del proyecto | `operativo` | Recibe el correo en copia. Ve el proyecto en «Mis proyectos». |
| AC-04 | Jefe de área | `jefe` | Ve equipo, dashboard, correos y alertas. Administra cuentas. Recibe el resumen. |
| AC-05 | Destinatario (PM / líder técnico) | Sin cuenta | Recibe el correo de estatus (Para). |
| AC-06 | TI / instalador | Sin cuenta [inferido] | Instala Python y arranca el sistema en cada PC. |
| AC-07 | Programador interno | Proceso del sistema | Revisa cada 30 s si toca enviar un correo o el resumen. |

## 3. Proceso

| ID | Paso | Quién | Entrada | Salida | Condición para continuar | Funciones |
|---|---|---|---|---|---|---|
| PR-01 | Instalar y arrancar | AC-06 / AC-01 | Código, Python 3.10+ | Sistema en 127.0.0.1:5000 | Pruebas de humo sin error | F-090, F-091, F-092 |
| PR-02 | Crear cuentas | AC-04 / AC-01 | Nombre, correo, usuario, contraseña | Cuenta activa o pendiente | Cuenta activa | F-001…F-010 |
| PR-03 | Configurar envío y equipo | AC-01 / AC-04 | Modo Outlook, copia al jefe, carpeta del equipo, URL de TFS, datos del remitente | Configuración guardada | Prueba de Outlook correcta [inferido] | F-070…F-076 |
| PR-04 | Registrar proyecto | AC-01 | Nombre, daily, líder, integrantes, Para/CC, días y hora, TFS, textos | Proyecto activo | Nombre y al menos un destinatario | F-011…F-020, F-080…F-083 |
| PR-05 | Cargar datos de TFS | AC-01 | Dashboards, consulta, captura, CSV/XLSX o texto pegado | Hallazgos, HU, tareas, casos; imágenes | Columna de título reconocida | F-030…F-039 |
| PR-06 | Capturar estatus semanal | AC-01 | Avance, actividades, ejecución (manual, pegado, Excel del sistema o SGMP), nota, enlaces | Avance guardado (`avance_json`) | Archivo cumple criterios (si se cargó Excel) | F-021…F-029 |
| PR-07 | Revisar el correo | AC-01 | Proyecto | Vista previa, prueba a mí, .eml | El operativo aprueba el contenido | F-040…F-044 |
| PR-08 | Enviar y registrar | AC-01 / AC-07 | Correo armado | Correo por Outlook, historial, semana, copia publicada | Envío sin error; si error, queda en historial | F-045…F-052, F-085 |
| PR-09 | Consolidar y supervisar | AC-04 | `estado.json` de cada operativo | Vistas Equipo, Dashboard, Correos; alertas | Estatus publicado en menos de 26 h | F-060…F-066 |
| PR-10 | Resumen del equipo | AC-04 / AC-07 | Estados de todos | Correo resumen | Días y hora programados | F-067, F-068 |
| PR-11 | Mantener datos | AC-01 | Proyecto | Limpieza con respaldo, deshacer, duplicar, eliminar | Confirmación del usuario | F-053…F-057 |
| PR-12 | Guía, demostración y evaluación | Todos | Pasos de la guía | Evaluación CSV | — | F-093…F-098 |
| PR-13 | Pantallas anteriores (vigentes) | AC-01 | — | Panel, dashboard global, actualización rápida, frases, remitentes | — | F-100…F-105 |

## 4. Funcionalidad

### 4.1 Acceso y cuentas

| ID | Función | Qué hace | Entrada | Salida | Reglas o límites |
|---|---|---|---|---|---|
| F-001 | Primera cuenta | Crea la primera cuenta cuando no hay ninguna | Nombre, correo, usuario, rol, contraseña ×2 | Sesión iniciada | Solo existe sin cuentas. Rol por defecto jefe. |
| F-002 | Iniciar sesión | Valida usuario y contraseña | Usuario, contraseña | Sesión; inicio según rol | 5 intentos fallidos bloquean 5 min. |
| F-003 | Crear cuenta (registro) | Alta desde el inicio de sesión | Tipo (operativo/jefe), nombre, correo, usuario, contraseña ×2 | Cuenta activa o pendiente | Jefe queda pendiente si ya hay un jefe activo. |
| F-004 | Validar cuenta | Revisa datos al crear | Usuario, correo, contraseña | Error o alta | Usuario `[a-z0-9._-]{3,40}`; correo válido; contraseña 8+, letras y números, distinta del usuario; usuario único. |
| F-005 | Recuperar contraseña | Envía enlace por correo | Usuario o correo | Enlace de un solo uso | Vale 30 min. Mismo mensaje si no existe. |
| F-006 | Restablecer contraseña | Fija una nueva con el enlace | Token, contraseña ×2 | Contraseña cambiada | Token guardado como hash. |
| F-007 | Mi cuenta | Cambia la contraseña propia | Actual, nueva ×2 | Contraseña cambiada | Contraseña temporal obliga a cambiarla. |
| F-008 | Cuentas (lista y alta) | Jefe ve y crea cuentas | Nombre, correo, usuario, rol, contraseña temporal | Cuenta con cambio obligatorio | Solo jefe. |
| F-009 | Acciones de cuenta | Rol, aprobar/activar/desactivar, restablecer, desbloquear | Cuenta, acción | Cuenta actualizada | No desactivar la propia ni el último jefe; debe quedar un jefe activo. |
| F-010 | Cerrar sesión | Termina la sesión | — | Pantalla de acceso | Formularios con token CSRF. |

### 4.2 Proyectos (operativo)

| ID | Función | Qué hace | Entrada | Salida | Reglas o límites |
|---|---|---|---|---|---|
| F-011 | Mis proyectos | Tarjetas con avance, equipo, estado del último envío y próximo envío | Cuenta | Lista | Muestra proyectos donde es líder o integrante. |
| F-012 | Nuevo proyecto | Alta con datos fijos | Formulario | Proyecto | Nombre y ≥1 destinatario obligatorios. Día por defecto: jueves, 18:00. |
| F-013 | Horario de dailys | Lista de 15 min (7:00–20:45) o texto libre; días L–V | Inicio, fin, días | `horario`, `dias_daily` | Fin > inicio. Texto «De lunes a viernes · Horario de …». |
| F-014 | Buscar daily en Teams/Outlook | Lee reuniones del calendario (14 días) y sugiere la daily | Nombre del proyecto | Reuniones ordenadas | Solo lectura. Sugiere si el asunto parece daily y menciona el proyecto. |
| F-015 | Equipo del proyecto | Elige líder (envía) e integrantes (copia) de la agenda | Líder, integrantes | Tabla `integrantes` | Si el líder no es quien captura, el capturista queda como integrante. |
| F-016 | Destinatarios y asunto | Para, CC, nombre del destinatario, asunto | Texto | Proyecto | Asunto por defecto «Estatus del proyecto {proyecto} - Semana {semana}». |
| F-017 | Programación del envío | Días, hora, saludo, activo, limpiar concluidas | Formulario | Proyecto | Si hoy ya pasó la hora al crear/cambiar, el primer envío es la siguiente fecha. |
| F-018 | Configuración TFS del proyecto | Enlace, dashboards (`Título | URL`), consulta, sprint, patrones, agrupación de casos | Formulario | Proyecto | URL sin esquema recibe `http://`. |
| F-019 | Textos fijos | Introducción, encabezado de casos, cierre | Texto | Proyecto | Admite marcadores. |
| F-020 | Duplicar / eliminar / pausar | Copia (inactiva), borra o pausa el proyecto | Proyecto | Proyecto nuevo o eliminado | Eliminar pide confirmación. |

### 4.3 Estatus semanal

| ID | Función | Qué hace | Entrada | Salida | Reglas o límites |
|---|---|---|---|---|---|
| F-021 | Avance del estatus | Análisis, Diseño, Ejecución y Total a reportar | Porcentajes | `avance_json.resumen` | Total = Σ(avance×peso)/Σpeso; pesos 10/30/60; si Σpeso=0, promedio simple. |
| F-022 | Diseño automático | Calcula Diseño desde la ejecución | Total CP, CP identificados | % Diseño | Diseño = min(100, TotalCP×100 / max(identificados, TotalCP)), 2 decimales. |
| F-023 | Actividades de la semana | Tabla descripción, estado, observaciones, recurrente | Filas | Tabla `tareas` | Estado en lista: Concluido, En proceso, Pendiente, Bloqueado, Cancelado. Sugerencias de frases. |
| F-024 | Ejecución de casos de prueba | Tabla por HU: Total, Exitosos, Fallidos, Pendientes, Obs. | Filas | `avance_json.ejecucion` | % fila = min(100, round((E+F)×100/T)). Pendientes vacío = max(0, T−E−F). Total: promedio de filas o CP global. |
| F-025 | Pegar desde Excel | Agrega filas pegadas (tabulador) | Texto | Filas | Ignora filas sin número en Total. |
| F-026 | Agregar HU de TFS | Crea filas con las HU cargadas | HU de TFS | Filas | No duplica nombres. |
| F-027 | Descargar formato Excel | Libro con criterios, Resumen por HU y Casos de prueba | Proyecto | .xlsx | 200 filas, validaciones de datos en Excel. |
| F-028 | Cargar Excel lleno | Lee formato del sistema o SGMP y reemplaza la tabla | .xlsx/.csv | Ejecución + identificados | Rechaza todo si una fila falla; reporta hoja, fila y columna. |
| F-029 | Nota y enlaces | Nota, enlaces de TFS y SharePoint, recordatorio | Texto, URL | `avance_json.enlaces` | Fila de SharePoint sin URL no se envía. |

### 4.4 Datos de TFS

| ID | Función | Qué hace | Entrada | Salida | Reglas o límites |
|---|---|---|---|---|---|
| F-030 | Traer de TFS ahora | Captura dashboards y lee la consulta con el usuario de Windows | URLs del proyecto | Imágenes, hallazgos | Sin token. Requiere red institucional y Edge/Chrome. |
| F-031 | Sincronización programada | Relee la consulta cada N minutos y antes de cada envío | `tfs_sync_minutos`, `tfs_sync_antes` | Datos actualizados | 0 = solo antes de enviar. |
| F-032 | Imagen de la consulta | Pega o sube una captura; se anexa al correo | PNG/JPG | `tfs_imagen` | Máx. 8 MB. |
| F-033 | Leer hallazgos de la imagen (OCR) | Extrae hallazgos de la captura | Imagen | Hallazgos | OCR de Windows 10/11 vía PowerShell. |
| F-034 | Datos directos (CSV/XLSX/pegado) | Detecta columnas por nombre y normaliza | Archivo o texto, tipo | Items por tipo | Requiere columna de título. Infiere el ID numérico. |
| F-035 | Importar desde carpeta | Toma el archivo más reciente de cada tipo por patrón | Carpeta, patrones | Items | Solo archivos nuevos. |
| F-036 | Casos desde TFS | Agrupa casos por área, etiqueta o prefijo del título | Items tipo caso | Tabla `casos` | Estados de «diseñado» configurables. |
| F-037 | Tareas desde TFS | Crea actividades con origen TFS | Items tipo tarea | Tabla `tareas` | Estado traducido (estado_es). |
| F-038 | Eliminar datos de TFS | Borra items, imágenes y dashboards (opcional configuración) | Proyecto | Respaldo + limpieza | Se puede deshacer. |

### 4.5 Dashboard del proyecto

| ID | Función | Qué hace | Entrada | Salida | Reglas o límites |
|---|---|---|---|---|---|
| F-039 | Dashboard del proyecto | KPIs, avance, hallazgos por estado, responsable, categoría, abiertos, dashboards | Datos del proyecto | Gráficas SVG | Avance: HU cerradas; si no hay, CP diseñados; si no, tareas concluidas. |

### 4.6 Correo y envío

| ID | Función | Qué hace | Entrada | Salida | Reglas o límites |
|---|---|---|---|---|---|
| F-040 | Armar correo | Plantilla HTML con estilos en línea | Proyecto, métricas | HTML | Saludo auto: <12 Buenos días, <19 Buenas tardes, si no Buenas noches. |
| F-041 | Marcadores | Reemplaza `{marcador}` en textos | Textos | Texto final | Ver 02_FORMATOS_JSON/marcadores.md. |
| F-042 | Vista previa | Muestra De, Para, CC, asunto y cuerpo | Proyecto | Pantalla | CC = CC manual + integrantes en copia + copia al jefe, sin repetir ni incluir al líder. |
| F-043 | Enviarme una prueba | Envía solo al remitente | Proyecto | Historial «prueba a mí» | No cuenta como envío ni cambia la huella. |
| F-044 | Descargar .eml | Correo listo para abrir en Outlook | Proyecto | .eml | `X-Unsent: 1`. |
| F-045 | Enviar ahora | Envía a los destinatarios | Proyecto | Correo, historial | Cuenta como el envío del día. |
| F-046 | Envío por Outlook | Automatización COM vía PowerShell | Para, CC, asunto, HTML | Elementos enviados o Borradores | Requiere Outlook clásico abierto. |
| F-047 | Modo prueba | Genera el correo sin enviarlo | Configuración | .eml en `salida/` | Viene activado. |
| F-048 | Envío automático | Envía en el día y hora programados | Programación | Correo | Una vez por día programado; si la PC estaba apagada, envía al abrir ese día. |
| F-049 | Historial | Registra cada envío, origen y resultado | Envíos | Tabla `historial` | Incluye errores. Marca «Sin actualizar». |
| F-050 | Huella de estatus | Hash del avance, nota y actividades manuales | Proyecto | `huella_envio` | Igual a la del envío previo → `sin_cambios`. |
| F-051 | Aviso «sin actualizar» (operativo) | Avisa antes del envío si no cambió el estatus | Huella, próximo envío | Banner | Ventana de 48 h. |
| F-052 | Estatus semanal | Guarda métricas por semana | Envío | `estatus_semanal` | Una fila por proyecto y semana. |

### 4.7 Mantenimiento del proyecto

| ID | Función | Qué hace | Entrada | Salida | Reglas o límites |
|---|---|---|---|---|---|
| F-053 | Limpiar estatus | Borra avance, actividades, casos y nota | Proyecto | Respaldo | Conserva destinatarios, programación y TFS. |
| F-054 | Deshacer | Restaura el último respaldo | Respaldo | Datos previos | Hasta 10 respaldos por proyecto [inferido]. |
| F-055 | Limpiar concluidas | Tras un envío real, quita tareas concluidas no recurrentes | Opción del proyecto | Tareas | Solo envío real. |
| F-056 | Activar / pausar | Cambia `activo` | Proyecto | Proyecto | Pausado no se envía. |
| F-057 | Próximo envío | Calcula la siguiente fecha | Días, hora, último envío | Fecha | Busca en 8 días. |

### 4.8 Equipo (jefe de área)

| ID | Función | Qué hace | Entrada | Salida | Reglas o límites |
|---|---|---|---|---|---|
| F-060 | Equipo | Operativos y proyectos con avance, incidencias y estado de publicación | Carpeta del equipo | Pantalla | «Sin publicar» si el estado tiene más de 26 h. |
| F-061 | Alertas de actualización | Correos enviados sin cambios y próximos que saldrán igual | `envios.sin_cambios`, `sin_actualizar` | Panel y chips | Ventana de 48 h. |
| F-062 | Operativo | Proyectos de un operativo | Clave | Pantalla | — |
| F-063 | Proyecto (jefe) | Avance, actividades, incidencias, ejecución, correos, envíos | Clave, id | Pantalla | Responder abre `mailto:`. |
| F-064 | Dashboard general | KPIs, avance por operativo y sprint, incidencias con filtros | Estados | Pantalla | Filtros: operativo, proyecto, sprint, estado, criticidad, asignado. |
| F-065 | Dashboard de proyecto (jefe) | Gráficas de TFS de un proyecto | Estado | Pantalla | — |
| F-066 | Correos del equipo | Lista de copias de correos con visor | Carpeta del equipo | Pantalla | Solo lectura. En la versión HTML muestra además el estatus de actualización: verde actualizado, amarillo sin actualizar o por enviar, rojo con error. |
| F-067 | Ver resumen | Correo resumen del equipo | Estados | HTML | — |
| F-068 | Resumen automático | Envía el resumen al jefe | Días, hora, Para | Correo | Para vacío = correo de la cuenta. |

### 4.9 Agenda

| ID | Función | Qué hace | Entrada | Salida | Reglas o límites |
|---|---|---|---|---|---|
| F-080 | Agenda | Lista de personas para líder o integrante | — | Pantalla | Se llena con cuentas y operativos publicados. |
| F-081 | Agregar persona | Alta (pantalla o desde el proyecto) | Nombre, correo, puesto | Contacto | Correo único (sin mayúsculas). |
| F-082 | Editar nombre | Cambia nombre y lo propaga a integrantes | Nombre | Agenda e integrantes | — |
| F-083 | Quitar persona | Borra de la agenda | Contacto | — | Solo si no está en ningún proyecto. |

### 4.10 Configuración y publicación

| ID | Función | Qué hace | Entrada | Salida | Reglas o límites |
|---|---|---|---|---|---|
| F-070 | Envío de correos | Enviar o dejar en Borradores; modo prueba | Opciones | Config | — |
| F-071 | Probar Outlook | Verifica conexión con Outlook | — | Mensaje | No envía nada. |
| F-072 | Mis datos de envío | Nombre, correo y firma del remitente | Formulario | `usuarios` | Solo operativo. |
| F-073 | Copia a mi jefe | Correo del jefe en copia | Correo | Config | Solo operativo. |
| F-074 | Carpeta del equipo | Ruta compartida (OneDrive/SharePoint/red) | Ruta | Config | Vacía = trabajo individual. |
| F-075 | TFS (global) | URL de colección, minutos de lectura | Formulario | Config | Solo operativo. |
| F-076 | Probar acceso a TFS | Prueba una URL y captura el dashboard | URL | Mensaje e imagen | Usa el usuario de Windows. |
| F-085 | Publicar estatus | Escribe `estado.json`, copias de correo e imágenes | Datos locales | Carpeta del equipo | Al enviar, al guardar y cada 10 min. Solo si cambió (huella). |

### 4.11 Soporte, guía y demostración

| ID | Función | Qué hace | Entrada | Salida | Reglas o límites |
|---|---|---|---|---|---|
| F-090 | Arranque Windows | Crea `.venv`, instala Flask y arranca | iniciar.bat | Servidor | Abre el navegador. |
| F-091 | Arranque Mac/Linux | Igual con shell | iniciar.sh | Servidor | — |
| F-092 | Pruebas de humo | Verifica BD, correos, lector de TFS, programador y Outlook sin enviar ni modificar | `python app.py --humo [--outlook]` (módulo humo.py) | Reporte OK · avisos · fallas | — |
| F-093 | Guía por perfil | Recorrido paso a paso con resaltado | Pasos | Pantalla | Pasos distintos por rol. |
| F-094 | Evaluar función | Útil / Mejorar / Descartar + comentario | Opinión | `evaluaciones` | Comentario ≤1000 caracteres. |
| F-095 | Exportar evaluación | CSV con BOM | — | evaluacion_sistema.csv | — |
| F-096 | Borrar evaluación | Vacía la tabla | — | — | Pide confirmación. |
| F-097 | Demostración | Instancia aparte con datos ficticios (puerto 5001) | demo.bat o botón | Sistema demo | Nunca envía correos ni consulta TFS. |
| F-098 | Recorrido de los dos perfiles | 10 pasos que cambian de perfil y ejecutan acciones | Demo | — | Acciones: actualizar estatus, enviar correo, resumen. |

### 4.12 Pantallas anteriores (siguen disponibles por URL)

| ID | Función | Qué hace | Entrada | Salida | Reglas o límites |
|---|---|---|---|---|---|
| F-100 | Panel por remitente | Proyectos agrupados por usuario remitente | — | `/proyectos` | — |
| F-101 | Dashboard de estatus | KPIs globales, tarjetas con tendencias, hallazgos abiertos | Filtro usuario | `/dashboard` | Primeros 60 abiertos. |
| F-102 | Actualizar todo TFS | Lee carpetas de todos los proyectos activos | — | Mensajes | Solo proyectos con carpeta. |
| F-103 | Actualización rápida | Todos los proyectos activos en una pantalla | Estados, obs., CP, nota, enlaces | Guardado | Tarea nueva entra «En proceso». |
| F-104 | Frases rápidas | Textos frecuentes por tipo (tarea, observación, nota) | Una por línea | `frases` | `\n` = salto de línea. |
| F-105 | Usuarios remitentes | Alta, edición y baja de remitentes | Nombre, correo, firma | `usuarios` | Baja elimina sus proyectos. |

## 5. Agentes

Las fuentes no definen agentes. Los siguientes son [propuesto] para operar el aplicativo.

| ID | Agente | Objetivo | Cuándo | Entradas | Tareas | Salida | Límites | Aprueba |
|---|---|---|---|---|---|---|---|---|
| AG-01 | Reconstructor | Instalar o reconstruir el sistema | Nueva PC o versión | 06_CODIGO | Instalar, arrancar, correr pruebas y humo | Sistema funcionando y reporte | No toca `estatus.db` existente sin respaldo | TI / AC-06 |
| AG-02 | Capturista de estatus | Preparar el estatus semanal de un proyecto | Antes del día de envío | Excel SGMP o del sistema, export de TFS, notas del operativo | Validar formatos (SK-02, SK-03), cargar ejecución y TFS, revisar avance, armar vista previa | Estatus guardado y resumen de cambios | No envía correos; no inventa porcentajes | AC-01 (operativo) |
| AG-03 | Enviador | Enviar el correo aprobado | Tras aprobación | Vista previa aprobada | Enviar ahora o dejar en Borradores; revisar historial | Historial con resultado | Envío real solo con aprobación explícita por envío | AC-01 |
| AG-04 | Consolidador del jefe | Detectar atrasos y riesgos del equipo | Diario o antes del resumen | `estado.json` de la carpeta | Leer estados (SK-04), listar sin publicar, sin cambios, incidencias críticas | Reporte de alertas | Solo lectura de la carpeta | AC-04 |
| AG-05 | Verificador | Probar el aplicativo tras cambios | Cada cambio o versión | Código | Pruebas, humo, revisión de secretos | Reporte pasa/falla | No publica ni despliega | TI / AC-04 |

### 5B. Skills, herramientas, conectores y servicios

| ID | Tipo | Nombre | Uso | Ubicación |
|---|---|---|---|---|
| SK-01 | Skill [propuesto] | operar-sistema-estatus | Proceso PR-01…PR-13 para un agente | Absorbida por `qa-estatus-semanal` (plugin `imss-qa`) |
| SK-02 | Skill [propuesto] | validar-formato-ejecucion | Validar Excel del sistema o SGMP antes de cargar | Absorbida por `qa-estatus-semanal` (plugin `imss-qa`) |
| SK-03 | Skill [propuesto] | importar-datos-tfs | Normalizar export de TFS | Absorbida por `qa-estatus-semanal` (plugin `imss-qa`) |
| SK-04 | Skill [propuesto] | consolidar-equipo | Alertas desde `estado.json` | Equivale a `qa-alertas-equipo` (plugin `imss-qa`) |
| HR-01 | Herramienta | humo.py (`app.py --humo`) | Pruebas de humo | 06_CODIGO/estatus-correos |
| HR-02 | Herramienta | iniciar.bat / iniciar.sh | Arranque | 06_CODIGO/estatus-correos |
| HR-03 | Herramienta | demo.bat | Arranca la demostración | 06_CODIGO/estatus-correos |
| HR-04 | Herramienta | pruebas_humo.bat | Humo en Windows | 06_CODIGO/estatus-correos |
| HR-05 | Herramienta [propuesto] | validar_formato_excel.py | Valida un Excel con las reglas del sistema | 05_HERRAMIENTAS |
| HR-06 | Herramienta [propuesto] | normalizar_tfs.py | Convierte export de TFS a JSON normalizado | 05_HERRAMIENTAS |
| HR-07 | Herramienta [propuesto] | alertas_equipo.py | Lista alertas desde una carpeta del equipo | 05_HERRAMIENTAS |
| HR-08 | Herramienta [propuesto] | validar_paquete.py | Busca secretos y valida JSON del paquete | 05_HERRAMIENTAS |
| HR-09 | Herramienta | pruebas/test_v*.py | Pruebas de regresión por versión | 06_CODIGO/estatus-correos/pruebas |
| HR-10 | Herramienta (retirada en v4.13) | obsoletos/catalogo.py | Catálogo de componentes de la v2.6 sin uso; movido a `_to_delete/` para que una persona lo borre (DU-14) | _to_delete/obsoletos |
| HR-11 | Herramienta (pruebas) | pruebas-robot/pruebas (Robot Framework + Browser/Playwright) | 18 pruebas automáticas sobre la demostración: acceso, estatus, correo/.eml, historial, jefe, firma electrónica y notificaciones (estas dos solo HTML) | 06_CODIGO/pruebas-robot |
| HR-12 | Herramienta (RPA) | pruebas-robot/robot/actualizar_estatus.robot | Robot que actualiza el estatus semanal desde CSV/Excel y guarda, descarga .eml o envía; candado PERMITIR_ENVIO fuera de la demo | 06_CODIGO/pruebas-robot |
| HR-13 | Herramienta | crear_acceso_directo.bat | Crea en el Escritorio el acceso directo de SICE con su icono | 06_CODIGO/estatus-correos |
| HR-14 | Herramienta | generar_icono_sice.py | Genera el icono de SICE (sice.ico y PNG) | 05_HERRAMIENTAS |
| CN-01 | Conector | Outlook clásico (COM vía PowerShell) | Enviar, borradores, cuentas, calendario | outlook.py |
| CN-02 | Conector | TFS / Azure DevOps Server (autenticación de Windows) | Consultas y dashboards | tfs_windows.py |
| CN-03 | Conector | TFS / Azure DevOps (PAT, cliente heredado) | Consultas por API | tfs.py |
| CN-04 | Conector | OCR de Windows 10/11 | Leer hallazgos de una captura | ocr.py |
| CN-05 | Conector | Edge/Chrome sin ventana | Captura de dashboards | tfs_windows.py |
| CN-06 | Conector | Carpeta compartida (OneDrive/SharePoint/red) | Publicar y leer estados | equipo.py |
| CN-07 | Conector | Calendario de Teams vía Outlook | Buscar la daily | outlook.py (modo reuniones) |
| SV-01 | Servicio | Servidor Flask local 127.0.0.1:5000 | Aplicación web | app.py |
| SV-02 | Servicio | SQLite `estatus.db` | Persistencia | app.py (ESQUEMA) |
| SV-03 | Servicio | Programador (hilo, cada 30 s) | Envíos y resumen automáticos, sincronización | app.py |
| SV-04 | Servicio | Publicador (cada 10 min) | Publicar estado del equipo | app.py / equipo.py |
| SV-05 | Servicio | Instancia demo 127.0.0.1:5001 | Demostración | demo.py |
| SV-06 | Servicio | Versión HTML sin servidor (localStorage) | Demostración y uso sin instalación | 06_CODIGO/version-html/index.html |

No se encontraron servidores MCP asociados al aplicativo [por definir].

## 6. Reglas del negocio y restricciones

| ID | Regla |
|---|---|
| RN-01 | Total a reportar = Σ(avance × peso) / Σpeso. Pesos por defecto: Análisis 10, Diseño 30, Ejecución 60. |
| RN-02 | % ejecución por fila = min(100, round((Exitosos + Fallidos) × 100 / Total CP)). |
| RN-03 | Pendientes vacíos = max(0, Total − Exitosos − Fallidos). Si se capturan, E + F + P = Total. |
| RN-04 | % ejecución total: «promedio» de filas con total, o «cp» = Σ(E+F)/ΣTotal. |
| RN-05 | % Diseño = min(100, TotalCP × 100 / max(identificados, TotalCP)), 2 decimales. |
| RN-06 | «No aplica» no cuenta en el Total CP. |
| RN-07 | SGMP: por caso, algún Fallido → Fallido; si no, algún Pendiente o vacío → Pendiente; todos No aplica → No aplica; si no, Exitoso. |
| RN-08 | SGMP: un ID sin descripción ni estatus cuenta como CP identificado por diseñar. |
| RN-09 | SGMP: la HU sale de Observaciones (HU001, HU 10, HU010 BIS); sin HU → «Sin HU». |
| RN-10 | Un archivo con cualquier fila inválida se rechaza completo; no se guarda nada a medias. |
| RN-11 | Envío automático una vez por día programado, desde la hora configurada; un «Enviar ahora» ese día cuenta como el envío. |
| RN-12 | Si la PC estuvo apagada, se envía al abrir el sistema ese mismo día; si pasa el día, no. |
| RN-13 | El líder envía; los integrantes van en copia; el líder nunca va en copia. |
| RN-14 | La copia al jefe se agrega a CC sin duplicar. |
| RN-15 | Estatus «sin cambios»: huella igual a la del envío anterior. Aviso 48 h antes del envío. |
| RN-16 | Operativo «sin publicar»: estado con más de 26 h. |
| RN-17 | Hallazgo cerrado: su estado está en la lista de estados cerrados de Configuración. |
| RN-18 | Contraseña: 8+ caracteres, letras y números, distinta del usuario. 5 intentos fallidos = 5 min de bloqueo. |
| RN-19 | Debe existir al menos un jefe de área activo. |
| RN-20 | El servidor solo escucha en 127.0.0.1; cada operativo usa su propia PC y base de datos. |
| RN-21 | No se guardan contraseñas SMTP ni tokens de TFS. Desde la 4.13 las columnas `smtp_usuario`, `smtp_password` y `tfs_pat` se eliminan al migrar (con respaldo previo). |
| RN-22 | La demostración nunca envía correos ni consulta TFS. |
| RN-23 | Los estilos se aplican al sistema; el correo usa solo estilos en línea compatibles con Outlook. |
| RN-24 | El aspecto del sistema sigue el tema IMSS (Cartillas): `static/css/tema-imss.css`, cargado al final; no cambia estructura ni textos. |

## 7. Interfaces con otros procesos del ciclo de vida

| ID | Recibe | De quién | Formato | Entrega | A quién | Formato |
|---|---|---|---|---|---|---|
| IN-01 | Resultados de diseño y ejecución de pruebas | Proceso de diseño y ejecución de pruebas QA | SGMP_PC_DA_DisEjePbaQA (.xlsx) | Ejecución por HU y % diseño | Correo de estatus | Tabla HTML |
| IN-02 | Ejecución por HU | Operativo | Formato Excel del sistema (.xlsx/.csv) | Ejecución | Correo de estatus | Tabla HTML |
| IN-03 | Hallazgos, HU, tareas, casos | TFS / Azure DevOps | Consulta, CSV, XLSX, texto pegado | Anexo de hallazgos | Correo y dashboard | HTML, SVG |
| IN-04 | Dashboards del sprint | TFS | URL → PNG | Anexo | Correo | Imagen incrustada |
| IN-05 | Horario de la daily | Calendario de Teams/Outlook | Reunión | Texto de horario | Correo | Texto |
| IN-06 | — | — | — | Correo de estatus semanal | PM / líder técnico (AC-05) | Correo Outlook (HTML) |
| IN-07 | — | — | — | Estado del operativo | Jefe de área | `estado.json` + copias .html |
| IN-08 | — | — | — | Resumen del equipo | Jefe de área | Correo HTML |
| IN-09 | Documentación del proyecto | SharePoint | URL | Enlace en el correo | Destinatarios | Hipervínculo |
| IN-10 | Requisitos (EREQ) / plan de pruebas | Captura de requisitos | [por definir] | — | — | [por definir] |
| IN-11 | — | — | — | Evaluación de funciones | Responsable del sistema [por definir] | CSV |

## 8. Trazabilidad

| Eslabón | Dónde vive | Llave de enlace |
|---|---|---|
| Requisito / HU | TFS (items tipo `hu`) | ID de TFS; nombre HU### |
| Caso de prueba | SGMP (columna «Caso de prueba») o TFS (`caso`) | CP### |
| Caso → HU | SGMP «Observaciones» | HU### (RN-09) |
| Resultado | SGMP «Estatus» / formato del sistema «Resultado» | Exitoso, Fallido, Pendiente, No aplica |
| Ejecución por HU | `avance_json.ejecucion.filas` | Nombre HU; Obs. con CP fallidos/pendientes |
| Incidencia | TFS (items `hallazgo`) | ID de TFS con URL `_workitems/edit/<id>` |
| Entregable | Correo de estatus | Asunto con proyecto y semana; historial (id, fecha) |
| Corte semanal | `estatus_semanal` | Proyecto + lunes de la semana |
| Supervisión | `estado.json` y copias `correos/` | Clave del operativo + id del proyecto |

La relación directa requisito→regla→caso no existe en el sistema; depende de las fuentes externas [por definir].

## 9. Dudas y vacíos

| ID | Duda |
|---|---|
| DU-01 | La solicitud no detalló «Fuentes», «Proceso» ni «Estándares». Se usó el código y el README; proceso asumido: reporte de estatus de pruebas QA [inferido]. |
| DU-02 | Estándar SGMP_PC_F05: no se recibió el documento; no se sabe si aplica. |
| DU-03 | La plantilla oficial SGMP_PC_DA_DisEjePbaQA no se incluye (el archivo disponible trae datos de un proyecto). Su estructura se describe desde el lector del código. |
| DU-04 | **Resuelta en la 4.13:** el README ya no describe SMTP; el envío es solo por Outlook y las columnas SMTP se retiraron de la base (RN-21). |
| DU-05 | No hay plantilla oficial del correo de estatus fuera del código (`templates/correo.html`). |
| DU-06 | Compatibilidad con el «nuevo Outlook» (sin COM) [por definir]. |
| DU-07 | Versión exacta de TFS/Azure DevOps Server soportada [por definir]. |
| DU-08 | Retención de historial, respaldos y copias de correos [por definir]. |
| DU-09 | Quién recibe la evaluación de la guía y qué decide con ella [por definir]. |
| DU-10 | Interfaz con captura de requisitos (EREQ) y plan de pruebas [por definir]. |
| DU-11 | La versión HTML sin servidor (`06_CODIGO/version-html`) agrega en «Correos del equipo» el estatus de actualización por colores, que no existe en el sistema Flask: confirmar si se lleva también a Flask. |
| DU-12 | Conectores MCP: no existen en las fuentes. |
| DU-13 | **Resuelta en la 4.13:** el código conserva los 10 respaldos más recientes por proyecto (ver `docs/conocimiento/09-mantenimiento.md`). |
| DU-15 | El tema IMSS trae modo oscuro; algunas pantallas poco usadas pueden tener colores fijos claros. Confirmar si se quiere solo modo claro. |
| DU-14 | `catalogo.py` está en la carpeta instalada pero ninguna ruta lo usa; confirmar si se retira. |

## 10. Glosario

| Término | Significado |
|---|---|
| Operativo | Analista de pruebas QA que reporta sus proyectos. |
| Jefe de área | Supervisa a los operativos y recibe el resumen. |
| Líder del proyecto | Integrante que envía el correo. |
| Daily | Reunión diaria del proyecto. |
| CP | Caso de prueba. |
| HU / CU | Historia de usuario / caso de uso. |
| SGMP | Formato institucional de diseño y ejecución de pruebas. |
| TFS | Team Foundation Server / Azure DevOps Server. |
| Hallazgo | Bug o issue registrado en TFS. |
| Huella | Hash del estatus capturado para detectar envíos sin cambios. |
| Carpeta del equipo | Carpeta compartida donde cada operativo publica su estado. |
| Modo prueba | El correo se genera como .eml sin enviarse. |
| Marcador | Texto `{nombre}` que se reemplaza al armar el correo. |
| .eml | Archivo de correo que Outlook abre como borrador. |
