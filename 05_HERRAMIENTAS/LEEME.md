# 05 · Herramientas de apoyo

Requieren Python 3.10+. Usan el código de `06_CODIGO/estatus-correos` (o `--codigo RUTA`). Ninguna envía correos ni modifica datos del sistema.

| ID | Script | Para qué | Ejemplo |
|---|---|---|---|
| HR-05 | validar_formato_excel.py [propuesto] | Valida un Excel de ejecución (sistema o SGMP) | `python validar_formato_excel.py ../02_FORMATOS_JSON/ejemplos/sgmp_diseno_ejecucion.ejemplo.xlsx` |
| HR-06 | normalizar_tfs.py [propuesto] | Export de TFS → JSON normalizado | `python normalizar_tfs.py ../02_FORMATOS_JSON/ejemplos/tfs_hallazgos.ejemplo.csv` |
| HR-07 | alertas_equipo.py [propuesto] | Alertas desde la carpeta del equipo | `python alertas_equipo.py RUTA_CARPETA_EQUIPO` |
| HR-08 | validar_paquete.py [propuesto] | Secretos, JSON, esquemas, cobertura del MD | `python validar_paquete.py ..` (`jsonschema` opcional) |
| HR-14 | generar_icono_sice.py | Genera el icono de SICE en `static/img/` (requiere Pillow) | `python generar_icono_sice.py` |
| — | _comun.py | Localiza el código del sistema | (interno) |

Herramientas del propio aplicativo (en 06_CODIGO): `humo.py` (HR-01), `iniciar.bat`/`iniciar.sh` (HR-02), `demo.bat` (HR-03), `pruebas_humo.bat` (HR-04), `pruebas/test_v*.py` (HR-09), `crear_acceso_directo.bat` (HR-13).
