"""Métricas de un proyecto: hallazgos, casos, tareas y avance (F-039).

Extraído de app.py en la v4.13 (reestructura con los lineamientos del marketplace imss).
app.py reexporta estos nombres: el código y las pruebas que usan `app.<nombre>` no cambian.
"""
import re
from collections import Counter, OrderedDict

import graficas

from .ajustes import MESES, conjunto, leer_config
from .texto import estado_es, orden_severidad, porcentaje


# Métricas de un proyecto
# ==========================================================================
def metricas(con, pid, cfg=None):
    cfg = cfg or leer_config(con)
    cerrados = conjunto(cfg.get("tfs_estados_cerrados"))
    casos = con.execute("SELECT * FROM casos WHERE proyecto_id=? ORDER BY orden, id", (pid,)).fetchall()
    tareas = con.execute("SELECT * FROM tareas WHERE proyecto_id=? ORDER BY orden, id", (pid,)).fetchall()
    hall = con.execute("SELECT * FROM tfs_items WHERE proyecto_id=? AND tipo='hallazgo'",
                       (pid,)).fetchall()
    cp_i = sum(c["identificados"] or 0 for c in casos)
    cp_d = sum(c["disenados"] or 0 for c in casos)
    abiertos = [h for h in hall if (h["estado"] or "").strip().lower() not in cerrados]
    abiertos.sort(key=lambda h: (orden_severidad(h["severidad"]), str(h["tfs_id"] or "").zfill(12)))
    sev = {}
    for h in hall:
        clave = h["severidad"] or "Sin criticidad"
        d = sev.setdefault(clave, {"severidad": clave, "abiertos": 0, "cerrados": 0})
        if (h["estado"] or "").strip().lower() in cerrados:
            d["cerrados"] += 1
        else:
            d["abiertos"] += 1
    por_sev = sorted(sev.values(), key=lambda d: orden_severidad(d["severidad"]))
    for d in por_sev:
        d["total"] = d["abiertos"] + d["cerrados"]
    est = Counter(estado_es(t["estado"]) or "Sin estado" for t in tareas)
    return {
        "cp_identificados": cp_i, "cp_disenados": cp_d, "avance_cp": porcentaje(cp_d, cp_i),
        "tareas_estado": est, "tareas_total": len(tareas),
        "hallazgos_total": len(hall), "hallazgos_abiertos": len(abiertos),
        "hallazgos_cerrados": len(hall) - len(abiertos),
        "abiertos": abiertos, "por_severidad": por_sev,
    }


ETAPA_RE = re.compile(r"^\W*(PF|UAT|QA|SIT|PI|PU|PR|PROD|DEV|PRUEBAS?\s+FUNCIONALES)\b", re.I)
ESTADOS_ACTIVOS = {"active", "activo", "in progress", "en progreso", "en proceso", "committed", "doing",
                   "en revisión", "en revision", "reopened", "reabierto", "abierto", "open"}
ESTADOS_NUEVOS = {"new", "nuevo", "proposed", "propuesto", "to do", "por hacer", "pendiente"}


def color_estado(estado, cerrados):
    s = (estado or "").strip().lower()
    if s in cerrados:
        return graficas.AQUA if ("resol" in s or "resuel" in s) else graficas.VERDE
    if s in ESTADOS_ACTIVOS:
        return graficas.AMARILLO
    if s in ESTADOS_NUEVOS:
        return graficas.NARANJA
    return graficas.VIOLETA


def _conteo(valores):
    """Conteo de mayor a menor; los grupos 'Sin …' siempre al final."""
    return sorted(Counter(valores).items(), key=lambda kv: (kv[0].startswith("Sin "), -kv[1], kv[0]))


def analisis_proyecto(con, p, cfg=None):
    """Datos para el dashboard por proyecto (HU, hallazgos y tareas)."""
    cfg = cfg or leer_config(con)
    cerrados = conjunto(cfg.get("tfs_estados_cerrados"))
    pid = p["id"]
    m = metricas(con, pid, cfg)
    hus = con.execute("SELECT * FROM tfs_items WHERE proyecto_id=? AND tipo='hu'", (pid,)).fetchall()
    hall = con.execute("SELECT * FROM tfs_items WHERE proyecto_id=? AND tipo='hallazgo' ORDER BY tfs_id",
                       (pid,)).fetchall()

    # Avance: HU si hay; si no, casos de prueba; si no, tareas
    if hus:
        hechas = sum(1 for h in hus if (h["estado"] or "").strip().lower() in cerrados)
        avance = {"fuente": "Historias de usuario (HU)", "hechas": hechas, "total": len(hus),
                  "et_hechas": "HU concluidas", "et_pend": "HU no concluidas",
                  "por_estado": _conteo([h["estado"] or "Sin estado" for h in hus])}
    elif m["cp_identificados"]:
        avance = {"fuente": "Casos de prueba diseñados", "hechas": m["cp_disenados"],
                  "total": m["cp_identificados"], "et_hechas": "CP diseñados", "et_pend": "CP pendientes",
                  "por_estado": []}
    else:
        avance = {"fuente": "Tareas del estatus", "hechas": m["tareas_estado"].get("Concluido", 0),
                  "total": m["tareas_total"], "et_hechas": "Tareas concluidas", "et_pend": "Tareas no concluidas",
                  "por_estado": _conteo([estado_es(t) for t in m["tareas_estado"].elements()])}
    avance["pct"] = porcentaje(avance["hechas"], avance["total"])
    avance["dona"] = graficas.dona(
        [{"etiqueta": avance["et_hechas"], "valor": avance["hechas"], "color": graficas.VERDE},
         {"etiqueta": avance["et_pend"], "valor": avance["total"] - avance["hechas"], "color": graficas.PISTA}],
        centro=f"{avance['pct']}%", subcentro=f"{avance['hechas']} de {avance['total']}", titulo="Avance")

    # Hallazgos
    excluir = {x.lower() for x in (p["nombre"], p["tfs_proyecto"] or "") if x}
    etiquetas, etapas, meses = [], [], []
    for h in hall:
        tags = [t.strip() for t in (h["etiquetas"] or "").split(";") if t.strip()]
        tags = [t for t in tags if t.lower() not in excluir]
        etiquetas += tags or ["Sin etiqueta"]
        mt = ETAPA_RE.match(h["titulo"] or "")
        etapas.append(mt.group(1).upper().replace("PRUEBAS FUNCIONALES", "PF") if mt else "Sin etapa")
        if (h["creado"] or "")[:7].count("-") == 1:
            meses.append(h["creado"][:7])
    por_estado = _conteo([h["estado"] or "Sin estado" for h in hall])
    segs = [{"etiqueta": e, "valor": n, "color": color_estado(e, cerrados)} for e, n in por_estado]
    # Estado por responsable (abiertos primero en la leyenda)
    orden_est = sorted([e for e, _ in por_estado], key=lambda e: (e.lower() in cerrados, e))
    resp = OrderedDict()
    for h in hall:
        r = (h["asignado"] or "").strip() or "Sin asignar"
        resp.setdefault(r, Counter())[h["estado"] or "Sin estado"] += 1
    filas_resp = sorted(resp.items(), key=lambda kv: (kv[0] == "Sin asignar",
                         -sum(n for e, n in kv[1].items() if e.lower() not in cerrados), -sum(kv[1].values()), kv[0]))
    tabla_resp = [{"nombre": r, "abiertos": sum(n for e, n in c.items() if e.lower() not in cerrados),
                   "cerrados": sum(n for e, n in c.items() if e.lower() in cerrados), "total": sum(c.values())}
                  for r, c in filas_resp]
    abiertos = m["hallazgos_abiertos"]
    hallazgos = {
        "total": len(hall), "abiertos": abiertos, "cerrados": len(hall) - abiertos,
        "pct_cerrados": porcentaje(len(hall) - abiertos, len(hall)),
        "por_estado": [dict(s, pct=porcentaje(s["valor"], len(hall))) for s in segs],
        "dona": graficas.dona(segs, centro=str(len(hall)), subcentro="hallazgos", titulo="Hallazgos por estado"),
        "categorias": graficas.barras(_conteo(etiquetas), color=graficas.SERIES[0]),
        "responsables": graficas.barras(_conteo([h["asignado"] or "Sin asignar" for h in hall]),
                                        color=graficas.SERIES[6]),
        "severidad": graficas.barras(
            sorted(Counter(h["severidad"] for h in hall if h["severidad"]).items(),
                   key=lambda kv: orden_severidad(kv[0])), color=graficas.SERIES[7]),
        "hay_severidad": any(h["severidad"] for h in hall),
        "etapas": graficas.barras(_conteo(etapas), color=graficas.SERIES[1]),
        "hay_etapas": any(e != "Sin etapa" for e in etapas),
        "meses": graficas.columnas([(f"{MESES[int(k[5:7]) - 1][:3]} {k[2:4]}", v)
                                    for k, v in sorted(Counter(meses).items())][-12:]),
        "hay_meses": bool(meses),
        "lista": hall,
        "abiertos_lista": m["abiertos"],
        "hay_responsables": any((h["asignado"] or "").strip() for h in hall),
        "responsables_estado": graficas.barras_apiladas(
            filas_resp, [(e, color_estado(e, cerrados)) for e in orden_est]),
        "tabla_responsables": tabla_resp,
    }
    return {"m": m, "avance": avance, "hallazgos": hallazgos, "cerrados": cerrados}
