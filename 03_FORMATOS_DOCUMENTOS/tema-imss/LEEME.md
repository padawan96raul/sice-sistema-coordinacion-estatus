# Tema visual IMSS (Cartillas · Receta colectiva V2)

Origen: `tema.css` y `componentes.css` entregados por el usuario (copias sin cambios en esta carpeta).

## Cómo se aplicó

| Dónde | Archivo | Qué hace |
|---|---|---|
| Sistema Flask | `06_CODIGO/estatus-correos/static/css/tema-imss.css` | Se carga al final en `templates/base.html`. |
| Versión HTML | `06_CODIGO/version-html/index.html` | El mismo CSS va en un `<style>` al final del `<head>`. |

`tema-imss.css` = tema original (sin las reglas que chocan) + un puente que pasa los colores, la fuente y los efectos del tema a las clases del sistema.

- Fuente Noto Sans incrustada (400 y 600).
- Barra guinda «IMSS · SICE» fija arriba (`--app`).
- Encabezado blanco con línea dorada, botones verdes `#077A54` con esquinas de 8 px.
- Etiquetas de estado con punto: verde (ok), amarillo (aviso), rojo (error), azul (info).
- Tarjetas con franja de encabezado, avisos tipo banner, pie guinda.
- Modo oscuro automático según el sistema operativo (`prefers-color-scheme`) o `data-theme`.

## Reglas del tema que no se cargan tal cual

Chocan con clases que el sistema ya usa con otro significado. Su aspecto se aplica en el puente a la clase equivalente.

| Regla original | Choque | Equivalente en el sistema |
|---|---|---|
| `.et` (etiqueta con punto) | `.et` es el rótulo de los indicadores | `.chip` |
| `.sec>h2:first-child` (franja) | `.sec` es el botón secundario | `.tarjeta>h2:first-child` |
| `.kpi>div`, `.kpi b`, `.kpi span` | Dividiría cada indicador en tarjetas | `.kpi` |
| `.aviso` (aviso flotante) | `.chip.aviso` es la etiqueta amarilla | `.toast` sin cambio |
| `.vac` | Sin uso | — |

## Qué no cambia

- El correo de estatus y el resumen del equipo conservan sus estilos en línea (regla RN-23): el tema es solo para el sistema.
- La estructura, los textos y el funcionamiento de las pantallas.

Para volver al aspecto anterior en Flask: quitar el `<link>` de `tema-imss.css` en `templates/base.html`.
