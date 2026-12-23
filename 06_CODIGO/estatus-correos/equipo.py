"""
Estatus del equipo: el sistema de cada operativo publica su avance en una carpeta
compartida (OneDrive / SharePoint / red) y el jefe de área lo consolida.

Estructura de la carpeta del equipo:
  <carpeta>/<operativo>/estado.json        estatus actual (proyectos, avance, sprint, incidencias, envíos)
  <carpeta>/<operativo>/img/*.png          dashboards de TFS capturados
  <carpeta>/<operativo>/correos/*.html     copia de cada correo de estatus enviado (con sus imágenes)

Cada archivo se escribe completo en un temporal y luego se reemplaza, para que OneDrive
nunca sincronice un archivo a medias.
"""
import base64
import hashlib
import json
import os
import re
import shutil
from collections import Counter
from datetime import datetime, timedelta

FORMATO = 1
MAX_CORREOS_POR_PROYECTO = 15
MAX_ABIERTOS = 40


def slug(texto):
    s = re.sub(r"[^\w.-]+", "_", (texto or "").strip().lower(), flags=re.UNICODE).strip("._")
    return s[:60] or "operativo"


def carpeta_operativo(carpeta, correo):
    return os.path.join(carpeta, slug((correo or "").split("@")[0]))


def _escribir(ruta, datos):
    os.makedirs(os.path.dirname(ruta), exist_ok=True)
    tmp = ruta + ".tmp"
    with open(tmp, "wb") as fh:
        fh.write(datos if isinstance(datos, bytes) else datos.encode("utf-8"))
    os.replace(tmp, ruta)


def sprint_de(con, p, av):
    """Sprint o ciclo del proyecto: el capturado > iteración de TFS más frecuente > título del avance."""
    try:
        manual = (p["sprint_actual"] or "").strip()
    except (IndexError, KeyError):
        manual = ""
    if manual:
        return manual
    its = [r["iteracion"] for r in con.execute(
        "SELECT iteracion FROM tfs_items WHERE proyecto_id=? AND COALESCE(iteracion,'')<>''", (p["id"],))]
    if its:
        ruta = Counter(its).most_common(1)[0][0]
        return ruta.replace("/", "\\").split("\\")[-1].strip() or ruta
    titulo = (av.get("titulo") or "").strip()
    m = re.search(r"\(([^)]*(sprint|ciclo|fase|iteraci)[^)]*)\)", titulo, re.I)
    if m:
        return m.group(1).strip()
    return titulo or "Sin sprint"


# --------------------------------------------------------------------------
# Lado operativo: publicar
# --------------------------------------------------------------------------
def construir_estados(A):
    """Un estado por operativo (remitente) con todos sus proyectos."""
    con = A.conectar()
    try:
        cfg = A.leer_config(con)
        cerrados = A.conjunto(cfg.get("tfs_estados_cerrados"))
        usuarios = con.execute("SELECT * FROM usuarios ORDER BY nombre").fetchall()
        hist = con.execute("SELECT * FROM historial ORDER BY fecha DESC, id DESC LIMIT 400").fetchall()
        estados = []
        for u in usuarios:
            proyectos = []
            for p in con.execute("SELECT * FROM proyectos WHERE usuario_id=? ORDER BY nombre", (u["id"],)):
                m = A.metricas(con, p["id"], cfg)
                a = A.analisis_proyecto(con, p, cfg)
                calc = A.calcular_avance(p, m)
                sprint = sprint_de(con, p, calc)
                hall = con.execute("SELECT * FROM tfs_items WHERE proyecto_id=? AND tipo='hallazgo'",
                                   (p["id"],)).fetchall()
                por_estado = Counter(h["estado"] or "Sin estado" for h in hall)
                por_resp = {}
                for h in hall:
                    r = (h["asignado"] or "").strip() or "Sin asignar"
                    d = por_resp.setdefault(r, {"abiertos": 0, "cerrados": 0})
                    d["cerrados" if (h["estado"] or "").strip().lower() in cerrados else "abiertos"] += 1
                semanas = [dict(semana=s["semana"], avance_cp=s["avance_cp"], abiertos=s["hallazgos_abiertos"],
                                total=s["hallazgos_total"])
                           for s in con.execute("SELECT * FROM estatus_semanal WHERE proyecto_id=? "
                                                "ORDER BY semana DESC LIMIT 12", (p["id"],))][::-1]
                prox = A.proximo_envio(p) if p["activo"] else None
                ctx = A.contexto_marcadores(p, u, m, datetime.now())  # el jefe ve el texto tal como sale en el correo
                tareas = [dict(descripcion=A.rellenar(t["descripcion"] or "", ctx), estado=t["estado"] or "",
                               obs=A.rellenar(t["observaciones"] or "", ctx))
                          for t in con.execute("SELECT * FROM tareas WHERE proyecto_id=? ORDER BY orden, id", (p["id"],))]
                casos = [dict(nombre=c["nombre"] or "", identificados=c["identificados"] or 0, disenados=c["disenados"] or 0)
                         for c in con.execute("SELECT * FROM casos WHERE proyecto_id=? ORDER BY orden, id", (p["id"],))]
                hus = [dict(titulo=h["titulo"] or "", estado=h["estado"] or "")
                       for h in con.execute("SELECT * FROM tfs_items WHERE proyecto_id=? AND tipo='hu' ORDER BY tfs_id",
                                            (p["id"],))][:300]
                proyectos.append({
                    "id": p["id"], "nombre": p["nombre"], "activo": bool(p["activo"]),
                    "destinatario": p["destinatario_nombre"] or "", "para": p["para"] or "",
                    "dias_envio": p["dias_envio"] or "", "hora_envio": p["hora_envio"] or "",
                    "proximo_envio": prox.strftime("%Y-%m-%d %H:%M") if prox else None,
                    "ultimo_envio": p["ultimo_envio"], "sprint": sprint, "tfs_enlace": p["tfs_enlace"] or "",
                    "avance": {"pct": a["avance"]["pct"], "fuente": a["avance"]["fuente"],
                               "hechas": a["avance"]["hechas"], "total": a["avance"]["total"],
                               "cp_pct": m["avance_cp"], "cp_disenados": m["cp_disenados"],
                               "cp_identificados": m["cp_identificados"],
                               "ejecucion_pct": calc["ejecucion"]["tot"]["pct"] if calc["ejecucion"]["filas"] else None,
                               "total_reportar": round(calc["resumen"]["total"], 2) if calc["resumen"]["mostrar"] else None},
                    "tareas": {"total": m["tareas_total"], "por_estado": dict(m["tareas_estado"])},
                    "incidencias": {
                        "total": m["hallazgos_total"], "abiertas": m["hallazgos_abiertos"],
                        "cerradas": m["hallazgos_cerrados"], "por_estado": dict(por_estado),
                        "por_responsable": por_resp,
                        "abiertas_lista": [dict(id=h["tfs_id"], titulo=h["titulo"], estado=h["estado"],
                                                asignado=h["asignado"] or "", severidad=h["severidad"] or "",
                                                creado=(h["creado"] or "")[:10], url=h["url"] or "")
                                           for h in m["abiertos"][:MAX_ABIERTOS]],
                    },
                    "semanas": semanas,
                    "estatus": A.estatus_resumen(p, m),
                    "tareas": tareas, "casos": casos, "hus": hus,
                    "ejecucion_filas": calc["ejecucion"]["filas"] if calc["ejecucion"]["mostrar"] or calc["ejecucion"]["filas"] else [],
                    "items": [dict(id=h["tfs_id"], titulo=h["titulo"] or "", estado=h["estado"] or "",
                                   asignado=h["asignado"] or "", severidad=h["severidad"] or "", area=h["area"] or "",
                                   creado=(h["creado"] or "")[:10], url=h["url"] or "") for h in hall][:500],
                    "dashboards": [{"titulo": t, "url": url, "imagen": f"{p['id']}_{i + 1}.png", "ruta": r}
                                   for i, (t, url, r) in enumerate(A.dashboards_capturados(p))],
                    "tfs_actualizado": p["tfs_ultima_sync"],
                    "sin_actualizar": bool(p["huella_envio"]) and A.huella_estatus(con, p["id"]) == p["huella_envio"],
                    "equipo": [dict(nombre=i["nombre"], correo=i["correo"], lider=bool(i["lider"]))
                               for i in A.integrantes_de(con, p["id"])]
                              or [dict(nombre=u["nombre"], correo=u["correo"], lider=True)],
                })
            ids = {pp["id"] for pp in proyectos}
            envios = [dict(fecha=h["fecha"], proyecto=h["proyecto_nombre"], origen=h["origen"], estado=h["estado"],
                           asunto=h["asunto"], destinatarios=h["destinatarios"], sin_cambios=bool(h["sin_cambios"]))
                      for h in hist if h["proyecto_id"] in ids][:60]
            estados.append({"formato": FORMATO, "version": A.VERSION,
                            "generado": datetime.now().strftime("%Y-%m-%d %H:%M"),
                            "operativo": {"nombre": u["nombre"], "correo": u["correo"]},
                            "proyectos": proyectos, "envios": envios})
        return estados
    finally:
        con.close()


_PUBLICADO = {}  # destino -> (huella del contenido, momento)


def publicar(A, carpeta, forzar=False):
    """Escribe el estado de cada operativo de este equipo de cómputo. Devuelve (ok, mensaje).
    Solo reescribe si algo cambió, o si pasó una hora (para que el jefe vea que sigue activo)."""
    if not carpeta:
        return False, "No hay carpeta del equipo configurada."
    if not os.path.isdir(carpeta):
        return False, f"No encuentro la carpeta del equipo «{carpeta}»."
    estados = construir_estados(A)
    if not estados:
        return False, "No hay remitentes registrados en este equipo; no hay nada que publicar."
    escritos = 0
    for e in estados:
        dest = carpeta_operativo(carpeta, e["operativo"]["correo"])
        imagenes = []
        for p in e["proyectos"]:
            for dsh in p["dashboards"]:
                ruta = dsh.pop("ruta")
                if os.path.exists(ruta):
                    imagenes.append((ruta, os.path.join(dest, "img", dsh["imagen"])))
                    dsh["mtime"] = int(os.path.getmtime(ruta))
        cuerpo = {k: v for k, v in e.items() if k != "generado"}
        huella = hashlib.sha256(json.dumps(cuerpo, ensure_ascii=False, sort_keys=True,
                                           default=str).encode()).hexdigest()
        previa = _PUBLICADO.get(dest)
        ahora = datetime.now()
        if (not forzar and previa and previa[0] == huella and ahora - previa[1] < timedelta(hours=1)
                and os.path.exists(os.path.join(dest, "estado.json"))):
            continue
        for origen, destino in imagenes:
            if not os.path.exists(destino) or os.path.getmtime(destino) < os.path.getmtime(origen):
                with open(origen, "rb") as fh:
                    _escribir(destino, fh.read())
        _escribir(os.path.join(dest, "estado.json"), json.dumps(e, ensure_ascii=False, indent=1, default=str))
        _PUBLICADO[dest] = (huella, ahora)
        escritos += 1
    nombres = ", ".join(e["operativo"]["nombre"] for e in estados)
    if not escritos:
        return True, f"Sin cambios desde la última publicación ({nombres})."
    return True, f"Estatus publicado: {nombres}."


def guardar_correo(carpeta, correo_operativo, proyecto, momento, html, incrustadas, estado):
    """Copia del correo enviado, con sus imágenes dentro del HTML, para que el jefe lo vea igual."""
    if not carpeta or not os.path.isdir(carpeta):
        return None
    for im in incrustadas or []:
        if f"cid:{im['cid']}" in html and os.path.exists(im["ruta"]):
            with open(im["ruta"], "rb") as fh:
                datos = fh.read()
            tipo = "png" if datos[:4] == b"\x89PNG" else "jpeg"
            html = html.replace(f"cid:{im['cid']}", f"data:image/{tipo};base64," + base64.b64encode(datos).decode())
    dest = os.path.join(carpeta_operativo(carpeta, correo_operativo), "correos")
    nombre = f"{momento:%Y%m%d_%H%M%S}__{slug(proyecto)}__{slug(estado)}.html"
    _escribir(os.path.join(dest, nombre), html)
    propios = sorted(f for f in os.listdir(dest) if f"__{slug(proyecto)}__" in f and f.endswith(".html"))
    for viejo in propios[:-MAX_CORREOS_POR_PROYECTO]:
        try:
            os.remove(os.path.join(dest, viejo))
        except OSError:
            pass
    return nombre


# --------------------------------------------------------------------------
# Lado jefe de área: leer
# --------------------------------------------------------------------------
def leer_equipo(carpeta):
    """Lista de estados publicados [(clave_carpeta, estado)], con aviso de antigüedad."""
    salida = []
    if not carpeta or not os.path.isdir(carpeta):
        return salida
    for nombre in sorted(os.listdir(carpeta)):
        ruta = os.path.join(carpeta, nombre, "estado.json")
        if not os.path.isfile(ruta):
            continue
        try:
            with open(ruta, encoding="utf-8") as fh:
                e = json.load(fh)
        except (OSError, ValueError):
            continue
        e["clave"] = nombre
        try:
            edad = datetime.now() - datetime.strptime(e.get("generado", ""), "%Y-%m-%d %H:%M")
        except ValueError:
            edad = timedelta(days=999)
        e["horas_sin_publicar"] = round(edad.total_seconds() / 3600, 1)
        e["desactualizado"] = edad > timedelta(hours=26)
        correos_dir = os.path.join(carpeta, nombre, "correos")
        e["correos"] = sorted((f for f in os.listdir(correos_dir) if f.endswith(".html")), reverse=True) \
            if os.path.isdir(correos_dir) else []
        salida.append((nombre, e))
    return salida


def describir_correo(nombre_archivo, estado_op=None):
    """'20261207_160005__sirep__enviado.html' -> dict(fecha, proyecto, estado)."""
    partes = nombre_archivo[:-5].split("__")
    nombres = {slug(p["nombre"]): p["nombre"] for p in (estado_op or {}).get("proyectos", [])}
    try:
        fecha = datetime.strptime(partes[0], "%Y%m%d_%H%M%S").strftime("%Y-%m-%d %H:%M")
    except (ValueError, IndexError):
        fecha = ""
    clave = partes[1] if len(partes) > 1 else ""
    estado = partes[2] if len(partes) > 2 else ""
    return {"archivo": nombre_archivo, "fecha": fecha, "proyecto": nombres.get(clave, clave.replace("_", " ")),
            "estado": estado.replace("_", " ")}


def ruta_segura(carpeta, *partes):
    """Une rutas dentro de la carpeta del equipo sin permitir salirse de ella."""
    base = os.path.realpath(carpeta)
    ruta = os.path.realpath(os.path.join(base, *partes))
    if not ruta.startswith(base + os.sep):
        raise ValueError("Ruta fuera de la carpeta del equipo")
    return ruta
