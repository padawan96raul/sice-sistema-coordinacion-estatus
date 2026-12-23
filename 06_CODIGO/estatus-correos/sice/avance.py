"""Avance de ejecución, resumen de actividades y enlaces (F-021 a F-029, RN-01 a RN-09).

Extraído de app.py en la v4.13 (reestructura con los lineamientos del marketplace imss).
app.py reexporta estos nombres: el código y las pruebas que usan `app.<nombre>` no cambian.
"""
import json
import re
from itertools import zip_longest

from .ajustes import DIAS, lista_dias
from .texto import fecha_larga, texto_semana


# Avance de ejecución, resumen de actividades y enlaces (v2.8)
# ==========================================================================
TITULO_RESUMEN_DEFAULT = "Resumen Diario de Actividades y Avance (Estatus reportado al PM)"
RECORDATORIO_DEFAULT = ("** Recuerda que para consultar en TFS:\n"
                        "* Debes contar con Usuario y Contraseña Metro\n"
                        "* Debes estar dado de alta en el Proyecto\n"
                        "* En caso de que no estés dado de alta, solicitar al Líder Técnico del Proyecto el alta en TFS")
ENLACE_SHAREPOINT_TEXTO = ("Para el detalle de la documentación del proyecto (casos de prueba, evidencias y "
                           "entregables), consultar el enlace de SharePoint:")
RE_SHAREPOINT = re.compile(r"sharepoint", re.I)
ENLACES_DEFAULT = [
    "Para mayor detalle de los issues y/o gráficas del Sprint actual, consultar el enlace:",
    "En caso de que se requiera el detalle de los issues y/o gráficas de todos los Sprint del Proyecto, "
    "consultar el enlace:",
    ENLACE_SHAREPOINT_TEXTO,
]
ACTIVIDADES_DEFAULT = [
    {"nombre": "Análisis de Prototipo/HU/CU/Requerimiento", "avance": 0, "peso": 10, "fuente": "manual"},
    {"nombre": "Diseño de casos de prueba", "avance": 0, "peso": 30, "fuente": "diseno"},
    {"nombre": "Ejecución de pruebas", "avance": 0, "peso": 60, "fuente": "ejecucion"},
]
OBSERVACIONES_FRECUENTES = ["Issues abiertos", "Ya no aplica.", "NA", "Se eliminó del backlog",
                            "No se cuenta con diseño.", "Pendiente de validación", "Pendientes casos de prueba de token"]


def _num(v, defecto=0.0):
    try:
        return float(str(v).replace("%", "").replace(",", ".").strip())
    except (TypeError, ValueError):
        return defecto


def _ent(v):
    return max(0, int(round(_num(v))))


def leer_avance(p):
    try:
        d = json.loads(p["avance_json"] or "{}")
    except (ValueError, TypeError, KeyError, IndexError):
        d = {}
    d.setdefault("titulo", "")
    d.setdefault("ejecucion", {"mostrar": True, "modo_total": "promedio", "filas": []})
    d.setdefault("resumen", {"mostrar": True, "titulo": TITULO_RESUMEN_DEFAULT, "actividades": []})
    d.setdefault("enlaces", {"mostrar": True, "lista": [], "recordatorio": RECORDATORIO_DEFAULT})
    if not d.get("diseno_auto_v48"):  # v4.8: el Diseño pasa a calcularse con la sección 3 (una sola vez)
        for a in d["resumen"].get("actividades") or []:
            if a.get("fuente", "manual") == "manual" and re.search(r"dise[nñ]o", a.get("nombre") or "", re.I):
                a["fuente"] = "diseno"
        d["diseno_auto_v48"] = True
    return d


def calcular_avance(p, m=None):
    """Calcula % por fila, totales, avance de actividades y % total a reportar."""
    d = leer_avance(p)
    ej = d["ejecucion"]
    filas = []
    for f in ej.get("filas") or []:
        total, exi, fal = _ent(f.get("total")), _ent(f.get("exitosos")), _ent(f.get("fallidos"))
        pend = f.get("pendientes")
        pend = _ent(pend) if str(pend if pend is not None else "").strip() != "" else max(0, total - exi - fal)
        pct = min(100, round((exi + fal) * 100 / total)) if total else 0
        filas.append({"nombre": f.get("nombre", ""), "total": total, "exitosos": exi, "fallidos": fal,
                      "pendientes": pend, "pct": pct, "obs": f.get("obs", "")})
    con_total = [f for f in filas if f["total"]]
    tot = {k: sum(f[k] for f in filas) for k in ("total", "exitosos", "fallidos", "pendientes")}
    if ej.get("modo_total") == "cp":
        tot["pct"] = min(100, round((tot["exitosos"] + tot["fallidos"]) * 100 / tot["total"])) if tot["total"] else 0
    else:
        tot["pct"] = round(sum(f["pct"] for f in con_total) / len(con_total)) if con_total else 0
    ident = _ent(ej.get("identificados")) if str(ej.get("identificados") or "").strip() else 0
    tot["identificados"] = max(ident, tot["total"]) if ident else tot["total"]
    tot["diseno"] = round(min(100.0, tot["total"] * 100 / tot["identificados"]), 2) if tot["identificados"] else 0
    acts = []
    for a in (d["resumen"].get("actividades") or ACTIVIDADES_DEFAULT):
        fuente = a.get("fuente", "manual")
        av = _num(a.get("avance"))
        if fuente == "ejecucion" and filas:
            av = tot["pct"]
        elif fuente == "diseno" and filas:
            av = tot["diseno"]
        acts.append({"nombre": a.get("nombre", ""), "avance": av, "peso": _num(a.get("peso"), 0), "fuente": fuente})
    peso = sum(a["peso"] for a in acts)
    total_rep = (sum(a["avance"] * a["peso"] for a in acts) / peso) if peso else \
        (sum(a["avance"] for a in acts) / len(acts) if acts else 0)
    enl = []
    for e in d["enlaces"].get("lista") or []:
        texto, url = (e.get("texto") or "").strip(), (e.get("url") or "").strip()
        if not (texto or url) or (not url and RE_SHAREPOINT.search(texto)):
            continue  # la fila de SharePoint sin enlace capturado no se envía
        antes, _, despues = texto.partition("{enlace}") if "{enlace}" in texto else (texto, "", "")
        enl.append({"texto": texto, "url": url, "antes": antes.rstrip(), "despues": despues.strip()})
    return {
        "titulo": d.get("titulo", ""),
        "ejecucion": {"mostrar": bool(ej.get("mostrar", True)) and bool(filas), "filas": filas, "tot": tot,
                      "modo_total": ej.get("modo_total", "promedio")},
        "resumen": {"mostrar": bool(d["resumen"].get("mostrar", True)) and bool(d["resumen"].get("actividades")),
                    "titulo": d["resumen"].get("titulo", TITULO_RESUMEN_DEFAULT), "actividades": acts,
                    "total": total_rep},
        "enlaces": {"mostrar": bool(d["enlaces"].get("mostrar", True)) and bool(enl), "lista": enl,
                    "recordatorio": (d["enlaces"].get("recordatorio", "") if enl else "").replace("{enlace}", "")},
    }


RE_ANALISIS = re.compile(r"an[aá]lisis", re.I)
RE_DISENO = re.compile(r"dise[nñ]o", re.I)


def estatus_resumen(p, m=None):
    """Análisis %, Diseño %, Ejecución % y Total reportado del estatus de un proyecto."""
    d = leer_avance(p)
    calc = calcular_avance(p, m)
    capturado = bool(d["resumen"].get("actividades")) or bool(calc["ejecucion"]["filas"])
    acts = calc["resumen"]["actividades"]
    def buscar(rx):
        for a in acts:
            if rx.search(a["nombre"] or ""):
                return round(a["avance"], 2)
        return None
    ejec = calc["ejecucion"]["tot"]["pct"] if calc["ejecucion"]["filas"] else None
    if ejec is None:
        ejec = next((round(a["avance"], 2) for a in acts if a["fuente"] == "ejecucion"), None)
    return {"capturado": capturado, "analisis": buscar(RE_ANALISIS) if capturado else None,
            "diseno": buscar(RE_DISENO) if capturado else None, "ejecucion": ejec if capturado else None,
            "total": round(calc["resumen"]["total"], 2) if capturado else None,
            "titulo": calc["titulo"]}


def enlaces_para_form(p):
    """Bloque de enlaces con textos predeterminados si aún no se ha capturado (inicia desactivado)."""
    guardado = None
    try:
        guardado = json.loads(p["avance_json"] or "{}").get("enlaces") if p else None
    except (KeyError, IndexError, TypeError, ValueError):
        guardado = None
    enl = dict(guardado) if guardado else {"mostrar": False}
    if not enl.get("lista"):
        enl["lista"] = [{"texto": t, "url": ""} for t in ENLACES_DEFAULT]
    elif not any(RE_SHAREPOINT.search((x.get("texto") or "") + (x.get("url") or "")) for x in enl["lista"]):
        enl["lista"] = list(enl["lista"]) + [{"texto": ENLACE_SHAREPOINT_TEXTO, "url": ""}]
    if not (enl.get("recordatorio") or "").strip():
        enl["recordatorio"] = RECORDATORIO_DEFAULT
    enl["mostrar"] = bool(enl.get("mostrar"))
    return enl


def guardar_enlaces(con, pid, f, suf=""):
    """Guarda solo el bloque de enlaces dentro de avance_json (desde Editar o Actualización rápida)."""
    if not f.get("l_presente" + suf):
        return
    p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone()
    d = leer_avance(p)
    d["enlaces"] = {
        "mostrar": bool(f.get("l_mostrar" + suf)),
        "lista": [{"texto": t.strip(), "url": u.strip()}
                  for t, u in zip_longest(f.getlist("l_texto" + suf), f.getlist("l_url" + suf), fillvalue="")
                  if (t or "").strip() or (u or "").strip()],
        "recordatorio": f.get("recordatorio" + suf, RECORDATORIO_DEFAULT),
    }
    con.execute("UPDATE proyectos SET avance_json=? WHERE id=?", (json.dumps(d, ensure_ascii=False), pid))


def fmt_pct(v):
    """98 -> '98', 98.8 -> '98.80' (como se reporta al PM)."""
    v = float(v or 0)
    return str(int(v)) if v == int(v) else f"{v:.2f}"


# --------------------------------------------------------------------------
# Horario de dailys
# --------------------------------------------------------------------------
HORAS_DAILY = [f"{h:02d}:{m:02d}" for h in range(7, 21) for m in (0, 15, 30, 45)]


def hora_12(hhmm):
    h, m = (int(x) for x in hhmm.split(":"))
    return f"{(h % 12) or 12}:{m:02d} {'AM' if h < 12 else 'PM'}"


def texto_horario(ini, fin):
    return f"{hora_12(ini)} - {hora_12(fin)}"


def leer_horario(texto):
    """'11:00 AM- 11:30 AM', '10:00 a 10:30', '16:00-16:30 h' → ('11:00', '11:30') o None."""
    horas = re.findall(r"(\d{1,2})[:.](\d{2})\s*(a\.?\s?m\.?|p\.?\s?m\.?)?", texto or "", re.I)
    if len(horas) < 2:
        return None
    res = []
    for h, m, ap in horas[:2]:
        h = int(h)
        ap = (ap or "").lower().replace(".", "").replace(" ", "")
        if ap == "pm" and h < 12:
            h += 12
        elif ap == "am" and h == 12:
            h = 0
        if h > 23 or int(m) > 59:
            return None
        res.append(f"{h:02d}:{int(m):02d}")
    return tuple(res)


def texto_dias_daily(dias):
    """'0,1,2,3,4' → 'De lunes a viernes'; '0,2,4' → 'Lunes, miércoles y viernes'."""
    sel = sorted(set(lista_dias(dias if dias is not None else "0,1,2,3,4")))
    if not sel:
        return ""
    nombres = [DIAS[i].lower() for i in sel]
    if len(sel) > 2 and sel == list(range(sel[0], sel[-1] + 1)):
        return f"De {nombres[0]} a {nombres[-1]}"
    if len(sel) == 1:
        return f"Los {nombres[0]}" if sel[0] < 5 else f"Los {nombres[0]}s"
    t = ", ".join(nombres[:-1]) + (" y " if not nombres[-1].startswith(("i", "hi")) else " e ") + nombres[-1]
    return t[0].upper() + t[1:]


def contexto_marcadores(p, u, m, momento):
    return {
        "destinatario": p["destinatario_nombre"] or "",
        "proyecto": p["nombre"],
        "horario": p["horario"] or "",
        "dias_daily": texto_dias_daily(p["dias_daily"] if "dias_daily" in p.keys() else None),
        "fecha": fecha_larga(momento.date()),
        "semana": texto_semana(momento.date()),
        "remitente": u["nombre"] if u else "",
        "cp_identificados": m["cp_identificados"], "cp_disenados": m["cp_disenados"],
        "avance_cp": m["avance_cp"],
        "hallazgos_total": m["hallazgos_total"], "hallazgos_abiertos": m["hallazgos_abiertos"],
        "hallazgos_cerrados": m["hallazgos_cerrados"],
        "tareas_concluidas": m["tareas_estado"].get("Concluido", 0),
        "tareas_en_proceso": m["tareas_estado"].get("En proceso", 0),
    }


MARCADORES = ["destinatario", "proyecto", "horario", "dias_daily", "fecha", "semana", "remitente",
              "avance_cp", "cp_disenados", "cp_identificados", "hallazgos_abiertos",
              "hallazgos_cerrados", "hallazgos_total", "tareas_concluidas", "tareas_en_proceso"]
