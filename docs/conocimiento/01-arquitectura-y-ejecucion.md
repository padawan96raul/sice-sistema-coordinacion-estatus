# SICE · Arquitectura y ejecución

## Propósito
Cómo se instala, arranca y verifica el sistema, y dónde vive cada pieza del código.

## Pantalla
No aplica. El servidor abre el navegador en `/dashboard` al arrancar (sin `ESTATUS_NO_NAVEGADOR=1`).

## API
No hay API para otros sistemas: las 46 rutas son pantallas y descargas de la propia aplicación (ver cada ficha).
Servicios internos (MD maestro §5B): servidor Flask en 127.0.0.1:5000 (SV-01), demostración en :5001 (SV-05),
programador cada 30 s (SV-03) y publicador cada 10 min (SV-04), los dos como hilos del mismo proceso.

## Datos
`estatus.db` junto a `app.py` (o `demo/demo.db` en la demostración). Variables de ambiente, por nombre:
`ESTATUS_DB` (ruta de la base), `ESTATUS_DEMO` (1 = demostración), `ESTATUS_SECRET` (clave de sesión; si
falta, se genera una por instalación), `ESTATUS_NO_NAVEGADOR`, `ESTATUS_CLAVE_DEMO`.
La dirección es fija, 127.0.0.1 (RN-20); `ESTATUS_HOST` se retiró y, si se define, se ignora con aviso.

Código (`06_CODIGO/estatus-correos`):

| Pieza | Archivo |
|---|---|
| Rutas, correo, TFS, envío, programador, cuentas y vistas | `app.py` |
| Configuración por omisión y lectura de `config` | `sice/ajustes.py` |
| Fechas, semanas, porcentajes y estados | `sice/texto.py` |
| Métricas del proyecto | `sice/metricas.py` |
| Avance, actividades y enlaces (RN-01 a RN-05) | `sice/avance.py` |
| Outlook, TFS, OCR | `outlook.py`, `tfs.py` (clase base), `tfs_windows.py`, `ocr.py` |
| Excel del sistema y SGMP | `formato_excel.py`, `importacion.py` |
| Carpeta del equipo | `equipo.py` |
| Gráficas SVG | `graficas.py` |
| Humo y demostración | `humo.py`, `demo.py` |

## Reglas
- «Mantén esta ventana abierta para que los envíos automáticos se realicen.» (consola al arrancar).
- Pruebas de humo: `python app.py --humo` revisa base, correos, lector de TFS, programador y Outlook sin
  enviar ni modificar; resultado «OK · avisos · fallas».
- RN-20: solo escucha en 127.0.0.1 (ver Pendientes).

## Lo que salió bien
- Arranque de un clic (`iniciar.bat`): crea `.venv` e instala lo necesario la primera vez.
- La migración del esquema hace respaldo antes de tocar la base (`estatus.respaldo-<fecha>.db`).
- Una sola dependencia en producción (Flask).

## Retos
- `app.py` creció a 4,345 líneas. En la 4.13 salieron 4 módulos a `sice/` (−524 líneas). El resto lee
  `SALIDA` y `ADJUNTOS`, que las pruebas cambian después de importar, y separarlo requiere ajustar las pruebas primero.
- `iniciar.bat` instala dependencias solo la primera vez: una dependencia nueva no llega a PCs ya instaladas.

## Pendientes
- ~~`ESTATUS_HOST` permite escuchar fuera de 127.0.0.1~~: corregido el 18/12/2026, con prueba (`test_v413_rn20_rn24.py`).
- Separar las rutas en módulos por proceso (cuentas, equipo, proyectos, correo).
- `iniciar.bat` debería reinstalar cuando cambie `requirements.txt`.

## Relacionados
`12-base-de-datos.md`, `07-correo-y-envio.md`, `docs/adr/ADR-0001-aplicacion-local-ahora-migracion-planeada.md`.
