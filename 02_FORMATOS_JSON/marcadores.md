# Lenguaje de marcadores y convenciones de texto

Fuente: `app.py` (`MARCADORES`, `contexto_marcadores`, `rellenar`, `a_html`, `texto_semana`, `texto_dias_daily`).

## Marcadores `{nombre}`

Se reemplazan en asunto, introducción, actividades, observaciones, nota, cierre y firma. Un marcador desconocido queda igual.

| Marcador | Valor | Ejemplo ficticio |
|---|---|---|
| `{destinatario}` | Nombre del destinatario | Ing. Sofía Ramírez |
| `{proyecto}` | Nombre del proyecto | Receta Colectiva |
| `{horario}` | Horario de la daily | 10:00 AM - 10:30 AM |
| `{dias_daily}` | Días de la daily en texto | De lunes a viernes |
| `{fecha}` | Fecha larga del envío | 9 de diciembre de 2026 |
| `{semana}` | Semana laboral | del 7 al 11 de diciembre |
| `{remitente}` | Nombre del remitente | Raúl Ávalos (demo) |
| `{avance_cp}` | % de CP diseñados | 85 |
| `{cp_disenados}` / `{cp_identificados}` | Conteo de CP | 80 / 96 |
| `{hallazgos_abiertos}` / `{hallazgos_cerrados}` / `{hallazgos_total}` | Conteo de hallazgos | 3 / 3 / 6 |
| `{tareas_concluidas}` / `{tareas_en_proceso}` | Conteo de actividades | 2 / 1 |
| `{enlace}` | Solo en textos de enlaces: posición del hipervínculo | — |

## Convenciones

| Convención | Regla |
|---|---|
| Viñetas | Línea que empieza con `- `, `• ` o `* ` → elemento de lista en el correo. |
| Frases rápidas | Una por línea; `\n` = salto de línea dentro de la frase. |
| Días | `0`=lunes … `6`=domingo, separados por coma (`dias_envio`, `dias_daily`, `resumen_dias`). |
| Horas | `HH:MM` 24 h (`hora_envio`); en el correo se muestran como `h:MM AM/PM`. |
| Semana | Fecha ISO del lunes (`estatus_semanal.semana`). |
| Dashboards | Una línea por dashboard: `Título | URL` o solo URL. |
| Patrones de archivo | Comodines separados por `;` (ej. `*hallazgo*; *bug*`). |
| Estados de actividad | Concluido, En proceso, Pendiente, Bloqueado, Cancelado. |
| Resultados de caso | Exitoso, Fallido, Pendiente, No aplica (acepta sinónimos: passed, failed, n/a…). |
| Copias de correo publicadas | `AAAAMMDD_HHMMSS__<slug proyecto>__<estado>.html`. |
| Saludo | `auto`: <12 h «Buenos días», <19 h «Buenas tardes», si no «Buenas noches». |
