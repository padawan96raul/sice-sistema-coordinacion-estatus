"""
Gráficas en SVG/HTML generadas en el servidor (sin librerías ni internet).
Paleta categórica validada (orden fijo) y colores de estado reservados.
"""
import html
import math

from markupsafe import Markup

# Paleta categórica (orden fijo, nunca ciclado)
SERIES = ["#257de0", "#f47230", "#00b894", "#f2a600", "#ee7fac", "#008a17", "#6a4ce2", "#ec4647"]
VERDE = "#008a17"      # concluido / cerrado
AQUA = "#00b894"       # resuelto
AMARILLO = "#f2a600"   # en proceso / activo
NARANJA = "#f47230"    # nuevo / abierto
VIOLETA = "#6a4ce2"    # otros estados
PISTA = "#dfe3ea"      # restante / sin datos
SUPERFICIE = "#ffffff"


def _e(t):
    return html.escape(str(t), quote=True)


def dona(segmentos, centro="", subcentro="", tam=190, grosor=28, titulo=""):
    """segmentos: lista de dicts {etiqueta, valor, color}. Devuelve SVG."""
    total = sum(s["valor"] for s in segmentos)
    r = (tam - grosor) / 2
    c = tam / 2
    circ = 2 * math.pi * r
    partes = [f'<svg class="dona" width="{tam}" height="{tam}" viewBox="0 0 {tam} {tam}" role="img" '
              f'aria-label="{_e(titulo or centro)}">',
              f'<circle cx="{c}" cy="{c}" r="{r}" fill="none" stroke="{PISTA}" stroke-width="{grosor}"/>']
    if total > 0:
        visibles = [s for s in segmentos if s["valor"] > 0]
        hueco = 2 if len(visibles) > 1 else 0   # 2px de separación entre segmentos
        acumulado = 0.0
        for s in visibles:
            largo = circ * s["valor"] / total
            trazo = max(largo - hueco, 0.8)
            pct = round(s["valor"] * 100 / total)
            partes.append(
                f'<circle class="seg" cx="{c}" cy="{c}" r="{r}" fill="none" stroke="{s["color"]}" '
                f'stroke-width="{grosor}" stroke-dasharray="{trazo:.2f} {circ - trazo:.2f}" '
                f'stroke-dashoffset="{-acumulado:.2f}" transform="rotate(-90 {c} {c})">'
                f'<title>{_e(s["etiqueta"])}: {s["valor"]} ({pct}%)</title></circle>')
            acumulado += largo
    partes.append(f'<text x="{c}" y="{c + 2}" text-anchor="middle" class="dona-centro">{_e(centro)}</text>')
    if subcentro:
        partes.append(f'<text x="{c}" y="{c + 22}" text-anchor="middle" class="dona-sub">{_e(subcentro)}</text>')
    partes.append("</svg>")
    return Markup("".join(partes))


def barras(items, color=SERIES[0], maximo=8, unidad=""):
    """Lista de medidores horizontales: nombre, barra y cifra por fila.
    items: lista de (etiqueta, valor) ya ordenada; el excedente se agrupa en 'Otros'."""
    if not items:
        return Markup('<p class="muted" style="font-size:13px;margin:0">Sin datos.</p>')
    if len(items) > maximo:
        resto = sum(v for _, v in items[maximo - 1:])
        items = list(items[:maximo - 1]) + [("Otros", resto)]
    tope = max(v for _, v in items) or 1
    total = sum(v for _, v in items) or 1
    filas = []
    for etiqueta, valor in items:
        ancho = max(valor * 100 / tope, 1.5 if valor else 0)
        pct = round(valor * 100 / total)
        filas.append(
            f'<div class="bfila" title="{_e(etiqueta)}: {valor}{unidad} ({pct}%)">'
            f'<span class="bnom">{_e(etiqueta)}</span>'
            f'<span class="bpista"><span class="bbarra" style="width:{ancho:.1f}%;background:{color}"></span></span>'
            f'<span class="bval">{valor}<small> · {pct}%</small></span></div>')
    return Markup('<div class="barras">' + "".join(filas) + "</div>")


def columnas(items, color=SERIES[0], alto=150):
    """Columnas verticales (p. ej. hallazgos detectados por mes). items: [(etiqueta, valor)]."""
    if not items:
        return Markup("")
    ancho_col, sep = 34, 14
    ancho = len(items) * (ancho_col + sep) + sep
    tope = max(v for _, v in items) or 1
    base = alto - 22
    partes = [f'<svg width="{ancho}" height="{alto}" viewBox="0 0 {ancho} {alto}" role="img" aria-label="Detectados por periodo">',
              f'<line x1="0" y1="{base}" x2="{ancho}" y2="{base}" stroke="#e7e7e7"/>']
    for i, (etq, v) in enumerate(items):
        x = sep + i * (ancho_col + sep)
        h = (base - 18) * v / tope
        partes.append(f'<rect x="{x}" y="{base - h:.1f}" width="{ancho_col}" height="{h:.1f}" rx="4" fill="{color}">'
                      f'<title>{_e(etq)}: {v}</title></rect>')
        if h > 0:  # esquinas inferiores rectas (anclado a la base)
            partes.append(f'<rect x="{x}" y="{base - min(h, 4):.1f}" width="{ancho_col}" height="{min(h, 4):.1f}" fill="{color}"/>')
        partes.append(f'<text x="{x + ancho_col / 2}" y="{base - h - 5:.1f}" text-anchor="middle" class="col-val">{v}</text>')
        partes.append(f'<text x="{x + ancho_col / 2}" y="{alto - 6}" text-anchor="middle" class="col-etq">{_e(etq)}</text>')
    partes.append("</svg>")
    return Markup("".join(partes))


def barras_apiladas(filas, estados, maximo=8):
    """Una barra por fila (p. ej. responsable) dividida por estado.
    filas: [(nombre, {estado: n})] ordenadas; estados: [(estado, color)] en el orden de la leyenda."""
    if not filas:
        return Markup('<p class="muted" style="font-size:13px;margin:0">Sin datos.</p>')
    if len(filas) > maximo:
        resto = {}
        for _, c in filas[maximo - 1:]:
            for e, n in c.items():
                resto[e] = resto.get(e, 0) + n
        filas = list(filas[:maximo - 1]) + [("Otros", resto)]
    tope = max(sum(c.values()) for _, c in filas) or 1
    leyenda = "".join(f'<span><i style="background:{col}"></i>{_e(est)}</span>' for est, col in estados)
    html = [f'<div class="apiladas"><div class="apl-leyenda">{leyenda}</div>']
    for nombre, conteo in filas:
        total = sum(conteo.values())
        segs = []
        for est, col in estados:
            n = conteo.get(est, 0)
            if n:
                segs.append(f'<span class="apl-seg" style="width:{n * 100 / tope:.2f}%;background:{col}" '
                            f'title="{_e(nombre)} · {_e(est)}: {n}"></span>')
        detalle = " · ".join(f"{n} {e}" for e, n in conteo.items() if n)
        html.append(f'<div class="apl-fila" title="{_e(nombre)}: {_e(detalle)}"><span class="bnom">{_e(nombre)}</span>'
                    f'<span class="apl-pista">{"".join(segs)}</span><span class="bval">{total}</span></div>')
    html.append("</div>")
    return Markup("".join(html))


# ---------------------------------------------------------------------------
# Imagen PNG de la dona para el correo (Outlook no muestra SVG). Sin librerías.
# ---------------------------------------------------------------------------
import math as _m
import struct as _st
import zlib as _z

import fuente_digitos


def _hex(c):
    c = c.lstrip("#")
    return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4))


def _png(ancho, alto, pix):
    filas = b"".join(b"\x00" + bytes(pix[y * ancho * 3:(y + 1) * ancho * 3]) for y in range(alto))
    ch = lambda t, d: _st.pack(">I", len(d)) + t + d + _st.pack(">I", _z.crc32(t + d) & 0xffffffff)  # noqa: E731
    return (b"\x89PNG\r\n\x1a\n" + ch(b"IHDR", _st.pack(">IIBBBBB", ancho, alto, 8, 2, 0, 0, 0)) +
            ch(b"IDAT", _z.compress(filas, 9)) + ch(b"IEND", b""))


def dona_png(segmentos, centro="", tam=200, grosor=34, fondo="#ffffff", tinta="#1f2933"):
    """Dona como PNG (bytes). segmentos: [{"valor", "color"}]. Centro: número (dígitos, punto y %)."""
    ss = 3                                   # sobremuestreo para bordes suaves
    W = tam * ss
    r_ext, r_int = W / 2 - ss, W / 2 - ss - grosor * ss
    total = sum(s["valor"] for s in segmentos) or 0
    fondo_c, tinta_c = _hex(fondo), _hex(tinta)
    cortes, acum = [], 0.0
    for s in segmentos:
        if s["valor"] > 0:
            acum += s["valor"] / total if total else 0
            cortes.append((acum, _hex(s["color"])))
    hueco = 2 * ss / 2                      # 2 px de separación entre segmentos
    angs = [a for a, _ in cortes][:-1] if len(cortes) > 1 else []
    # texto del centro con la tipografía Inter (máscaras precalculadas)
    alto_t = W * 0.19
    txt = [c for c in str(centro) if c in fuente_digitos.GLIFOS]
    natural = sum(fuente_digitos.GLIFOS[c][0] for c in txt) * alto_t / 150.0 * 1.04
    if natural > r_int * 1.6:                 # que el número quepa dentro del círculo
        alto_t *= r_int * 1.6 / natural
    esc = alto_t / 150.0
    cajas, ancho_t, sep = [], 0.0, alto_t * 0.04
    for c in txt:
        w, h, datos = fuente_digitos.glifo(c)
        cajas.append((ancho_t, w, h, datos))
        ancho_t += w * esc + sep
    ancho_t -= sep if cajas else 0
    x0, y0 = W / 2 - ancho_t / 2, W / 2 - alto_t / 2
    grande = [[0, 0, 0] for _ in range(tam * tam)]
    cx = cy = W / 2
    for py in range(W):
        dy = py + 0.5 - cy
        for px in range(W):
            dx = px + 0.5 - cx
            r = _m.hypot(dx, dy)
            col = fondo_c
            if r_int <= r <= r_ext and total:
                frac = (_m.atan2(dx, -dy) / (2 * _m.pi)) % 1.0
                col = cortes[-1][1]
                for a, c in cortes:
                    if frac <= a:
                        col = c
                        break
                for a in angs:                # separación blanca entre segmentos
                    d = abs(((frac - a + 0.5) % 1.0) - 0.5) * 2 * _m.pi * r
                    if d < hueco:
                        col = fondo_c
                        break
            elif r < r_int and cajas and y0 <= py < y0 + alto_t and x0 <= px < x0 + ancho_t:
                gy = int((py - y0) / esc)
                for ox, w, h, datos in cajas:
                    gx = int((px - x0 - ox) / esc)
                    if 0 <= gx < w and 0 <= gy < h:
                        a = datos[gy * w + gx] / 255.0
                        if a:
                            col = tuple(round(f * (1 - a) + t * a) for f, t in zip(fondo_c, tinta_c))
                        break
            g = grande[(py // ss) * tam + px // ss]
            g[0] += col[0]
            g[1] += col[1]
            g[2] += col[2]
    n = ss * ss
    pix = bytearray()
    for g in grande:
        pix += bytes((g[0] // n, g[1] // n, g[2] // n))
    return _png(tam, tam, pix)
