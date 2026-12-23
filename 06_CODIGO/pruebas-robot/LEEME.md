# Pruebas y robot · Sistema de Coordinación de Estatus (Robot Framework + Playwright)

Hay dos cosas en esta carpeta, y las dos funcionan con el sistema instalado (Flask) y con la versión HTML:

| Qué | Para qué | Dónde |
|---|---|---|
| **Pruebas automáticas** | Recorren el sistema y confirman que nada se rompió: acceso por perfil, estatus, correo, .eml, historial, pantallas del jefe, firma electrónica y notificaciones. Generan un reporte HTML. | `pruebas/` |
| **Robot que opera el sistema** | Toma un archivo con el estatus semanal (CSV o Excel) y por cada proyecto actualiza las actividades y la nota, guarda el estatus y, según la columna `accion`, descarga el .eml, se envía una prueba o envía el correo. | `robot/actualizar_estatus.robot` |

Se usan **Robot Framework** y la librería **Browser**, que funciona sobre **Playwright**. El navegador es el **Microsoft Edge** que ya tienes instalado (`CANAL=msedge`), así que no se descarga ningún navegador.

## 1. Instalación (una vez)

1. Necesitas Python 3.10 o posterior (el mismo que usa el sistema).
2. Doble clic en `instalar.bat`. Crea `.venv` e instala `requirements.txt`:
   - `robotframework` y `robotframework-browser` (Playwright).
   - `robotframework-browser-batteries`: incluye la parte de Node.js ya lista, así que **no necesitas Node.js ni correr `rfbrowser init`**.
   - `openpyxl` (opcional): permite que el robot lea archivos .xlsx.
3. Si el proxy de tu institución bloquea pip, pide a soporte esos cuatro paquetes. Nada viene de tiendas de aplicaciones.

## 2. Pruebas automáticas

> Solo contra la **demostración**, con datos ficticios. En ella no se envía ningún correo.

| Versión | Antes | Correr |
|---|---|---|
| Flask | Abre `demo.bat` (puerto 5001) | `correr_pruebas.bat flask` |
| HTML | Nada | `correr_pruebas.bat html` |

El reporte queda en `resultados\<versión>\report.html`. El detalle paso a paso, con capturas cuando algo falla, queda en `log.html`.

| Suite | Casos |
|---|---|
| 01_acceso | El operativo ve sus proyectos · el jefe ve su equipo · el operativo no abre pantallas del jefe |
| 02_estatus_operativo | Actualizar actividad y nota · los cambios se conservan · una actividad inexistente da un error claro |
| 03_correo | Descargar .eml · enviarme una prueba (demo) · historial · el candado de envío funciona |
| 04_jefe | Mi equipo · Correos del equipo · Dashboard · Cuentas |
| 05_solo_html | Firma electrónica (armar, ver al pie del correo, aviso «Sin firma de Outlook») · notificaciones. En Flask se omiten (SKIP). |

Para correr solo una parte, usa etiquetas, por ejemplo `--include humo`, `--include jefe` o `--exclude solo-html`.

## 3. Robot de estatus semanal

### Archivo de entrada

Ejemplo: `datos/estatus_semanal_ejemplo.csv`. Acepta separador `;` o `,`, o un archivo .xlsx con las mismas columnas.

| Columna | Obligatoria | Valores |
|---|---|---|
| proyecto | Sí | Nombre tal como aparece en «Mis proyectos». |
| actividad | No | Parte del nombre de la actividad. No distingue mayúsculas ni acentos. |
| estado | No | Concluido · En proceso · Pendiente · Bloqueado · Cancelado |
| observaciones | No | Texto de la actividad. |
| nota | No | Nota general del estatus (reemplaza la actual). |
| accion | No | `guardar` (por defecto) · `eml` · `prueba` · `enviar` |

Si un proyecto tiene varias actividades, usa varias filas con el mismo proyecto. Si el archivo tiene una fila inválida, el robot no empieza y te dice la fila y el motivo.

### Correr

```
correr_robot.bat                                     (archivo de ejemplo, demostración Flask)
correr_robot.bat C:\ruta\estatus_semana.xlsx flask
correr_robot.bat C:\ruta\estatus_semana.csv html
```

Se abre el navegador para que veas lo que hace. Si un proyecto falla, el robot sigue con los demás. Al final te dice cuáles fallaron y guarda una captura de cada falla.

Lo que genera queda en `resultados\robot_<versión>\`:
- `descargas\` con los .eml (ábrelos en Outlook).
- En la versión HTML, también `respaldo_actualizado.json`.
- `log.html` con el detalle.

### Contra tu sistema real (no la demostración)

**Flask:** la contraseña va en variables de entorno de tu sesión, nunca escrita en archivos. En los logs no aparece.

```
set ESTATUS_USUARIO=tu.usuario
set ESTATUS_CLAVE=********
.venv\Scripts\python -m robot --variable VERSION:flask --variable URL_FLASK:http://127.0.0.1:5000 ^
    --variable DEMO:False --variable "ARCHIVO:C:\ruta\estatus.csv" --outputdir resultados\real robot
```

**HTML:** los datos viven en tu navegador, así que el robot trabaja sobre un respaldo:

1. En el sistema, ve a *Configuración → Descargar respaldo (.json)*.
2. Corre el robot con `--variable RESPALDO:C:\ruta\respaldo.json --variable USUARIO_HTML:tu.usuario --variable DEMO:False`.
3. Restaura en tu navegador el `respaldo_actualizado.json` que te deja el robot (*Configuración → Restaurar respaldo*).

### Candado de envío

Fuera de la demostración, las acciones `prueba` y `enviar` **se bloquean** si no agregas `--variable PERMITIR_ENVIO:True`. Ponlo solo cuando hayas revisado el archivo y quieras que esos correos salgan. `guardar` y `eml` nunca envían nada.

## 4. Variables

| Variable | Por defecto | Uso |
|---|---|---|
| VERSION | flask | `flask` o `html` |
| URL_FLASK | http://127.0.0.1:5001 | URL del sistema Flask (5001 es la demostración; 5000 el real) |
| RUTA_HTML | ../version-html/index.html | Ruta del index.html |
| DEMO | True | False para tu sistema real |
| CANAL | msedge | Navegador instalado: msedge o chrome. Déjalo vacío (`CANAL:`) para usar RUTA_NAVEGADOR o el Chromium de Playwright |
| RUTA_NAVEGADOR | vacío | Ruta de un Chrome, Edge o Chromium específico |
| HEADLESS | True (pruebas) · False (robot) | False muestra el navegador |
| PROYECTO | Receta Colectiva | Proyecto de la demo que usan las pruebas |
| PERMITIR_ENVIO | False | Candado de envío fuera de la demo |
| RESPALDO / USUARIO_HTML | vacío | Solo HTML: respaldo .json a cargar y cuenta con la que entrar |
| ARCHIVO | datos/estatus_semanal_ejemplo.csv | Entrada del robot |

## 5. Validar selectores sin Robot Framework

Usa `herramientas/validar_selectores.py` cuando cambies las pantallas del sistema. Recorre los mismos pasos con Playwright para Python y te dice qué selector se rompió:

```
python herramientas\validar_selectores.py flask http://127.0.0.1:5001 --canal msedge
python herramientas\validar_selectores.py html  ..\version-html\index.html --canal msedge
```

## 6. Estructura

```
pruebas-robot/
├─ recursos/comun.resource     palabras clave comunes (abrir, proyecto, actividad, guardar, correo, .eml, candado)
├─ recursos/flask.resource     lo propio de Flask (entrar, enviar)
├─ recursos/html.resource      lo propio de HTML (entrar por perfil, respaldo, avisos)
├─ recursos/LectorEstatus.py   lee y valida el CSV o Excel del robot
├─ pruebas/01…05_*.robot       suites de pruebas
├─ robot/actualizar_estatus.robot
├─ datos/estatus_semanal_ejemplo.csv   (datos ficticios)
├─ herramientas/validar_selectores.py
└─ instalar.bat · correr_pruebas.bat · correr_robot.bat · requirements.txt
```

Verificado con Robot Framework 7.5, Browser 21.1 y Chromium contra la demostración Flask v4.12 y la versión HTML con firma electrónica:
- Pruebas en Flask: 14 pasan y 4 se omiten (son solo de HTML).
- Pruebas en HTML: 18 de 18 pasan.
- Robot: corrió con las acciones `eml`, `guardar` y `prueba`; también se probó el inicio de sesión por variables de entorno, el candado de envío y que un proyecto inexistente se reporte sin detener a los demás.
