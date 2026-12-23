# SICE · Sistema de Coordinación de Estatus

Aplicación web local para generar y enviar automáticamente los correos de estatus
de cada proyecto, con el formato institucional (Avance de Tareas, tabla de casos
de prueba, nota y cierre).

## Requisitos
- Python 3.10 o superior (https://www.python.org/downloads/ — en Windows marca "Add Python to PATH").
- Windows con **Outlook clásico** abierto para enviar. Sin Outlook, usa **Descargar .eml**.
- Para leer TFS: estar en la red institucional; el sistema usa tu usuario de Windows (sin token).

## Instalación y arranque
**Windows:** doble clic en `iniciar.bat`.
**Acceso directo en el Escritorio (una vez):** doble clic en `crear_acceso_directo.bat`. Crea el icono
«SICE - Sistema de Coordinacion de Estatus» (guinda con las iniciales SICE, `static/img/sice.ico`) que abre `iniciar.bat`.
El icono se regenera con `python 05_HERRAMIENTAS/generar_icono_sice.py`.
**Mac / Linux:** `./iniciar.sh` (sin Outlook ni TFS: sirve para la demostración y las pruebas).

La primera vez crea `.venv` e instala lo de `requirements.txt`. Se abre el navegador en
http://127.0.0.1:5000. **Deja la ventana abierta**: mientras esté abierta, el
sistema revisa cada 30 segundos si a algún proyecto le toca enviarse.

## Uso
1. **Configuración** → modo de envío (enviar o dejar en Borradores), tus datos de remitente,
   la copia a tu jefe, la carpeta del equipo y la URL de TFS.
   El *modo prueba* viene activado: los correos se guardan en `salida/` como .eml sin enviarse.
2. **Mis proyectos → Nuevo proyecto** → destinatarios, días y hora de envío (jueves 18:00 por omisión),
   daily, líder e integrantes desde la **Agenda**, y TFS.
3. **Estatus** → actividades, ejecución de casos (manual, pegada, Excel del sistema o SGMP), nota y enlaces.
4. **Vista previa** → revisa el correo, “Enviarme una prueba” o “Enviar ahora”.
5. Con todo validado, desactiva el modo prueba en Configuración.

## Verificar
```
python app.py --humo                     # pruebas de humo: 0 fallas
pip install -r requirements-dev.txt
python -m pytest pruebas                 # 13 scripts de regresión
```

### Marcadores
En cualquier texto puedes usar: `{destinatario}` `{proyecto}` `{horario}` `{fecha}`
`{semana}` `{remitente}`. En Observaciones/Nota, las líneas que empiezan con `- `
se muestran como viñetas.

### Saludo automático
"Buenos días" antes de 12:00, "Buenas tardes" antes de 19:00 y "Buenas noches" después,
según la hora del envío (o elige uno fijo por proyecto).

## Historial de versiones

### Reestructura con los lineamientos del marketplace `imss` (versión 4.13)
- Se eliminan de la base las columnas de credenciales que quedaban (`smtp_usuario`, `smtp_password`,
  `tfs_pat`) y la configuración SMTP. La migración hace respaldo antes.
- Parte del código sale de `app.py` a `sice/` (configuración, texto, métricas y avance), sin cambiar el comportamiento.
- Accesibilidad: todos los campos tienen nombre accesible y el número de versión tiene contraste suficiente.
- Pruebas con `pytest` y nuevas pruebas de reglas (`test_v413_reglas.py`).
- El servidor solo escucha en 127.0.0.1 (RN-20): se retiró `ESTATUS_HOST`; si se define, el sistema avisa que la ignora.
- Las 24 reglas de negocio tienen prueba (`test_v413_rn20_rn24.py` cierra RN-20 y RN-24).

### Envío programado (versión 2.0)

### Equipo del proyecto y agenda (versión 4.12)
- Cada proyecto tiene un **líder** (quien envía el correo) e **integrantes** (reciben el correo en copia). Se eligen en «Ajustes → Equipo y destinatarios» a partir de la **Agenda**.
- La Agenda (menú «Agenda») se llena sola con las cuentas del sistema y los operativos de la carpeta del equipo; también se agregan personas a mano o desde el mismo formulario del proyecto («+ Agregar a la agenda»).
- Al crear un proyecto, el líder predeterminado es quien lo da de alta; se puede elegir a otra persona de la agenda. Si el líder es otra persona, quien lo dio de alta queda como integrante.
- En el correo, la línea CC incluye a los integrantes (sin repetir al líder ni a los destinatarios), más el CC capturado y la copia al jefe.
- Los integrantes ven el proyecto en «Mis proyectos» con la etiqueta «Integrante»; el jefe ve el equipo en el resumen del proyecto.

### Demostración «IMSS · QA» (versión 4.11)
- La demostración simula el área de QA con una jefa (demo.jefe) y 5 operativos: Raúl (Receta Colectiva y EDI Integración), Ana (MOCE), Mario (PHEDS), Carmen (EDI) y Jorge (SIAP). Todos entran con la contraseña Demo2026 (usuarios demo.operativo, demo.ana, demo.mario, demo.carmen y demo.jorge).
- Incluye casos para ver las alertas: MOCE envió su último correo sin actualizar, PHEDS se enviará mañana sin cambios, EDI tuvo un error de envío y Mario lleva días sin publicar.
- Correcciones de esta revisión: el jefe ya ve las actividades con el texto final (sin {horario} ni {dias_daily}); «Avance promedio» y «Avance por sprint» usan el Total reportado; «Sin publicar» (carpeta del equipo) ya no se confunde con «Sin actualizar» (estatus); textos de la guía al día.

### Aviso de estatus sin actualizar (versión 4.11)
- En cada envío el sistema guarda una huella de lo que captura el operativo (avance, ejecución, nota y actividades manuales; lo que llega de TFS no cuenta). Si el siguiente correo sale con la misma huella, queda marcado como «sin actualizar».
- Operativo: cuando faltan 48 horas o menos para el envío automático y el estatus no ha cambiado desde el último envío, ve una barra en «Mis proyectos» y en las pestañas del proyecto, y una ventana emergente una vez al día.
- Jefe de área: en «Mi equipo» aparece el recuadro «Estatus sin actualizar» con los correos enviados sin cambios (con «Ver correo») y los que saldrán sin cambios; en «Correos» se marcan con «Sin actualizar». El resumen automático del jefe también lo incluye.
- El aviso empieza a funcionar a partir del primer envío hecho con esta versión.

### Horario de dailys y búsqueda en Teams (versión 4.10)
- En «Nuevo proyecto / Ajustes» el horario de dailys se elige en dos listas (inicio y fin, cada 15 minutos de 7:00 AM a 8:45 PM) y con los días de la daily (Lu a Vi). «Escribir a mano» permite un texto libre.
- «📅 Buscar en Teams / Outlook» lee el calendario de Outlook clásico (ahí se guardan las reuniones de Teams) de los próximos 14 días, sin abrir el contenido de las reuniones ni modificar nada. Marca como «Sugerida» la reunión que parece daily y menciona el proyecto; al elegirla se llenan el horario y los días.
- El correo lo escribe solo con los marcadores {horario} y {dias_daily} (por ejemplo «De lunes a viernes · Horario de 11:00 AM - 11:30 AM»).
- El día de envío predeterminado para proyectos nuevos es el jueves.

### Diseño automático y enlace de SharePoint (versión 4.9)
- El % de Diseño se calcula solo con la sección 3: Total CP ÷ CP identificados. Los CP identificados se capturan en la caja de Diseño (vacío = Total CP, es decir 100 %). Al cargar el formato SGMP, los ID reservados sin diseñar («CP033-») cuentan como identificados.
- Se quitó de la pantalla de Estatus la tabla «Casos de prueba diseñados» (antes sección 4); los datos que vienen de TFS se conservan para dashboards.
- Si desmarcas «Calcular con la ejecución (sección 3)» puedes capturar el Diseño a mano. Se corrigió que la casilla se volvía a marcar sola.
- En «Nota y enlaces» hay una fila para el enlace de SharePoint de la documentación. Solo se envía cuando tiene enlace.

### Cargar el formato institucional SGMP de Diseño y Ejecución (versión 4.8)
- «Cargar Excel lleno» (sección 3 de Estatus) acepta directamente el archivo SGMP_PC_DA_DisEjePbaQA: busca en cada hoja la fila con «Caso de prueba» y «Estatus» y lee todas las hojas que la tengan (una por ciclo).
- Cada caso empieza en la celda «Caso de prueba» que inicia con su ID (CP001-…), aunque esté combinada en varios pasos. El estatus válido es Exitoso, Fallido, Pendiente o No aplica; vacío o «[Selecciona]» cuenta como Pendiente. Con estatus por paso: algún Fallido → Fallido; si no, algún Pendiente → Pendiente.
- Los casos se agrupan por la HU que aparece en Observaciones (HU001, HU010 BIS); sin HU van a «Sin HU». «No aplica» no cuenta en el total y se anota en Observaciones junto con los ID fallidos y pendientes.
- Si algún estatus no es válido, un caso no empieza con su ID o un ID se repite en la hoja, se rechaza el archivo completo y se indica hoja y fila. Los ID sin descripción ni estatus («CP033-») se omiten.

### Limpiar datos y empezar de nuevo (versión 4.7)
- Pestaña «Estatus»: botón «🗑 Limpiar estatus». Borra el avance (análisis, diseño, filas de ejecución, actividades, enlaces), la nota y todas las tareas y casos de prueba del proyecto. Conserva los datos de TFS, los destinatarios y la programación.
- Pestaña «Datos del TFS»: botón «🗑 Eliminar datos de TFS». Borra los hallazgos importados, las imágenes y dashboards capturados, el historial de importaciones y las tareas y casos que vinieron de TFS. Con la casilla «También borrar la configuración» se quitan además los enlaces, la consulta y la carpeta de importación.
- Antes de borrar se guarda un respaldo (los 10 más recientes por proyecto) y durante 15 minutos aparece «↶ Deshacer» para recuperarlo todo.
- Los proyectos nuevos y los estatus limpiados empiezan en 0 % de análisis y diseño.

### Restablecer contraseña por correo (versión 4.6)
- «¿Olvidaste tu contraseña?» en el inicio de sesión: con el usuario o el correo, el sistema envía por Outlook un enlace de un solo uso que vale 30 minutos (se guarda solo su huella, no el enlace).
- Al guardar la contraseña nueva llega un correo de confirmación; también al cambiarla desde «Mi cuenta».
- Por seguridad el mensaje en pantalla es el mismo exista o no la cuenta, y no se manda más de un enlace cada 2 minutos.

### Crear cuenta desde el inicio de sesión (versión 4.5)
- En «Iniciar sesión» hay un botón «Crear cuenta»: se elige el tipo de usuario (Operativo o Jefe de área) y se capturan nombre, correo, usuario y contraseña.
- Las cuentas de operativo quedan activas al momento. Una cuenta de jefe de área también, salvo que ya exista un jefe: entonces queda «Pendiente de aprobación» hasta que un jefe la apruebe en «Cuentas».

### Correo sin caracteres raros (versión 4.4)
- El correo (y el .eml de prueba) ya no usa la codificación «quoted-printable», que en algunos clientes dejaba signos «=», letras perdidas y acentos como «Ã¡». Ahora el cuerpo va en base64 con saltos de línea CRLF, y los acentos y la ñ se escriben como entidades HTML (&#225;), así que el contenido es ASCII puro y se ve igual en Outlook, OWA o cualquier visor.

### Formato de Excel para la ejecución de casos de prueba (versión 4.3)
- En Estatus → 3 «Ejecución de casos de prueba»: «⬇ Descargar formato Excel» y «⬆ Cargar Excel lleno».
- El libro trae tres hojas: «Criterios de aceptación» (reglas por columna), «Resumen por HU» (Total CP, Exitosos, Fallidos, Pendientes; % calculado) y «Casos de prueba» (una fila por caso con su criterio de aceptación y resultado; el resumen por HU se calcula solo).
- Excel valida al capturar (números enteros, Exitosos + Fallidos ≤ Total, lista de resultados) y el sistema vuelve a validar al cargar: si una fila no cumple, no se guarda nada y se indica la hoja, fila y columna a corregir.
- El botón para quitar filas de las tablas del estatus ahora se ve como botón.

### Demostración de los dos perfiles (versión 4.2)
- En la demostración, «▶ Ver cómo interactúan operativo y jefe» recorre 10 pasos cambiando de perfil solo: el operativo actualiza su estatus y envía el correo, y la jefa ve el avance al momento, revisa el proyecto y su dashboard, lee y responde el correo y recibe su resumen automático.
- «Ver como: Operativo / Jefe de área» en la franja de la demostración cambia de perfil con un clic.

### Formato uniforme (versión 4.1)
- Los números dentro de las gráficas del correo usan la tipografía Inter (antes eran trazos dibujados a mano).
- Fechas en formato 07/12/2026 14:58 en todas las pantallas; estados con mayúscula inicial; enlaces con el color institucional.
- Tablas del correo con el mismo estilo (encabezado azul marino, letra de 10 pt, nombres alineados a la izquierda).
- Ajustes del proyecto más simple: la importación por carpeta quedó en «Opciones avanzadas».
- La demostración usa imágenes de dashboard de ejemplo con formato real.

### Rediseño por rol: operativo y jefe de área (versión 4.0)
Cada quien ve solo sus pantallas:

**Operativo** (menú: Mis proyectos · Historial · Configuración)
- **Mis proyectos**: una tarjeta por proyecto con Análisis %, Diseño %, Ejecución % y Total, el último envío y el próximo.
- Al abrir un proyecto hay 4 pasos: **1 Estatus** (análisis, diseño, actividades de la semana, ejecución de CP, casos diseñados, nota y enlaces) · **2 Datos de TFS** · **3 Dashboard** · **4 Correo y envío**, más **Ajustes** (destinatarios, día y hora, TFS, textos fijos).
- En Configuración: «Copia a mi jefe de área» (cada estatus le llega en copia para que lo responda) y «Mis datos de envío».
- Se quitaron del menú: Dashboard general, Actualización rápida, Avance de ejecución, Frases y Usuarios (el remitente se crea solo con la cuenta).

**Jefe de área** (menú: Equipo · Dashboard · Correos · Cuentas · Configuración)
- **Equipo** (ventana 1): operativos a su cargo y sus proyectos; al elegir un operativo se filtran sus proyectos y desde un proyecto se llega a su operativo.
- **Resumen del proyecto** (ventana 2): porcentajes, actividades, incidencias, ejecución y correos con «Responder».
- **Dashboard** (ventana 3): *General* (avance por operativo y por sprint, incidencias por estado, criticidad y responsable, tabla con filtros) y *Proyecto* (gráficas de TFS del proyecto elegido).
- **Correos**: los estatus de los operativos (Ver / Responder) y el **resumen automático del equipo**, un correo que le llega solo el día y hora que programe.

### Guía, evaluación y demostración (versión 3.1)
- **Guía** (botón «? Guía» arriba a la derecha): recorrido paso a paso por cada pantalla; en cada paso marcas la función como *Útil*, *Mejorar* o *Descartar* con un comentario. El resumen se descarga en CSV.
- **Demostración**: en la Guía, «Abrir demostración» levanta una copia aparte del sistema (puerto 5001, carpeta `demo/`) llena de datos ficticios. Nunca envía correos ni consulta TFS. Usuarios `demo.jefe` y `demo.operativo`, contraseña `Demo2026`. También se abre con `demo.bat`.
- «Probar Outlook» muestra una alerta indicando si el correo está conectado con el agente de envío.
- «Severidad» ahora se muestra como «Criticidad». Se quitó de Configuración el campo de estados cerrados (se usa la lista estándar).

### Inicio de sesión, jefe de área y operativos (versión 3.0)
- **Inicio de sesión con rol.** La primera vez el sistema pide crear la primera cuenta (normalmente el *Jefe de área*). El jefe da de alta cuentas en **Cuentas** con una contraseña temporal que la persona cambia al entrar. Contraseñas cifradas, bloqueo de 5 minutos tras 5 intentos fallidos, sesión de 10 horas y protección de formularios.
- **Operativo:** ve y usa lo de siempre (dashboard, proyectos, avance, envíos). No ve las vistas del equipo ni las cuentas.
- **Jefe de área:** además del menú del operativo tiene **Equipo** (avance de cada operativo, avance por sprint o ciclo, incidencias del equipo), el **perfil de cada operativo** con sus proyectos, **Incidencias** (todas las abiertas con filtros) y **Correos del equipo** (copia exacta de cada correo de estatus enviado).
- **Cómo llega la información al jefe (automático):** cada operativo sigue usando el sistema en su propio equipo. En *Configuración → Carpeta del equipo* todos ponen la misma carpeta compartida (OneDrive/SharePoint sincronizada o carpeta de red). El sistema del operativo publica ahí su estatus en `<carpeta>/<usuario>/estado.json`, las imágenes de los dashboards y una copia de cada correo enviado: al enviar, al guardar cambios y cada 10 minutos. El jefe pone la misma carpeta en su sistema y lo ve todo en «Equipo». Si un operativo no publica en más de 26 horas, aparece como «Sin actualizar».
- **Sprint o ciclo:** campo opcional en cada proyecto; si está vacío se toma la iteración de TFS o el título del avance de ejecución («Agendar cita (Sprint 2)»).
- **Permisos:** quién ve el estatus del equipo se controla con los permisos de la carpeta compartida (el jefe con acceso a toda la carpeta; cada operativo a la suya).

### TFS con tu usuario de Windows y envío solo por Outlook (versión 2.9)
- Se quitó SMTP: los correos salen solo por **Outlook** con la cuenta institucional (sin contraseñas).
- Se quitó el token de TFS. En **Editar → Datos de TFS** de cada proyecto se ponen:
  - **Dashboards de TFS para anexar al correo** (uno por línea, `Título | URL`): el sistema abre cada
    dashboard con tu usuario de Windows en Edge invisible, toma la imagen y la anexa al correo.
  - **Consulta de hallazgos** (URL de una consulta guardada): llena los hallazgos y gráficas.
- Botón **⟳ Traer de TFS ahora** en *Importar datos de TFS*; también se actualiza antes de cada envío.
- **Configuración → Probar acceso a TFS** verifica que TFS acepta tu usuario de Windows.

### Menú simplificado (versión 2.8.4)
- Se quitaron los apartados **Estilos** y **Pruebas**: el sistema queda solo para correos, proyectos y su avance.
- Pie de página institucional en todas las pantallas.
- En **Frases** se quitó la lista de datos automáticos.

### Avance de ejecución, resumen al PM y enlaces (versión 2.8)

- Botón **Avance de ejecución** (dashboard, actualización rápida, vista previa).
- **Tabla de ejecución**: HU, Total CP, Exitosos, Fallidos, Pendientes y Observaciones. El % de cada fila
  ((Exitosos + Fallidos) ÷ Total) y los totales se calculan solos. Se puede **pegar desde Excel**, agregar las
  HU cargadas de TFS, y con Enter se baja a la siguiente fila. Pendientes vacío = Total − Exitosos − Fallidos.
- **% Ejecución total**: promedio del % de cada HU (como el reporte habitual) o CP ejecutados ÷ total.
- **Resumen de actividades**: Análisis, Diseño y Ejecución con su peso (10 · 30 · 60). La ejecución toma sola
  el % de la tabla y el **% Total a reportar** es el promedio ponderado (p. ej. 98.80).
- **Nota y enlaces** antes de la despedida, con el recordatorio de acceso a TFS.

### Imagen o datos de TFS y anexo en el correo (versión 2.7)

- **Importar datos de TFS** tiene dos opciones:
  1. **Agregar imagen**: elige la captura de la consulta o pégala con Ctrl+V. Se guarda en `adjuntos/` y se
     envía en el correo bajo **«Anexo: estatus del TFS»** (dentro del cuerpo y como archivo adjunto).
     Si marcas *Leer los hallazgos de la imagen*, el reconocimiento de texto de Windows llena el dashboard.
     Los títulos que TFS corta con «...» quedan cortados; para tenerlos completos usa la opción 2.
  2. **Datos directos**: Ctrl+A / Ctrl+C en la consulta y pegar (o .csv / .xlsx). Acepta el ID como enlace.
- Para ver **quién tiene cada hallazgo**, agrega la columna **Assigned To** a la consulta de TFS.
- El **dashboard del proyecto** es ejecutivo: cifras clave, hallazgos por estado, **estado por responsable**,
  categorías y solo la lista de hallazgos abiertos.
- El anexo del correo resume: totales, tabla responsable × abiertos/cerrados, hasta 10 hallazgos abiertos
  e imagen. Lo demás del formato del correo no cambia. «Quitar imagen del correo» deja de anexarla.

### Aspecto institucional (versión 2.6)
Se aplicó el lenguaje visual del paquete «insumos-estilos-desarrollo» solo a la interfaz
(el correo conserva su formato): verde institucional #006657 (Pantone 561 C) en encabezado y
botones, franja dorada #BC955C, neutros, tarjetas con sombra suave, Noto Sans 14/20 y botón
secundario con contorno verde. Todos los valores están en `static/css/tokens.css`.

### Estilos separados y catálogo de componentes (versión 2.5)
Siguiendo el método «insumos de estilos para desarrollo»:
- Todo el CSS vive en `static/css/` en cuatro archivos que se cargan en este orden:
  `tokens.css` (colores, formas y medidas con nombre), `fuentes.css`, `componentes.css` y
  `pantallas.css` (ajustes de cada pantalla, acotados con `:where(.pagina-…)`).
- Para cambiar el aspecto (por ejemplo, al estilo institucional) basta con editar `tokens.css`.
- (Desde la versión 2.8.4 el catálogo de estilos ya no es un apartado del sistema; los estilos se aplican en todas las pantallas y en el pie de página.)
- Verificado: 0 diferencias en estilos calculados contra la versión anterior en 390, 800, 1024,
  1440 y 1920 px (22 estados por ancho, 18,496 elementos).

### Dashboard por proyecto con gráficas tipo TFS (versión 2.4)
Botón **Dashboard del proyecto** (en el Dashboard general, Proyectos e Importar TFS):
- **Avance del proyecto** (dona): % de **HU concluidas vs. no concluidas**. Carga tu consulta de
  User Stories / PBI en *Importar datos de TFS → Historias de usuario*. Si no hay HU, usa el
  avance de casos de prueba o, en su defecto, las tareas del estatus.
- **Hallazgos por estado** (dona) con abiertos vs. cerrados/resueltos.
- **Hallazgos por categoría** (Tags, sin contar la etiqueta del propio proyecto), **por responsable**
  y **por severidad** o, si la consulta no trae severidad, **por etapa** (PF, UAT… según el prefijo del título).
- **Detectados por mes** (si la consulta incluye *Created Date*) y **evolución semanal**.
- Tabla de hallazgos con filtro por estado y enlace directo a cada ID en TFS.

La copia desde TFS a veces llega con el encabezado "ID" cortado ("D"); el sistema reconoce la
columna de IDs por su contenido.

### Pruebas de humo (versión 2.3)
Verificación rápida de que todo funciona, **sin enviar correos ni modificar datos**:
base de datos, todas las pantallas, el correo de cada proyecto activo, el lector de archivos
de TFS (CSV, Excel, texto pegado), las carpetas de importación, el programador de envíos, el
modo de envío y la conexión con Outlook.
- Se ejecutan solas unos 40 segundos después de abrir el sistema; el resultado aparece solo en la
  ventana negra (desde la versión 2.8.4 ya no hay menú Pruebas en el sistema).
- `pruebas_humo.bat`: las ejecuta desde la consola (incluye Outlook).

### Envío por Outlook con copia en Elementos enviados (versión 2.2)
En **Configuración → Envío de correos** elige **Por Outlook de este equipo** (opción por defecto):
- El correo se envía con tu Outlook clásico de escritorio, desde tu cuenta institucional, y la
  copia queda en **Elementos enviados** como cualquier correo tuyo. No necesita contraseña SMTP.
- Si el correo del usuario coincide con una cuenta de Outlook, se envía desde esa cuenta.
- Opción **Dejarlo en Borradores**: el sistema arma el correo y lo deja en Borradores para que
  lo revises y le des Enviar.
- **Probar Outlook** verifica la conexión y lista tus cuentas sin enviar nada.
- Deja Outlook abierto a la hora de los envíos programados. Si Outlook muestra un aviso
  “Un programa está intentando enviar correo”, elige **Permitir**.
- Requiere Outlook clásico (el “nuevo Outlook” no permite automatización).

### Datos de TFS sin permisos de API (versión 2.1)
En cada proyecto, botón **Importar TFS**. Hay tres formas, ninguna requiere token:
1. **Copiar y pegar**: abre tu consulta en TFS, clic en un resultado, `Ctrl+A`, `Ctrl+C`, y pega
   en el cuadro de Hallazgos, Tareas o Casos.
2. **Archivo**: en la consulta, menú ⋯ → *Export to CSV* (o *Open in Excel* y guardar .xlsx).
   También sirven las matrices de QA en Excel (hallazgos, diseño de casos), aunque tengan
   títulos arriba de la tabla: el sistema busca la fila de encabezados y la hoja correcta.
3. **Carpeta automática**: en el proyecto (sección 4) indica una carpeta. El sistema toma el
   archivo más reciente cuyo nombre contenga “hallazgo/bug”, “tarea/task” o “caso/test case”,
   lo lee cuando cambia y justo antes de cada envío.

Columnas reconocidas (inglés o español): ID / No., Title / Título / Descripción, State / Estado /
Estatus, Severity / Severidad, Assigned To / Asignado a / Responsable, Area Path / Área / Módulo,
Tags / Etiquetas, Created Date / Fecha de registro. Los estados que cuentan como hallazgo cerrado
se ajustan en Configuración (incluye Closed, Resolved, Cerrado, Corregido, Atendido, Validado…).

Opcional: si algún día tienes un token con permisos, la conexión directa por API sigue disponible
en *Avanzado* dentro del proyecto.

### Menos escritura
- **Actualización rápida**: todos tus proyectos en una pantalla; el estado se marca con un clic.
- **Frases rápidas**: botones con tus textos frecuentes (editables en *Frases*).
- **Datos automáticos** en cualquier texto: `{avance_cp}` `{cp_disenados}` `{cp_identificados}`
  `{hallazgos_abiertos}` `{hallazgos_cerrados}` `{hallazgos_total}` `{tareas_concluidas}`
  `{tareas_en_proceso}` además de `{proyecto}` `{destinatario}` `{semana}` `{fecha}` `{horario}`.
- **Tareas recurrentes** (p. ej. Dailys) y opción de **quitar las concluidas** después de cada envío real.
- Sugerencias al escribir la descripción de una tarea (con tus tareas anteriores).

### Dashboard
Indicadores generales, tarjeta por proyecto (avance de CP, tareas por estado, hallazgos por
severidad, tendencia de las últimas semanas) y lista de hallazgos abiertos con enlace a TFS.
La tendencia se arma con una "foto" del estatus que se guarda en cada envío.

### Actualización desde la versión 1
Al iniciar, la base de datos se actualiza sola y se guarda un respaldo
`estatus.respaldo-AAAAMMDD-HHMMSS.db` en la misma carpeta.

## Reglas del envío automático
- Se envía una vez por día programado, a partir de la hora configurada.
- Si la computadora estaba apagada a la hora indicada, se envía en cuanto se abra
  el sistema ese mismo día. Si pasa el día, ya no se envía; usa “Enviar ahora”.
- Un “Enviar ahora” manual en un día programado cuenta como el envío de ese día (no se duplica).
- Al crear un proyecto o cambiar su horario cuando la hora de hoy ya pasó, el primer
  envío será en la siguiente fecha programada.
- Todo queda registrado en **Historial**, incluidos los errores.

## Si Outlook no está disponible
Usa **Descargar .eml**: se abre en Outlook como borrador ya formateado, listo para dar Enviar.
El «nuevo Outlook» no permite el envío automático (DU-06).

## Arranque automático con Windows (opcional)
Programador de tareas → Crear tarea básica → "Al iniciar sesión" → Iniciar un programa →
selecciona `iniciar.bat`. Así el sistema queda activo cada vez que enciendes la PC.

## Datos y seguridad
- Todo se guarda en `estatus.db` (SQLite) en esta carpeta; respáldala para no perder proyectos.
- No se guardan contraseñas ni tokens: Outlook y TFS usan tu sesión de Windows.
- La app solo escucha en 127.0.0.1 (no es accesible desde otras computadoras).
