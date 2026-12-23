---
name: validar-formato-ejecucion
description: "[propuesto] Valida un Excel de ejecución de casos de prueba (formato del sistema o SGMP_PC_DA_DisEjePbaQA) con las reglas del sistema antes de cargarlo. Úsala cuando recibas un .xlsx/.csv de ejecución."
---
# Validar formato de ejecución

Estado: **[propuesto]**.

1. Ejecuta `python 05_HERRAMIENTAS/validar_formato_excel.py ARCHIVO --json`.
2. Si `ok` es falso, devuelve la lista de errores tal cual (hoja, fila, columna). No corrijas el archivo sin permiso.
3. Si `ok` es verdadero, reporta: origen, filas por HU (total, exitosos, fallidos, pendientes) e `identificados` (CP por diseñar).
4. Calcula y reporta el % Diseño con RN-05 y el % Ejecución con RN-02/RN-04.

Criterios completos: `03_FORMATOS_DOCUMENTOS/LEEME.md` (DOC-02 y DOC-03).
Límites: solo lectura; el archivo completo se rechaza si una fila falla (RN-10).
