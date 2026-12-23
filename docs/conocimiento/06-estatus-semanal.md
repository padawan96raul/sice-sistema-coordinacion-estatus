# SICE · Estatus semanal

## Propósito
Capturar el avance de la semana de un proyecto y calcular los porcentajes que van al correo.

## Pantalla
`/avance` (elige proyecto) y `/proyectos/<pid>/avance`: actividades de la semana, ejecución de casos por HU
(manual, pegado de Excel, Excel del sistema o SGMP), avance por etapa, nota y enlaces. Descarga del formato:
`/proyectos/<pid>/avance/formato.xlsx`.

## API
`GET/POST /proyectos/<pid>/avance`; `GET /proyectos/<pid>/avance/formato.xlsx`.

## Datos
`proyectos.avance_json` (ejecución, resumen de actividades y enlaces), `proyectos.nota`, `tareas`
(`estado` en Concluido, En proceso, Pendiente, Bloqueado o Cancelado; `recurrente`), `casos`.
Cálculo en `sice/avance.py` (`calcular_avance`, `estatus_resumen`).

## Reglas
- RN-01: Total = Σ(avance × peso) / Σpeso, con pesos 10/30/60; si Σpeso = 0, promedio simple.
- RN-02: % por fila = min(100, round((E + F) × 100 / Total)).
- RN-03: pendientes vacíos = max(0, Total − E − F).
- RN-04: total por «promedio» de filas con total o por «cp» = Σ(E+F)/ΣTotal.
- RN-05: % Diseño = min(100, TotalCP × 100 / max(identificados, TotalCP)), 2 decimales.
- RN-06 a RN-09: reglas del formato SGMP (No aplica, prioridad de estatus, ID sin descripción, HU desde Observaciones).
- RN-10: una fila inválida rechaza el archivo completo, con hoja, fila y columna.
- «Estatus guardado. Los porcentajes y totales se recalculan solos.»
- «Primero crea un proyecto.»

## Lo que salió bien
Las reglas de cálculo están en funciones puras y tienen prueba propia (`test_v413_reglas.py`).

## Retos
El formato SGMP oficial no se incluye (DU-03): su estructura se dedujo del lector.

## Pendientes
DU-03: conseguir la plantilla oficial `SGMP_PC_DA_DisEjePbaQA` sin datos de proyecto.

## Relacionados
`07-correo-y-envio.md`, `docs/qa/matriz-cobertura-v4.13.md`, `03_FORMATOS_DOCUMENTOS/LEEME.md`.
