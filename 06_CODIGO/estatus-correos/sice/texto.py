"""Utilidades de texto: fechas, semanas, porcentajes y estados.

Extraído de app.py en la v4.13 (reestructura con los lineamientos del marketplace imss).
app.py reexporta estos nombres: el código y las pruebas que usan `app.<nombre>` no cambian.
"""
import html
import re
from datetime import timedelta

from markupsafe import Markup

from .ajustes import MESES


# Utilidades de texto
# ==========================================================================
def fecha_larga(d):
    return f"{d.day} de {MESES[d.month - 1]} de {d.year}"


def lunes_de(d):
    return d - timedelta(days=d.weekday())


def texto_semana(d):
    lunes = lunes_de(d)
    viernes = lunes + timedelta(days=4)
    if lunes.month == viernes.month:
        return f"del {lunes.day} al {viernes.day} de {MESES[viernes.month - 1]}"
    return (f"del {lunes.day} de {MESES[lunes.month - 1]} al "
            f"{viernes.day} de {MESES[viernes.month - 1]}")


def saludo_para(proyecto, momento):
    s = proyecto["saludo"] or "auto"
    if s != "auto":
        return s
    if momento.hour < 12:
        return "Buenos días"
    if momento.hour < 19:
        return "Buenas tardes"
    return "Buenas noches"


def rellenar(texto, ctx):
    """Sustituye {campo} por su valor; deja intactos los campos desconocidos."""
    return re.sub(r"\{(\w+)\}", lambda m: str(ctx.get(m.group(1), m.group(0))), texto or "")


def a_html(texto, ctx):
    """Texto plano -> HTML seguro. Saltos de línea = <br>; líneas que empiezan
    con '- ' o '• ' se convierten en viñetas."""
    lineas = rellenar(texto, ctx).replace("\r\n", "\n").split("\n")
    salida, parrafo, lista = [], [], []

    def volcar_parrafo():
        if parrafo:
            salida.append("<br>".join(parrafo))
            parrafo.clear()

    def volcar_lista():
        if lista:
            items = "".join(f"<li>{x}</li>" for x in lista)
            salida.append(f'<ul style="margin:0 0 0 22px;padding:0;">{items}</ul>')
            lista.clear()

    for linea in lineas:
        s = linea.strip()
        if s[:2] in ("- ", "• ", "* "):
            volcar_parrafo()
            lista.append(html.escape(s[2:].strip()))
        else:
            volcar_lista()
            parrafo.append(html.escape(linea))
    volcar_parrafo()
    volcar_lista()
    return Markup("".join(salida))


def porcentaje(parte, total):
    return round(parte * 100 / total) if total else 0


PALABRAS_SEVERIDAD = {"critica": 1, "critical": 1, "bloqueante": 1, "blocker": 1, "alta": 2, "high": 2,
                      "mayor": 2, "major": 2, "media": 3, "medium": 3, "moderada": 3, "baja": 4,
                      "low": 4, "menor": 4, "minor": 4, "cosmetica": 5, "trivial": 5}


def orden_severidad(s):
    m = re.match(r"\s*(\d+)", s or "")
    if m:
        return int(m.group(1))
    palabra = re.sub(r"[^a-z]", "", (s or "").lower().replace("í", "i").replace("é", "e"))
    return PALABRAS_SEVERIDAD.get(palabra, 9)


def estado_es(estado):
    s = (estado or "").strip().lower()
    if s in {"closed", "done", "resolved", "cerrado", "resuelto", "terminado", "completado",
             "completed", "finalizado", "hecho", "concluido", "atendido", "corregido", "validado"}:
        return "Concluido"
    if s in {"active", "in progress", "committed", "activo", "en progreso", "en proceso",
             "doing", "abierto", "open", "en curso"}:
        return "En proceso"
    if s in {"new", "to do", "nuevo", "proposed", "propuesto", "pendiente", "por hacer",
             "approved", "aprobado"}:
        return "Pendiente"
    if s in {"removed", "eliminado", "cancelado"}:
        return "Cancelado"
    return estado or ""


def sparkline(valores, ancho=150, alto=34, color="#1f3a75", sufijo=""):
    vals = [v for v in valores if v is not None]
    if len(vals) < 2:
        return Markup('<span class="muted" style="font-size:12px">Sin historial aún</span>')
    mn, mx = min(vals), max(vals)
    rango = (mx - mn) or 1
    paso = ancho / (len(vals) - 1)
    pts = " ".join(f"{i * paso:.1f},{alto - 4 - (v - mn) * (alto - 8) / rango:.1f}"
                   for i, v in enumerate(vals))
    ux, uy = pts.split(" ")[-1].split(",")
    return Markup(
        f'<svg width="{ancho}" height="{alto}" viewBox="-2 0 {ancho + 4} {alto}" role="img" '
        f'aria-label="Tendencia: {", ".join(str(v) for v in vals)}">'
        f'<polyline fill="none" stroke="{color}" stroke-width="2" stroke-linejoin="round" '
        f'stroke-linecap="round" points="{pts}"/><circle cx="{ux}" cy="{uy}" r="3" fill="{color}"/>'
        f'<title>{" → ".join(f"{v}{sufijo}" for v in vals)}</title></svg>')
