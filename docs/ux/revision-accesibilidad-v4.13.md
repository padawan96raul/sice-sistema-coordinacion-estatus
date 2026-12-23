# Revisión de accesibilidad y estilos · v4.12 → v4.13

Fecha: 17/12/2026 · Skill de referencia: `ux-revision-accesibilidad` (`imss-ux`).
Método: la demostración (puerto 5001, datos ficticios) con Chromium y **axe-core 4** (reglas WCAG 2 A y AA)
en 12 pantallas: 8 del operativo y 4 del jefe. Evidencia: `axe-antes-v4.12.json` y `axe-despues-v4.13.json`.

## Resultado automático

| Regla axe | Impacto | Antes (v4.12) | Después (v4.13) | Corrección |
|---|---|---|---|---|
| `color-contrast` | Grave | En las 12 pantallas: número de versión junto a la marca con `opacity:.7` | 0 | Clase `.marca-version` con `color:var(--sec)` en `componentes.css` |
| `label` | Crítico | 39 campos en 4 pantallas: el `<label>` existía, pero sin asociar a su control | 0 | `aria-label` con el mismo texto visible (51 campos en 10 plantillas, más las filas de avance y enlaces) |
| `select-name` | Crítico | 8 listas sin nombre accesible | 0 | Igual |
| `frame-title` | Grave | El iframe de la vista previa no tenía título | 0 | `title="Vista previa del correo de estatus"` |

Comparación pixel a pixel antes y después: solo cambian el número de versión, rutas temporales y horas
de la demostración. **No hay cambio visual.**

## No verificable con herramienta (requiere prueba manual)

| Punto | Estado |
|---|---|
| Orden y visibilidad del foco con teclado en cada pantalla | No verificable: probar con Tab |
| Lector de pantalla (NVDA) en el flujo completo de captura y envío | No verificable |
| Mensajes de error del Excel anunciados al lector | No verificable |
| Modo oscuro (DU-15) | No revisado: axe corrió en modo claro |

## Estilos en línea (RN-23): pendiente de diseño

RN-23 pide estilos en el sistema y en línea solo en el correo. Las plantillas de correo (`correo*.html`)
cumplen. **En las pantallas quedan unos 260 atributos `style` en 28 plantillas** (162 combinaciones
distintas; 27 llevan valores de Jinja, como el ancho de las barras, y esos sí deben quedarse). Las que más
tienen: `importar.html` (27), `dashboard.html` (23), `configuracion.html` (21) y `avance.html` (17).

No se convirtieron en clases generadas una por una: eso pasa el problema al CSS sin mejorarlo. La salida
correcta es definir con quien es dueño del diseño qué componentes de Cartillas sustituyen esos ajustes
(espaciados, filas de campos, tarjetas) y aplicarlos por pantalla. **[POR DEFINIR]: dueño de diseño y prioridad.**

## Capas de CSS (U1)

`tema-imss.css` (Cartillas) se carga al final y sobrescribe `tokens.css`, `componentes.css` y
`pantallas.css`. Funciona, pero hay dos sistemas de diseño superpuestos. Retirar la capa anterior es la
misma tarea de diseño de arriba.
