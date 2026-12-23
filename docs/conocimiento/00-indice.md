# SICE · Índice del conocimiento del Sistema de Coordinación de Estatus

Paquete con el estándar de `doc-conocimiento-de-sistema` (`imss-documentacion`). Fuente de verdad: el código
de `06_CODIGO/estatus-correos` (v4.13). El MD maestro (`01_PROCESO/MD_MAESTRO_Sistema_Correos_Estatus.md`)
**se conserva sin mover**: lo citan las skills de `imss-qa`, y sus IDs (PR, F, RN, DU) se usan aquí.

## Qué es

Aplicación local que cada analista de pruebas QA (operativo) corre en su PC. Arma y envía cada semana el
correo de estatus de sus proyectos por su Outlook, con el avance calculado (análisis, diseño, ejecución) y
los hallazgos de TFS, y publica su estado en una carpeta compartida para que el jefe de área vea a todo el
equipo y reciba un resumen.

## Datos clave

| Dato | Valor |
|---|---|
| Siglas | SICE |
| Versión | 4.13 |
| Stack | Python 3.10+, Flask 3, Jinja, SQLite (`estatus.db`), una instalación por PC |
| Roles | `operativo`, `jefe` |
| Integraciones | Outlook clásico (COM), TFS con usuario de Windows, OCR de Windows, carpeta compartida |
| Rutas web | 46 (`app.py`) · Tablas: 15 |
| Pruebas | 13 scripts de regresión con pytest y 18 casos de Robot Framework sobre la demostración |

## Qué ficha leer

| Tema | Ficha | Procesos |
|---|---|---|
| Instalar, arrancar y estructura del código | `01-arquitectura-y-ejecucion.md` | PR-01 |
| Inicio de sesión, cuentas y roles | `02-acceso-y-cuentas.md` | PR-02 |
| Configuración de envío, equipo y TFS | `03-configuracion.md` | PR-03 |
| Alta y edición de proyectos, agenda y equipo del proyecto | `04-proyectos.md` | PR-04 |
| Datos de TFS (consulta, dashboards, archivos, OCR) | `05-datos-tfs.md` | PR-05 |
| Captura del estatus semanal y cálculo del avance | `06-estatus-semanal.md` | PR-06 |
| Correo: armado, vista previa, envío, programador e historial | `07-correo-y-envio.md` | PR-07, PR-08 |
| Equipo del jefe: publicación, vistas, alertas y resumen | `08-equipo-jefe.md` | PR-09, PR-10 |
| Limpiar, deshacer, duplicar y pausar | `09-mantenimiento.md` | PR-11 |
| Guía, evaluación y demostración | `10-guia-y-demostracion.md` | PR-12 |
| Pantallas anteriores que siguen activas | `11-pantallas-anteriores.md` | PR-13 |
| Base de datos | `12-base-de-datos.md` | — |
| Lecciones aprendidas | `99-lecciones-aprendidas.md` | — |

Documentos relacionados: `docs/qa/matriz-cobertura-v4.13.md`, `docs/ux/revision-accesibilidad-v4.13.md`,
`docs/adr/` y `docs/migracion/`.
