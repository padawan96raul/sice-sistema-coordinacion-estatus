---
name: consolidar-equipo
description: "[propuesto] Revisa la carpeta compartida del equipo y produce alertas para el jefe de área: operativos sin publicar, correos sin cambios, envíos próximos sin actualizar e incidencias críticas. Úsala antes del resumen o a diario."
---
# Consolidar el equipo

Estado: **[propuesto]**.

1. Ejecuta `python 05_HERRAMIENTAS/alertas_equipo.py CARPETA_DEL_EQUIPO --json`.
2. Ordena el reporte: sin publicar (>26 h, RN-16), enviados sin cambios y próximos sin cambios (RN-15), incidencias críticas.
3. Propón al jefe un mensaje por operativo afectado. No lo envíes sin aprobación.
4. Si hace falta el detalle, abre «Equipo» y «Dashboard» en el sistema con la cuenta del jefe.

Formato de entrada: `02_FORMATOS_JSON/esquemas/estado_operativo.schema.json`.
Límites: solo lectura de la carpeta; no modifiques `estado.json`.
