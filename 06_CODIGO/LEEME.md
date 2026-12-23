# 06 · Código fuente del Sistema de Coordinación de Estatus (v4.12)

Incluye dos formas: `estatus-correos/` (sistema Flask, uso real) y `version-html/index.html` (un solo archivo, sin servidor; ver su LEEME), más `pruebas-robot/`: pruebas automáticas y robot de estatus semanal con Robot Framework + Playwright para ambas versiones (ver su LEEME).

## Contenido de `estatus-correos/`

| Archivo / carpeta | Propósito |
|---|---|
| app.py | Aplicación Flask: rutas, esquema SQLite, cálculos, programador, envío, cuentas, guía. |
| equipo.py | Publica y lee el estado del operativo en la carpeta del equipo. |
| formato_excel.py | Genera y lee el formato Excel de ejecución y el formato SGMP (sin librerías). |
| importacion.py | Lee CSV/XLSX/texto de TFS y normaliza columnas. |
| outlook.py | Envío, borradores, cuentas y calendario por Outlook (COM vía PowerShell). |
| tfs_windows.py | TFS con autenticación de Windows y captura de dashboards con Edge/Chrome. |
| tfs.py | Cliente de TFS por API con PAT (heredado). |
| ocr.py | OCR de Windows para leer hallazgos de una captura. |
| graficas.py, fuente_digitos.py | Gráficas SVG y PNG sin librerías. |
| demo.py | Datos ficticios e instancia de demostración (puerto 5001). |
| humo.py | Pruebas de humo. |
| templates/ | Plantillas Jinja (pantallas y correos). |
| static/css, static/js | Estilos (tokens, fuentes, componentes, pantallas y `tema-imss.css`, el tema IMSS que se carga al final) y guía interactiva. |
| static/ejemplos | Imágenes ficticias de dashboards para la demo. |
| pruebas/ | Pruebas de regresión por versión (`test_v*.py`). |
| iniciar.bat / iniciar.sh / demo.bat / pruebas_humo.bat | Arranque y utilidades. |
| requirements.txt | `flask>=3.0` (única dependencia). |
| (retirado) obsoletos/catalogo.py | Sin uso desde la v2.6; movido a `_to_delete/obsoletos` en la v4.13 (DU-14). |

Excluido a propósito: `estatus.db` y respaldos, `salida/` (correos generados), `adjuntos/` (imágenes de proyectos), `demo/`, `__pycache__/`, capturas y datos de pruebas del usuario.

## Instalación

**Windows (uso real):**
1. Instala Python 3.10+ y marca «Add python.exe to PATH».
2. Instala Outlook clásico con la cuenta institucional (para enviar). Opcional: Edge o Chrome (captura de dashboards).
3. Doble clic en `iniciar.bat`. La primera vez crea `.venv` e instala Flask.
4. Se abre `http://127.0.0.1:5000`. Deja la ventana abierta: el programador revisa cada 30 s.
5. Crea la primera cuenta (jefe de área) o regístrate como operativo.

**Mac / Linux (desarrollo o demo):** `./iniciar.sh`. Outlook, OCR y TFS con Windows no están disponibles.

**Demostración:** `demo.bat` o «Guía → Abrir demostración». Puerto 5001, carpeta `demo/`. La contraseña de la demo se genera al arrancar y se muestra en la pantalla de acceso; para fijarla usa la variable `ESTATUS_CLAVE_DEMO`. También se entra con un clic.

## Variables de entorno

| Variable | Uso |
|---|---|
| ESTATUS_DB | Ruta de la base de datos. |
| ESTATUS_DEMO=1 | Arranca como demostración. |
| ESTATUS_PUERTO | Puerto del servidor. |
| ESTATUS_NO_NAVEGADOR=1 | No abre el navegador al arrancar. |
| ESTATUS_SECRET | Llave de sesión (si no, se genera y se guarda en la BD). |
| ESTATUS_CLAVE_DEMO | Contraseña fija de las cuentas demo. |

## Construcción y verificación

No hay paso de compilación. Para verificar:

```
cd estatus-correos
python -m venv .venv && .venv/bin/pip install -r requirements.txt   # Windows: .venv\Scripts\pip
python app.py --humo
for t in pruebas/test_v*.py; do python -I "$t" || echo "FALLA $t"; done   # crean BD temporales
```

Las pruebas usan BD temporales y no envían correos (Outlook se simula). `test_v31.py` copia el código a una carpeta temporal.
