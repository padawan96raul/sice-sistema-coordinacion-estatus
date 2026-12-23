"""
SICE · Sistema de Coordinación de Estatus  ·  versión 2.0
-----------------------------------------------------
Aplicación web local para registrar usuarios y proyectos, generar el estatus
semanal (con datos de TFS / Azure DevOps) y enviarlo automáticamente por correo
institucional el día y la hora configurados. Incluye dashboard, actualización
rápida y catálogo de frases.

Ejecutar:  python app.py   y abrir  http://127.0.0.1:5000
"""
import base64
import html
import json
import os
import re
import secrets
import shutil
import sys
import sqlite3
import ssl
import threading
import time
import webbrowser
from collections import Counter, OrderedDict
from itertools import zip_longest
from datetime import datetime, timedelta
from email import policy as politica_correo
from email.message import EmailMessage
from email.utils import formatdate, getaddresses, make_msgid

from flask import (Flask, Response, abort, flash, g, redirect, render_template,
                   jsonify, request, session, url_for)
from werkzeug.security import check_password_hash, generate_password_hash
from markupsafe import Markup

from importacion import (PATRONES_DEFAULT, ErrorImportacion, buscar_en_carpeta,
                         importar)
import equipo
import formato_excel
import graficas
import demo
import humo
import ocr
import outlook
import tfs_windows
from tfs import ClienteTFS, ErrorTFS
# Módulos separados en la v4.13; se reexportan para que `app.<nombre>` siga funcionando.
from sice.ajustes import (  # noqa: E402,F401
    DEMO, DIAS, MESES, CONFIG_DEFAULT, leer_config, lista_dias, conjunto)
from sice.texto import (  # noqa: E402,F401
    fecha_larga, lunes_de, texto_semana, saludo_para, rellenar, a_html, porcentaje, PALABRAS_SEVERIDAD, orden_severidad, estado_es, sparkline)
from sice.metricas import (  # noqa: E402,F401
    metricas, ETAPA_RE, ESTADOS_ACTIVOS, ESTADOS_NUEVOS, color_estado, _conteo, analisis_proyecto)
from sice.avance import (  # noqa: E402,F401
    TITULO_RESUMEN_DEFAULT, RECORDATORIO_DEFAULT, ENLACE_SHAREPOINT_TEXTO, RE_SHAREPOINT, ENLACES_DEFAULT, ACTIVIDADES_DEFAULT, OBSERVACIONES_FRECUENTES, _num, _ent, leer_avance, calcular_avance, RE_ANALISIS, RE_DISENO, estatus_resumen, enlaces_para_form, guardar_enlaces, fmt_pct, HORAS_DAILY, hora_12, texto_horario, leer_horario, texto_dias_daily, contexto_marcadores, MARCADORES)

VERSION = "4.13"
BASE = os.path.dirname(os.path.abspath(__file__))
# Demostración: base de datos y archivos aparte, nunca se envía nada ni se consulta TFS
DIR_DATOS = os.path.join(BASE, "demo") if DEMO else BASE
if DEMO:
    os.makedirs(DIR_DATOS, exist_ok=True)
DB_PATH = os.environ.get("ESTATUS_DB") or os.path.join(DIR_DATOS, "demo.db" if DEMO else "estatus.db")
SALIDA = os.path.join(DIR_DATOS, "salida")
ADJUNTOS = os.path.join(DIR_DATOS, "adjuntos")
PUERTO_DEMO = 5001
CID_TFS = "estatus_tfs"
CID_DONA = "estado_hallazgos"
INTERVALO_REVISION = 30  # segundos entre cada revisión del programador

ESTADOS = ["Concluido", "En proceso", "Pendiente", "Bloqueado", "Cancelado"]
SALUDOS = ["auto", "Buenos días", "Buenas tardes", "Buenas noches"]
AGRUPACIONES = OrderedDict([
    ("area", "Último nivel del Area Path"),
    ("tag", "Primera etiqueta (Tag)"),
    ("titulo", "Prefijo del título (texto antes de ' - ' o ':')"),
])

TITULO_CP_DEFAULT = "HU / CU / Módulo / Funcionalidad"
TITULO_CP_ANTERIOR = "Nombre del (de la) < HU / CU / Módulo / Funcionalidad >"
ASUNTO_DEFAULT = "Estatus del proyecto {proyecto} - Semana {semana}"
INTRO_DEFAULT = ("Por este medio compartimos las actividades realizadas esta "
                 "semana para el proyecto de {proyecto}")
CIERRE_DEFAULT = ("Quedo atenta a tus comentarios para cualquier duda.\n\n"
                  "De antemano gracias por tu atención.")
FIRMA_DEFAULT = "Saludos\n{remitente}"
ESTADOS_DISENADO_DEFAULT = "Ready, Closed, Listo, Cerrado, Diseñado, Design Complete"
WIQL_EJEMPLO = ("SELECT [System.Id] FROM WorkItems WHERE [System.TeamProject] = @project "
                "AND [System.WorkItemType] = 'Bug' AND [System.AreaPath] UNDER 'MiProyecto\\Modulo'")

TAREAS_EJEMPLO = [
    ("Asistencia a Dailys toda la semana", "Concluido",
     "{dias_daily}\nHorario de {horario}", 1),
    ("UX", "Concluido", "Se entregó prototipo\n- Visor {proyecto}", 0),
    ("Diseño de casos prueba", "En proceso",
     "Se realiza diseño de casos prueba de acuerdo con el prototipo, no se "
     "entregó backlog ni documento de requerimientos", 0),
]

FRASES_DEFAULT = {
    "tarea": [
        "Asistencia a Dailys toda la semana", "Diseño de casos prueba",
        "Ejecución de casos prueba", "Reporte y seguimiento de hallazgos",
        "Pruebas de regresión", "Revisión de documentación / requerimientos",
        "Validación de liberación", "UX",
    ],
    "observacion": [
        "{dias_daily}\\nHorario de {horario}",
        "Se entregó prototipo",
        "Avance de casos prueba: {cp_disenados} de {cp_identificados} ({avance_cp}%)",
        "Hallazgos abiertos en TFS: {hallazgos_abiertos} de {hallazgos_total}",
        "En espera de liberación por parte de desarrollo",
        "No se entregó backlog ni documento de requerimientos",
        "Sin bloqueos",
    ],
    "nota": [
        "se espera a las liberaciones parciales y demos para realizar validaciones de {proyecto}.",
        "Avance general de casos prueba {avance_cp}%; hallazgos abiertos {hallazgos_abiertos} de {hallazgos_total} registrados en TFS.",
        "no se tienen fechas de liberación confirmadas.",
    ],
}

ESQUEMA = """
CREATE TABLE IF NOT EXISTS config (clave TEXT PRIMARY KEY, valor TEXT);
CREATE TABLE IF NOT EXISTS usuarios (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nombre TEXT NOT NULL, correo TEXT NOT NULL, firma TEXT
);
CREATE TABLE IF NOT EXISTS proyectos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    usuario_id INTEGER NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
    nombre TEXT NOT NULL, destinatario_nombre TEXT, para TEXT NOT NULL, cc TEXT,
    asunto TEXT, saludo TEXT DEFAULT 'auto', intro TEXT, horario TEXT, dias_daily TEXT DEFAULT '0,1,2,3,4', huella_envio TEXT, titulo_cp TEXT,
    nota TEXT, cierre TEXT, dias_envio TEXT DEFAULT '3', hora_envio TEXT DEFAULT '18:00',
    activo INTEGER DEFAULT 1, ultimo_envio TEXT,
    tfs_proyecto TEXT, tfs_q_hallazgos TEXT, tfs_q_tareas TEXT, tfs_q_casos TEXT,
    tfs_casos_agrupar TEXT DEFAULT 'area', tfs_estados_disenado TEXT,
    tfs_sync_antes INTEGER DEFAULT 1, incluir_hallazgos INTEGER DEFAULT 1,
    limpiar_concluidas INTEGER DEFAULT 0, tfs_ultima_sync TEXT, tfs_error TEXT,
    import_carpeta TEXT, import_pat_hallazgo TEXT, import_pat_tarea TEXT, import_pat_caso TEXT,
    import_pat_hu TEXT,
    tfs_importaciones TEXT, tfs_imagen TEXT, tfs_imagen_fecha TEXT, avance_json TEXT, tfs_enlace TEXT,
    tfs_dashboards TEXT, tfs_consulta_url TEXT, tfs_dash_fecha TEXT, sprint_actual TEXT
);
CREATE TABLE IF NOT EXISTS tareas (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    proyecto_id INTEGER NOT NULL REFERENCES proyectos(id) ON DELETE CASCADE,
    orden INTEGER, descripcion TEXT, estado TEXT, observaciones TEXT,
    origen TEXT DEFAULT 'manual', tfs_id INTEGER, recurrente INTEGER DEFAULT 0
);
CREATE TABLE IF NOT EXISTS casos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    proyecto_id INTEGER NOT NULL REFERENCES proyectos(id) ON DELETE CASCADE,
    orden INTEGER, nombre TEXT, identificados INTEGER DEFAULT 0, disenados INTEGER DEFAULT 0,
    origen TEXT DEFAULT 'manual'
);
CREATE TABLE IF NOT EXISTS historial (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    proyecto_id INTEGER, proyecto_nombre TEXT, fecha TEXT, origen TEXT,
    destinatarios TEXT, asunto TEXT, estado TEXT, detalle TEXT, sin_cambios INTEGER DEFAULT 0
);
CREATE TABLE IF NOT EXISTS tfs_items (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    proyecto_id INTEGER NOT NULL REFERENCES proyectos(id) ON DELETE CASCADE,
    tipo TEXT, tfs_id INTEGER, titulo TEXT, tipo_wi TEXT, estado TEXT, asignado TEXT,
    severidad TEXT, prioridad TEXT, area TEXT, etiquetas TEXT, creado TEXT,
    modificado TEXT, url TEXT, iteracion TEXT
);
CREATE TABLE IF NOT EXISTS estatus_semanal (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    proyecto_id INTEGER NOT NULL REFERENCES proyectos(id) ON DELETE CASCADE,
    semana TEXT, fecha TEXT, cp_identificados INTEGER, cp_disenados INTEGER,
    avance_cp INTEGER, hallazgos_abiertos INTEGER, hallazgos_total INTEGER,
    tareas_json TEXT, casos_json TEXT, nota TEXT,
    UNIQUE(proyecto_id, semana)
);
CREATE TABLE IF NOT EXISTS cuentas (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    usuario TEXT NOT NULL UNIQUE COLLATE NOCASE, nombre TEXT NOT NULL, correo TEXT,
    rol TEXT NOT NULL DEFAULT 'operativo', hash TEXT NOT NULL, activo INTEGER DEFAULT 1,
    creado TEXT, ultimo_acceso TEXT, intentos INTEGER DEFAULT 0, bloqueado_hasta TEXT,
    cambiar_clave INTEGER DEFAULT 0, usuario_id INTEGER, pendiente INTEGER DEFAULT 0
);
CREATE TABLE IF NOT EXISTS restablecimientos (
    id INTEGER PRIMARY KEY AUTOINCREMENT, cuenta_id INTEGER NOT NULL, token_hash TEXT NOT NULL,
    creado TEXT, expira TEXT, usado INTEGER DEFAULT 0
);
CREATE TABLE IF NOT EXISTS respaldos (
    id INTEGER PRIMARY KEY AUTOINCREMENT, proyecto_id INTEGER, tipo TEXT, fecha TEXT, datos TEXT
);
CREATE TABLE IF NOT EXISTS evaluaciones (
    id INTEGER PRIMARY KEY AUTOINCREMENT, pantalla TEXT, opinion TEXT, comentario TEXT,
    cuenta TEXT, fecha TEXT
);
CREATE TABLE IF NOT EXISTS frases (
    id INTEGER PRIMARY KEY AUTOINCREMENT, tipo TEXT, texto TEXT, orden INTEGER
);
CREATE TABLE IF NOT EXISTS agenda (
    id INTEGER PRIMARY KEY AUTOINCREMENT, nombre TEXT NOT NULL, correo TEXT NOT NULL, puesto TEXT, creado TEXT
);
CREATE UNIQUE INDEX IF NOT EXISTS agenda_correo ON agenda(correo COLLATE NOCASE);
CREATE TABLE IF NOT EXISTS integrantes (
    id INTEGER PRIMARY KEY AUTOINCREMENT, proyecto_id INTEGER NOT NULL, nombre TEXT, correo TEXT NOT NULL,
    lider INTEGER DEFAULT 0, copia INTEGER DEFAULT 1
);
"""

# Columnas que guardaban credenciales (SMTP y token de TFS). Desde la 4.13 se eliminan de la base:
# el envío es solo por Outlook y TFS se lee con el usuario de Windows (RN-21, regla común 3 de imss-base).
COLUMNAS_RETIRADAS = {"usuarios": ["smtp_usuario", "smtp_password", "tfs_pat"]}
CONFIG_RETIRADA = ["smtp_host", "smtp_puerto", "smtp_seguridad"]

# Columnas que se agregan a una base de datos de la versión 1.x
MIGRACIONES = {
    "proyectos": [
        ("dias_daily", "TEXT DEFAULT '0,1,2,3,4'"), ("huella_envio", "TEXT"),
        ("tfs_proyecto", "TEXT"), ("tfs_q_hallazgos", "TEXT"), ("tfs_q_tareas", "TEXT"),
        ("tfs_q_casos", "TEXT"), ("tfs_casos_agrupar", "TEXT DEFAULT 'area'"),
        ("tfs_estados_disenado", "TEXT"), ("tfs_sync_antes", "INTEGER DEFAULT 1"),
        ("incluir_hallazgos", "INTEGER DEFAULT 1"), ("limpiar_concluidas", "INTEGER DEFAULT 0"),
        ("tfs_ultima_sync", "TEXT"), ("tfs_error", "TEXT"),
        ("import_carpeta", "TEXT"), ("import_pat_hallazgo", "TEXT"), ("import_pat_tarea", "TEXT"),
        ("import_pat_caso", "TEXT"), ("tfs_importaciones", "TEXT"), ("import_pat_hu", "TEXT"),
        ("tfs_imagen", "TEXT"), ("tfs_imagen_fecha", "TEXT"), ("avance_json", "TEXT"), ("tfs_enlace", "TEXT"),
        ("tfs_dashboards", "TEXT"), ("tfs_consulta_url", "TEXT"), ("tfs_dash_fecha", "TEXT"),
        ("sprint_actual", "TEXT"),
    ],
    "tfs_items": [("iteracion", "TEXT")],
    "historial": [("sin_cambios", "INTEGER DEFAULT 0")],
    "cuentas": [("usuario_id", "INTEGER"), ("pendiente", "INTEGER DEFAULT 0")],
    "tareas": [("origen", "TEXT DEFAULT 'manual'"), ("tfs_id", "INTEGER"),
               ("recurrente", "INTEGER DEFAULT 0")],
    "casos": [("origen", "TEXT DEFAULT 'manual'")],
}


app = Flask(__name__)
app.config["TEMPLATES_AUTO_RELOAD"] = True  # las pantallas actualizadas se ven sin reiniciar
app.config.update(SESSION_COOKIE_HTTPONLY=True, SESSION_COOKIE_SAMESITE="Lax",
                  SESSION_COOKIE_NAME="estatus_demo" if DEMO else "estatus_sesion",
                  PERMANENT_SESSION_LIFETIME=timedelta(hours=10))
_candado_envio = threading.Lock()
ULTIMO_LATIDO = {}  # última revisión completada por el programador


# ==========================================================================
# Base de datos
# ==========================================================================
def conectar():
    con = sqlite3.connect(DB_PATH, timeout=20)
    con.row_factory = sqlite3.Row
    con.execute("PRAGMA foreign_keys = ON")
    return con


def inicializar_db():
    existia = os.path.exists(DB_PATH)
    con = conectar()
    if existia:
        faltan, sobran = [], []
        for tabla, cols in MIGRACIONES.items():
            actuales = {r["name"] for r in con.execute(f"PRAGMA table_info({tabla})")}
            if actuales:
                faltan += [(tabla, c, t) for c, t in cols if c not in actuales]
        for tabla, cols in COLUMNAS_RETIRADAS.items():
            actuales = {r["name"] for r in con.execute(f"PRAGMA table_info({tabla})")}
            sobran += [(tabla, c) for c in cols if c in actuales]
        if faltan or sobran:
            con.close()
            respaldo = DB_PATH.replace(".db", f".respaldo-{datetime.now():%Y%m%d-%H%M%S}.db")
            shutil.copy2(DB_PATH, respaldo)
            con = conectar()
            for tabla, col, tipo in faltan:
                con.execute(f"ALTER TABLE {tabla} ADD COLUMN {col} {tipo}")
            for tabla, col in sobran:
                con.execute(f"ALTER TABLE {tabla} DROP COLUMN {col}")
            print(f"Base de datos actualizada a la versión {VERSION} (respaldo: {respaldo})")
    con.executescript(ESQUEMA)
    for k, v in CONFIG_DEFAULT.items():
        con.execute("INSERT OR IGNORE INTO config(clave, valor) VALUES (?, ?)", (k, v))
    # Solo Outlook con la cuenta institucional: la configuración SMTP ya no existe
    con.executemany("DELETE FROM config WHERE clave=?", [(c,) for c in CONFIG_RETIRADA])
    con.execute("INSERT OR REPLACE INTO config(clave, valor) VALUES ('metodo_envio', 'outlook')")
    # Una dirección web capturada como «carpeta de importación» es el enlace del proyecto en TFS
    con.execute("UPDATE proyectos SET tfs_enlace=TRIM(import_carpeta), import_carpeta='', tfs_error=NULL "
                "WHERE LOWER(TRIM(import_carpeta)) LIKE 'http%' AND COALESCE(tfs_enlace, '')=''")
    con.execute("UPDATE config SET valor=? WHERE clave='tfs_estados_cerrados' AND valor=?",
                (CONFIG_DEFAULT["tfs_estados_cerrados"],
                 "Closed, Done, Resolved, Removed, Cerrado, Resuelto, Terminado, Eliminado"))
    con.execute("UPDATE proyectos SET titulo_cp=? WHERE titulo_cp=?", (TITULO_CP_DEFAULT, TITULO_CP_ANTERIOR))
    # Clave para firmar la sesión: aleatoria y propia de cada instalación
    if not con.execute("SELECT valor FROM config WHERE clave='clave_sesion' AND LENGTH(valor)>=32").fetchone():
        con.execute("INSERT OR REPLACE INTO config(clave, valor) VALUES ('clave_sesion', ?)",
                    (secrets.token_hex(32),))
    app.secret_key = os.environ.get("ESTATUS_SECRET") or \
        con.execute("SELECT valor FROM config WHERE clave='clave_sesion'").fetchone()["valor"]
    if not con.execute("SELECT 1 FROM frases LIMIT 1").fetchone():
        for tipo, lista in FRASES_DEFAULT.items():
            for i, t in enumerate(lista):
                con.execute("INSERT INTO frases(tipo, texto, orden) VALUES (?,?,?)", (tipo, t, i))
    con.commit()
    con.close()


# ==========================================================================
# Construcción del correo
# ==========================================================================
def ancho_imagen(ruta, maximo=640):
    """Ancho en píxeles para mostrar la imagen en el correo (Outlook ignora max-width)."""
    try:
        with open(ruta, "rb") as fh:
            d = fh.read(256 * 1024)
        if d[:8] == b"\x89PNG\r\n\x1a\n":
            ancho = int.from_bytes(d[16:20], "big")
        else:
            i, ancho = 2, 0
            while i < len(d) - 9:
                if d[i] != 0xFF:
                    i += 1
                    continue
                marca = d[i + 1]
                if marca in (0xC0, 0xC1, 0xC2):
                    ancho = int.from_bytes(d[i + 7:i + 9], "big")
                    break
                i += 2 + int.from_bytes(d[i + 2:i + 4], "big")
        return min(maximo, ancho) if ancho else maximo
    except OSError:
        return maximo


def ruta_imagen_tfs(p):
    if not p or not p["tfs_imagen"]:
        return None
    ruta = os.path.join(ADJUNTOS, p["tfs_imagen"])
    return ruta if os.path.exists(ruta) else None


def datos_correo(con, proyecto_id, momento=None, para_envio=False):
    momento = momento or datetime.now()
    p = con.execute("SELECT * FROM proyectos WHERE id=?", (proyecto_id,)).fetchone()
    if not p:
        return None
    u = con.execute("SELECT * FROM usuarios WHERE id=?", (p["usuario_id"],)).fetchone()
    cfg = leer_config(con)
    m = metricas(con, proyecto_id, cfg)
    tareas = con.execute("SELECT * FROM tareas WHERE proyecto_id=? ORDER BY orden, id",
                         (proyecto_id,)).fetchall()
    casos = [dict(c, avance=porcentaje(c["disenados"] or 0, c["identificados"] or 0))
             for c in con.execute("SELECT * FROM casos WHERE proyecto_id=? ORDER BY orden, id",
                                  (proyecto_id,))]
    ctx = contexto_marcadores(p, u, m, momento)
    asunto = rellenar(p["asunto"] or ASUNTO_DEFAULT, ctx)
    imagen = ruta_imagen_tfs(p)
    a = analisis_proyecto(con, p, cfg)
    dash = dashboards_capturados(p)
    anexo = bool(p["incluir_hallazgos"]) and (m["hallazgos_total"] > 0 or bool(imagen) or bool(dash))
    dashboards_correo = [{
        "titulo": t, "url": u, "ruta": r, "cid": f"dashboard_tfs_{i + 1}", "ancho": ancho_imagen(r),
        "src": (f"cid:dashboard_tfs_{i + 1}" if para_envio else
                f"/proyectos/{proyecto_id}/dashboard-tfs/{i + 1}?v={(p['tfs_dash_fecha'] or '').replace(' ', '_')}"),
    } for i, (t, u, r) in enumerate(dash)] if anexo else []
    graf = graficas_correo(con, p, a, para_envio) if anexo and m["hallazgos_total"] else None
    if imagen:
        img_src = (f"cid:{CID_TFS}" if para_envio else
                   f"/proyectos/{proyecto_id}/imagen-tfs?v={(p['tfs_imagen_fecha'] or '').replace(' ', '_')}")
    else:
        img_src = None
    vars_plantilla = dict(
        p=p, u=u, tareas=tareas, casos=casos, ctx=ctx, m=m,
        mostrar_hallazgos=bool(p["incluir_hallazgos"]) and m["hallazgos_total"] > 0,
        anexo=anexo, img_src=img_src, h=a["hallazgos"], fecha_img=p["tfs_imagen_fecha"],
        cerrados_set=a["cerrados"], ancho_img=ancho_imagen(imagen) if imagen else 640, graf=graf,
        av=calcular_avance(p, m), fmt_pct=fmt_pct, dashboards=dashboards_correo,
        fecha_dash=p["tfs_dash_fecha"],
        recordatorio_html=lambda t: a_html(re.sub(r"(?m)^\*\s+", "- ", t or ""), ctx),
        total_i=m["cp_identificados"], total_d=m["cp_disenados"], total_avance=m["avance_cp"],
        saludo=saludo_para(p, momento),
        titulo_cp=(p["titulo_cp"] if p["titulo_cp"] and p["titulo_cp"] != TITULO_CP_ANTERIOR else TITULO_CP_DEFAULT),
        fmt=lambda t: a_html(t, ctx),
    )
    # Acentos y ñ como entidades HTML (&#225;): el cuerpo queda en ASCII puro y se ve igual en cualquier
    # cliente de correo, sin caracteres raros aunque cambie la codificación en el camino.
    cuerpo_html = html_ascii(render_template("correo.html", **vars_plantilla))
    cuerpo_texto = render_template("correo.txt", **vars_plantilla, txt=lambda t: rellenar(t, ctx))
    return {
        "proyecto": p, "usuario": u, "asunto": asunto, "metricas": m,
        "html": cuerpo_html, "texto": cuerpo_texto,
        "para": separar_correos(p["para"]), "cc": cc_con_jefe(con, cc_con_integrantes(con, p)),
        "imagen": imagen if anexo else None,
        "incrustadas": ([{"cid": CID_DONA, "ruta": graf["ruta"], "nombre": "estado_hallazgos.png", "adjunto": False}]
                        if graf else []) +
                       ([{"cid": CID_TFS, "ruta": imagen, "nombre": "Anexo_estatus_TFS", "adjunto": True}]
                        if imagen and anexo else []) +
                       [{"cid": dsh["cid"], "ruta": dsh["ruta"], "adjunto": True,
                         "nombre": re.sub(r"[^\w-]+", "_", f"Dashboard_TFS_{dsh['titulo']}").strip("_")}
                        for dsh in dashboards_correo],
    }


# --------------------------------------------------------------------------
# Equipo del proyecto: líder (envía) e integrantes (en copia), tomados de la agenda (v4.12)
# --------------------------------------------------------------------------
def _correo_simple(c):
    return (getaddresses([c or ""])[0][1] or "").strip().lower()


def sincronizar_agenda(con, carpeta=None):
    """La agenda se llena sola con los remitentes, las cuentas operativas y los operativos de la carpeta del equipo."""
    ahora = datetime.now().strftime("%Y-%m-%d %H:%M")
    gente = [(u["nombre"], u["correo"]) for u in con.execute("SELECT nombre, correo FROM usuarios")]
    gente += [(c["nombre"], c["correo"]) for c in con.execute(
        "SELECT nombre, correo FROM cuentas WHERE rol='operativo' AND COALESCE(correo,'')<>''")]
    if carpeta:
        try:
            for _, e in equipo.leer_equipo(carpeta):
                o = e.get("operativo") or {}
                gente.append((o.get("nombre") or "", o.get("correo") or ""))
                for p in e.get("proyectos", []):
                    gente += [(x.get("nombre") or "", x.get("correo") or "") for x in p.get("equipo") or []]
        except OSError:
            pass
    for nombre, correo in gente:
        correo = _correo_simple(correo)
        if correo and "@" in correo:
            con.execute("INSERT OR IGNORE INTO agenda(nombre, correo, creado) VALUES (?,?,?)",
                        ((nombre or correo.split("@")[0]).strip(), correo, ahora))


def agenda_lista(con):
    return [dict(r) for r in con.execute("SELECT * FROM agenda ORDER BY nombre COLLATE NOCASE")]


def integrantes_de(con, pid):
    if not pid:
        return []
    return [dict(r) for r in con.execute("SELECT * FROM integrantes WHERE proyecto_id=? ORDER BY lider DESC, nombre",
                                         (pid,))]


def cc_con_integrantes(con, p):
    """CC del proyecto + integrantes marcados «en copia» (sin repetir al líder ni a los destinatarios)."""
    lista = separar_correos(p["cc"])
    ya = {_correo_simple(c) for c in lista + separar_correos(p["para"])}
    u = con.execute("SELECT correo FROM usuarios WHERE id=?", (p["usuario_id"],)).fetchone()
    if u:
        ya.add(_correo_simple(u["correo"]))
    for i in integrantes_de(con, p["id"]):
        c = _correo_simple(i["correo"])
        if i["copia"] and not i["lider"] and c and c not in ya:
            lista.append(f'{i["nombre"]} <{c}>' if i["nombre"] else c)
            ya.add(c)
    return ", ".join(lista)


def guardar_equipo(con, pid, lider_correo, correos_integrantes):
    """Guarda líder e integrantes del proyecto con los datos de la agenda."""
    agenda = {_correo_simple(a["correo"]): a["nombre"] for a in agenda_lista(con)}
    lider = _correo_simple(lider_correo)
    con.execute("DELETE FROM integrantes WHERE proyecto_id=?", (pid,))
    if lider:
        con.execute("INSERT INTO integrantes(proyecto_id, nombre, correo, lider, copia) VALUES (?,?,?,1,0)",
                    (pid, agenda.get(lider, lider), lider))
    vistos = {lider}
    for c in correos_integrantes:
        c = _correo_simple(c)
        if c and c not in vistos:
            vistos.add(c)
            con.execute("INSERT INTO integrantes(proyecto_id, nombre, correo, lider, copia) VALUES (?,?,?,0,1)",
                        (pid, agenda.get(c, c), c))


def usuario_para_lider(con, correo):
    """Remitente (usuarios) del líder: lo crea con los datos de la agenda si aún no existe."""
    correo = _correo_simple(correo)
    if not correo:
        return None
    r = con.execute("SELECT id FROM usuarios WHERE LOWER(correo)=?", (correo,)).fetchone()
    if r:
        return r["id"]
    a = con.execute("SELECT nombre FROM agenda WHERE LOWER(correo)=?", (correo,)).fetchone()
    nombre = a["nombre"] if a else correo.split("@")[0]
    return con.execute("INSERT INTO usuarios(nombre, correo, firma) VALUES (?,?,?)", (nombre, correo, nombre)).lastrowid


def sql_mis_proyectos(uid, con):
    """Condición SQL de los proyectos de un operativo: los que lidera y en los que es integrante."""
    u = con.execute("SELECT correo FROM usuarios WHERE id=?", (uid,)).fetchone()
    correo = _correo_simple(u["correo"]) if u else ""
    return ("(usuario_id=? OR id IN (SELECT proyecto_id FROM integrantes WHERE LOWER(correo)=? AND correo<>''))",
            (uid, correo or "-sin correo-"))


def cc_con_jefe(con, cc):
    """Copia de cada estatus al jefe de área (Configuración → Correo de mi jefe de área)."""
    lista = separar_correos(cc)
    fila = con.execute("SELECT valor FROM config WHERE clave='copia_jefe'").fetchone()
    jefe = (fila["valor"] if fila else "") or ""
    ya = {c.lower() for _, c in getaddresses(lista)}
    for c in separar_correos(jefe):
        if getaddresses([c])[0][1].lower() not in ya:
            lista.append(c)
    return lista


PASTELES = ["#d9c9e9", "#c4b8ee", "#d3efec", "#fde2c4", "#cfe3f8", "#f6d0de", "#d8ecc8", "#ececec"]


def _nombre_corto(n):
    partes = (n or "").split()
    return " ".join(partes[:2]) if len(partes) > 2 else (n or "")


def graficas_correo(con, p, a, para_envio):
    """Gráfico de asignación (estado × responsable, como TFS) y dona de estado en PNG para el correo."""
    cfg = leer_config(con)
    cerrados = a["cerrados"]
    hall = con.execute("SELECT estado, asignado FROM tfs_items WHERE proyecto_id=? AND tipo='hallazgo'",
                       (p["id"],)).fetchall()
    tot_resp = Counter((h["asignado"] or "").strip() or "Sin asignar" for h in hall)
    resp = [r for r, _ in sorted(tot_resp.items(), key=lambda kv: (kv[0] == "Sin asignar", -kv[1], kv[0]))]
    if len(resp) > 7:
        resp = resp[:6] + ["Otros"]
    def col_de(r):
        r = (r or "").strip() or "Sin asignar"
        return r if r in resp else "Otros"
    estados = [e for e, _ in _conteo([h["estado"] or "Sin estado" for h in hall])]
    estados.sort(key=lambda e: (e.lower() in cerrados,))
    celdas = Counter((h["estado"] or "Sin estado", col_de(h["asignado"])) for h in hall)
    filas = [{"estado": e, "valores": [celdas.get((e, r), 0) for r in resp],
              "total": sum(celdas.get((e, r), 0) for r in resp)} for e in estados]
    totales = [sum(f["valores"][i] for f in filas) for i in range(len(resp))]
    columnas = [{"nombre": _nombre_corto(r), "completo": r, "color": PASTELES[i % len(PASTELES)]}
                for i, r in enumerate(resp)]
    segs = [{"etiqueta": s["etiqueta"], "valor": s["valor"], "color": s["color"], "pct": s["pct"]}
            for s in a["hallazgos"]["por_estado"]]
    png = graficas.dona_png(segs, str(len(hall)), tam=300, grosor=50)
    os.makedirs(ADJUNTOS, exist_ok=True)
    ruta = os.path.join(ADJUNTOS, f"proyecto_{p['id']}_dona.png")
    with open(ruta, "wb") as fh:
        fh.write(png)
    src = f"cid:{CID_DONA}" if para_envio else "data:image/png;base64," + base64.b64encode(png).decode()
    return {"columnas": columnas, "filas": filas, "totales": totales, "total": len(hall),
            "segs": segs, "dona_src": src, "ruta": ruta}


def separar_correos(texto):
    texto = (texto or "").replace(";", ",").replace("\n", ",")
    return [f"{n} <{c}>" if n else c for n, c in getaddresses([texto]) if c]


def html_ascii(texto):
    return texto.encode("ascii", "xmlcharrefreplace").decode("ascii")


def eml_bytes(msg):
    """Archivo .eml con saltos de línea CRLF (los que esperan Outlook y los servidores de correo)."""
    return msg.as_bytes(policy=politica_correo.SMTP)


def armar_mensaje(d, solo_a=None):
    u = d["usuario"]
    msg = EmailMessage()
    msg["Subject"] = d["asunto"]
    msg["From"] = f'{u["nombre"]} <{u["correo"]}>'
    if solo_a:
        msg["To"] = solo_a
    else:
        msg["To"] = ", ".join(d["para"])
        if d["cc"]:
            msg["Cc"] = ", ".join(d["cc"])
    msg["Date"] = formatdate(localtime=True)
    msg["Message-ID"] = make_msgid()
    # base64: sin «quoted-printable», que es lo que dejaba signos «=» y letras perdidas en algunos clientes
    msg.set_content(d["texto"], charset="utf-8", cte="base64")
    msg.add_alternative(html_ascii(d["html"]), subtype="html", charset="utf-8", cte="base64")
    rel = msg.get_payload()[1]
    for im in d.get("incrustadas") or []:
        if f"cid:{im['cid']}" not in d["html"]:
            continue
        with open(im["ruta"], "rb") as fh:
            datos = fh.read()
        sub = "png" if datos[:4] == b"\x89PNG" else "jpeg"
        rel.add_related(datos, "image", sub, cid=f"<{im['cid']}>", filename=f"{im['cid']}.{sub}",
                        disposition="inline")
        if im.get("adjunto"):
            msg.add_attachment(datos, maintype="image", subtype=sub, filename=f"{im['nombre']}.{sub}")
    return msg


# ==========================================================================
# TFS
# ==========================================================================
def dashboards_de(p):
    """Lista [(titulo, url)] de los dashboards de TFS del proyecto (uno por línea: «Título | URL» o solo URL)."""
    salida = []
    for linea in (p["tfs_dashboards"] or "").splitlines():
        linea = linea.strip()
        if not linea:
            continue
        if "|" in linea:
            titulo, url = [x.strip() for x in linea.rsplit("|", 1)]
        else:
            titulo, url = "", linea
        if url.lower().startswith(("http://", "https://")):
            salida.append((titulo or f"Dashboard {len(salida) + 1}", url))
    return salida


def api_configurada(p, u=None, cfg=None):
    """¿El proyecto trae datos de TFS con el usuario de Windows (consulta o dashboards)?"""
    return bool((p["tfs_consulta_url"] or "").strip()) or bool(dashboards_de(p))


def tfs_configurado(p):
    """El proyecto tiene alguna fuente automática de datos (carpeta o TFS)."""
    return bool((p["import_carpeta"] or "").strip()) or api_configurada(p)


def cliente_tfs(cfg, usuario=None):
    return tfs_windows.ClienteTFSWindows(cfg.get("tfs_url"))


def ruta_dashboard(pid, i):
    return os.path.join(ADJUNTOS, f"proyecto_{pid}_dashboard_{i + 1}.png")


def dashboards_capturados(p):
    return [(t, u, ruta_dashboard(p["id"], i)) for i, (t, u) in enumerate(dashboards_de(p))
            if os.path.exists(ruta_dashboard(p["id"], i))]


def clave_modulo(it, modo):
    if modo == "tag":
        return (it["etiquetas"] or "").split(";")[0].strip() or "Sin etiqueta"
    if modo == "titulo":
        partes = re.split(r"\s+[-–|]\s+|:", it["titulo"] or "", maxsplit=1)
        return partes[0].strip() if len(partes) > 1 and partes[0].strip() else "General"
    return it["area_corta"] or "General"


def importaciones_de(p):
    try:
        return json.loads(p["tfs_importaciones"] or "{}")
    except ValueError:
        return {}


def aplicar_items(con, p, tipo, items, origen_txt, mtime=None):
    """Guarda los registros leídos (de archivo, texto pegado o API) y actualiza
    tareas / casos del proyecto según el tipo."""
    pid = p["id"]
    con.execute("DELETE FROM tfs_items WHERE proyecto_id=? AND tipo=?", (pid, tipo))
    con.executemany(
        "INSERT INTO tfs_items(proyecto_id, tipo, tfs_id, titulo, tipo_wi, estado, asignado, "
        "severidad, prioridad, area, etiquetas, creado, modificado, url, iteracion) "
        "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        [(pid, tipo, it["tfs_id"] if it.get("tfs_id") is not None else (it.get("ref") or None),
          it["titulo"], it["tipo"], it["estado"], it["asignado"], it["severidad"], it["prioridad"],
          it["area"], it["etiquetas"], it["creado"], it["modificado"], it["url"], it.get("iteracion", ""))
         for it in items])

    if tipo == "tarea":
        con.execute("DELETE FROM tareas WHERE proyecto_id=? AND origen='tfs'", (pid,))
        for i, it in enumerate(items):
            ref = it["tfs_id"] if it.get("tfs_id") is not None else (it.get("ref") or "")
            obs = (f"#{ref}" if ref else "") + (f" · {it['asignado']}" if it["asignado"] else "")
            con.execute("INSERT INTO tareas(proyecto_id, orden, descripcion, estado, observaciones, "
                        "origen, tfs_id) VALUES (?,?,?,?,?, 'tfs', ?)",
                        (pid, 1000 + i, it["titulo"], estado_es(it["estado"]) or "En proceso",
                         obs.strip(" ·"), ref or None))

    if tipo == "caso":
        disenado = conjunto(p["tfs_estados_disenado"] or ESTADOS_DISENADO_DEFAULT)
        grupos = OrderedDict()
        modo = p["tfs_casos_agrupar"] or "area"
        for it in sorted(items, key=lambda x: clave_modulo(x, modo)):
            g = grupos.setdefault(clave_modulo(it, modo), [0, 0])
            g[0] += 1
            if (it["estado"] or "").strip().lower() in disenado:
                g[1] += 1
        con.execute("DELETE FROM casos WHERE proyecto_id=? AND origen='tfs'", (pid,))
        for i, (nombre, (ident, dis)) in enumerate(grupos.items()):
            con.execute("INSERT INTO casos(proyecto_id, orden, nombre, identificados, disenados, "
                        "origen) VALUES (?,?,?,?,?, 'tfs')", (pid, 1000 + i, nombre, ident, dis))

    ahora = datetime.now().strftime("%Y-%m-%d %H:%M")
    reg = importaciones_de(p)
    reg[tipo] = {"fecha": ahora, "origen": origen_txt, "registros": len(items), "mtime": mtime}
    con.execute("UPDATE proyectos SET tfs_importaciones=?, tfs_ultima_sync=?, tfs_error=NULL WHERE id=?",
                (json.dumps(reg, ensure_ascii=False), ahora, pid))


NOMBRES_TIPO = {"hu": "historias de usuario", "hallazgo": "hallazgos", "tarea": "tareas",
                "caso": "casos de prueba"}


def importar_datos(pid, tipo, nombre=None, datos=None, texto=None, mtime=None):
    """Importa un archivo o texto pegado para un tipo. Devuelve (ok, mensaje, resumen)."""
    con = conectar()
    try:
        p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone()
        cfg = leer_config(con)
        try:
            items, resumen = importar(nombre, datos=datos, texto=texto,
                                      url_base=cfg.get("tfs_url") or "", proyecto=p["tfs_proyecto"] or "")
        except ErrorImportacion as e:
            return False, str(e), None
        except Exception as e:  # noqa: BLE001  archivo dañado o formato inesperado
            return False, f"No se pudo leer {'el texto pegado' if texto is not None else nombre}: {e}", None
        origen = "texto pegado" if texto is not None else os.path.basename(nombre or "archivo")
        aplicar_items(con, p, tipo, items, origen, mtime)
        con.commit()
        return True, f"Se cargaron {len(items)} {NOMBRES_TIPO[tipo]} desde {origen}.", resumen
    finally:
        con.close()


def leer_carpeta(pid, forzar=False):
    """Importa los archivos más recientes de la carpeta del proyecto (solo si
    cambiaron desde la última lectura, salvo forzar). Devuelve lista de mensajes."""
    con = conectar()
    p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone()
    con.close()
    carpeta = (p["import_carpeta"] or "").strip() if p else ""
    if not carpeta:
        return []
    if not os.path.isdir(carpeta):
        con = conectar()
        con.execute("UPDATE proyectos SET tfs_error=? WHERE id=?",
                    (f"No existe la carpeta de importación: {carpeta}", pid))
        con.commit()
        con.close()
        return [(False, f"No existe la carpeta de importación: {carpeta}")]
    if (p["tfs_error"] or "").startswith("No existe la carpeta"):
        con = conectar()
        con.execute("UPDATE proyectos SET tfs_error=NULL WHERE id=?", (pid,))
        con.commit()
        con.close()
    reg = importaciones_de(p)
    mensajes = []
    for tipo in ("hu", "hallazgo", "tarea", "caso"):
        encontrado = buscar_en_carpeta(carpeta, p[f"import_pat_{tipo}"] or PATRONES_DEFAULT[tipo])
        if not encontrado:
            continue
        ruta, mtime = encontrado
        previo = reg.get(tipo) or {}
        if not forzar and previo.get("mtime") and mtime <= previo["mtime"] \
                and previo.get("origen") == os.path.basename(ruta):
            continue
        with open(ruta, "rb") as fh:
            datos = fh.read()
        ok, txt, _ = importar_datos(pid, tipo, ruta, datos=datos, mtime=mtime)
        mensajes.append((ok, txt))
        if not ok:
            con = conectar()
            con.execute("UPDATE proyectos SET tfs_error=? WHERE id=?", (txt, pid))
            con.commit()
            con.close()
    return mensajes


def sincronizar_tfs(pid, dashboards=True):
    """Trae de TFS, con el usuario de Windows de este equipo, los hallazgos de la consulta
    y las imágenes de los dashboards configurados."""
    con = conectar()
    try:
        p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone()
        if not p:
            return False, "Proyecto no encontrado"
        if not api_configurada(p):
            return False, "El proyecto no tiene URL de consulta ni de dashboards de TFS."
        partes, errores = [], []
        url_q = (p["tfs_consulta_url"] or "").strip()
        if url_q:
            try:
                items, _, _ = tfs_windows.consultar_url(url_q)
                aplicar_items(con, p, "hallazgo", items, "TFS (tu usuario de Windows)")
                con.commit()
                partes.append(f"{len(items)} hallazgos leídos de la consulta")
            except ErrorTFS as e:
                errores.append(f"Consulta: {e}")
        capturados = 0
        for i, (titulo, url) in enumerate(dashboards_de(p) if dashboards else []):
            try:
                tfs_windows.capturar_dashboard(url, ruta_dashboard(pid, i))
                capturados += 1
            except ErrorTFS as e:
                errores.append(f"{titulo}: {e}")
        if capturados:
            con.execute("UPDATE proyectos SET tfs_dash_fecha=? WHERE id=?",
                        (datetime.now().strftime("%Y-%m-%d %H:%M"), pid))
            partes.append(f"{capturados} dashboard(s) capturado(s) para el correo")
        con.execute("UPDATE proyectos SET tfs_error=?, tfs_ultima_sync=? WHERE id=?",
                    ("; ".join(errores) or None, datetime.now().strftime("%Y-%m-%d %H:%M"), pid))
        con.commit()
        texto = "TFS: " + (", ".join(partes) if partes else "no se pudo traer información")
        if errores:
            texto += ". Avisos: " + "; ".join(errores)
        return bool(partes), texto
    finally:
        con.close()


def actualizar_datos(pid, forzar=False):
    if DEMO:
        return True, "Demostración: los datos de TFS son de ejemplo (no se consulta TFS)."
    return _actualizar_datos(pid, forzar)


def _actualizar_datos(pid, forzar=False):
    """Actualiza los datos del proyecto desde su carpeta de importación y/o la
    API. Devuelve (ok, mensaje)."""
    con = conectar()
    p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone()
    u = con.execute("SELECT * FROM usuarios WHERE id=?", (p["usuario_id"],)).fetchone() if p else None
    cfg = leer_config(con)
    con.close()
    if not p:
        return False, "Proyecto no encontrado"
    resultados = leer_carpeta(pid, forzar=forzar)
    if api_configurada(p, u, cfg):
        resultados.append(sincronizar_tfs(pid))
    if not resultados:
        if (p["import_carpeta"] or "").strip():
            return True, "La carpeta de importación no tiene archivos nuevos."
        return False, ("Este proyecto no tiene carpeta de importación. Usa “Importar datos de TFS” "
                       "para cargar un archivo exportado o pegar la tabla.")
    ok = all(r[0] for r in resultados)
    return ok, " ".join(r[1] for r in resultados)


# ==========================================================================
# Envío
# ==========================================================================
def guardar_eml(msg, proyecto_nombre):
    os.makedirs(SALIDA, exist_ok=True)
    seguro = re.sub(r"[^\w\-]+", "_", proyecto_nombre)[:50]
    ruta = os.path.join(SALIDA, f"{datetime.now():%Y%m%d_%H%M%S}_{seguro}.eml")
    with open(ruta, "wb") as f:
        f.write(eml_bytes(msg))
    return ruta


def guardar_semana(con, pid, momento, m, nota):
    tareas = [dict(descripcion=t["descripcion"], estado=t["estado"], observaciones=t["observaciones"])
              for t in con.execute("SELECT * FROM tareas WHERE proyecto_id=? ORDER BY orden, id", (pid,))]
    casos = [dict(nombre=c["nombre"], identificados=c["identificados"], disenados=c["disenados"])
             for c in con.execute("SELECT * FROM casos WHERE proyecto_id=? ORDER BY orden, id", (pid,))]
    con.execute(
        "INSERT OR REPLACE INTO estatus_semanal(proyecto_id, semana, fecha, cp_identificados, "
        "cp_disenados, avance_cp, hallazgos_abiertos, hallazgos_total, tareas_json, casos_json, nota) "
        "VALUES (?,?,?,?,?,?,?,?,?,?,?)",
        (pid, lunes_de(momento.date()).isoformat(), momento.strftime("%Y-%m-%d %H:%M"),
         m["cp_identificados"], m["cp_disenados"], m["avance_cp"], m["hallazgos_abiertos"],
         m["hallazgos_total"], json.dumps(tareas, ensure_ascii=False),
         json.dumps(casos, ensure_ascii=False), nota))


def enviar_estatus(proyecto_id, origen="manual", solo_a=None, momento=None):
    """Sincroniza TFS (si aplica), genera y envía (o guarda en modo prueba) el
    estatus. Devuelve (ok, mensaje)."""
    with _candado_envio:
        aviso_tfs = ""
        con = conectar()
        p = con.execute("SELECT * FROM proyectos WHERE id=?", (proyecto_id,)).fetchone()
        con.close()
        if not p:
            return False, "Proyecto no encontrado"
        if p["tfs_sync_antes"] and tfs_configurado(p):
            ok_sync, txt_sync = actualizar_datos(proyecto_id)
            if not ok_sync:
                aviso_tfs = f" (Aviso: no se pudieron actualizar los datos de TFS, se usaron los últimos cargados. {txt_sync})"

        with app.app_context():
            con = conectar()
            try:
                momento = momento or datetime.now()
                d = datos_correo(con, proyecto_id, momento, para_envio=True)
                cfg = leer_config(con)
                msg = armar_mensaje(d, solo_a=solo_a)
                destinatarios = msg["To"] + (f' | CC: {msg["Cc"]}' if msg["Cc"] else "")
                prueba = cfg.get("modo_prueba") == "1"
                try:
                    if prueba:
                        ruta = guardar_eml(msg, d["proyecto"]["nombre"])
                        estado, detalle = "modo prueba", f"Guardado en {ruta}"
                    else:  # siempre por Outlook con la cuenta institucional
                        modo_ol = cfg.get("outlook_modo", "enviar")
                        r_ol = outlook.enviar(
                            para=solo_a or "; ".join(d["para"]),
                            cc="" if solo_a else "; ".join(d["cc"]),
                            asunto=d["asunto"], html=d["html"], remitente=d["usuario"]["correo"],
                            modo=modo_ol, incrustadas=[im for im in d.get("incrustadas") or []
                                                        if f"cid:{im['cid']}" in d["html"]])
                        estado = "borrador" if modo_ol == "borrador" else "enviado"
                        detalle = f"Outlook ({r_ol.get('cuenta')}): {r_ol.get('detalle')}"
                    ok = True
                except Exception as e:  # noqa: BLE001
                    ok, estado, detalle = False, "error", f"{type(e).__name__}: {e}"
                detalle += aviso_tfs

                if origen == "programado" or (ok and not solo_a):
                    con.execute("UPDATE proyectos SET ultimo_envio=? WHERE id=?",
                                (momento.date().isoformat(), proyecto_id))
                sin_cambios = 0
                if ok and not solo_a:
                    previa = d["proyecto"]["huella_envio"] if "huella_envio" in d["proyecto"].keys() else None
                    enviada = huella_estatus(con, proyecto_id)
                    sin_cambios = 1 if previa and previa == enviada else 0
                    guardar_semana(con, proyecto_id, momento, d["metricas"], d["proyecto"]["nota"])
                    if estado == "enviado" and d["proyecto"]["limpiar_concluidas"]:
                        con.execute("DELETE FROM tareas WHERE proyecto_id=? AND origen='manual' "
                                    "AND recurrente=0 AND estado='Concluido'", (proyecto_id,))
                    con.execute("UPDATE proyectos SET huella_envio=? WHERE id=?",
                                (huella_estatus(con, proyecto_id), proyecto_id))
                con.execute(
                    "INSERT INTO historial(proyecto_id, proyecto_nombre, fecha, origen, "
                    "destinatarios, asunto, estado, detalle, sin_cambios) VALUES (?,?,?,?,?,?,?,?,?)",
                    (proyecto_id, d["proyecto"]["nombre"], momento.strftime("%Y-%m-%d %H:%M:%S"),
                     origen, destinatarios, d["asunto"], estado, detalle, sin_cambios))
                con.commit()
                if ok and not solo_a:
                    carpeta = carpeta_equipo(cfg)
                    if carpeta:
                        try:
                            equipo.guardar_correo(carpeta, d["usuario"]["correo"], d["proyecto"]["nombre"],
                                                  momento, d["html"], d.get("incrustadas"), estado)
                        except OSError as e:
                            app.logger.warning("No se pudo copiar el correo a la carpeta del equipo: %s", e)
                        publicar_en_segundo_plano("envío")
                texto = {"modo prueba": "Generado en modo prueba (no se envió). ",
                         "enviado": f"Correo enviado a {destinatarios}. ",
                         "borrador": f"Correo para {destinatarios} guardado en Borradores de Outlook. ",
                         "error": "Error al enviar: "}[estado] + detalle
                if sin_cambios:
                    texto += " Aviso: el estatus no cambió desde el envío anterior."
                return ok, texto
            finally:
                con.close()


# ==========================================================================
# Programador automático
# ==========================================================================
def toca_enviar(p, ahora):
    return (p["activo"] and ahora.weekday() in lista_dias(p["dias_envio"])
            and (p["hora_envio"] or "99:99") <= ahora.strftime("%H:%M")
            and p["ultimo_envio"] != ahora.date().isoformat())


def revisar_envios(ahora=None):
    if DEMO:
        return []
    ahora = ahora or datetime.now()
    con = conectar()
    try:
        pendientes = [p["id"] for p in con.execute("SELECT * FROM proyectos WHERE activo=1")
                      if toca_enviar(p, ahora)]
    finally:
        con.close()
    for pid in pendientes:
        ok, texto = enviar_estatus(pid, origen="programado", momento=ahora)
        app.logger.info("Envío programado proyecto %s: %s", pid, texto)
    return pendientes


def revisar_sincronizaciones(ahora=None):
    """Lee carpetas de importación (solo archivos nuevos) y, si hay token, la API
    cada N minutos."""
    if DEMO:
        return []
    ahora = ahora or datetime.now()
    con = conectar()
    try:
        cfg = leer_config(con)
        proyectos = con.execute("SELECT * FROM proyectos WHERE activo=1").fetchall()
        usuarios = {u["id"]: u for u in con.execute("SELECT * FROM usuarios")}
    finally:
        con.close()
    leidos = []
    for p in proyectos:
        if (p["import_carpeta"] or "").strip() and any(ok for ok, _ in leer_carpeta(p["id"])):
            leidos.append(p["id"])
    minutos = int(cfg.get("tfs_sync_minutos") or 0)
    if minutos > 0:
        limite = (ahora - timedelta(minutes=minutos)).strftime("%Y-%m-%d %H:%M")
        for p in proyectos:
            if (p["tfs_consulta_url"] or "").strip() and (p["tfs_ultima_sync"] or "") <= limite:
                sincronizar_tfs(p["id"], dashboards=False)  # los dashboards se capturan antes de cada envío
                leidos.append(p["id"])
    return leidos


def ciclo_programador():
    while True:
        for tarea in (revisar_envios, revisar_sincronizaciones, revisar_publicacion, revisar_resumen_jefe):
            try:
                tarea()
            except Exception:  # noqa: BLE001
                app.logger.exception("Fallo en el programador")
        ULTIMO_LATIDO["t"] = datetime.now()
        time.sleep(INTERVALO_REVISION)


def humo_al_arrancar():
    """Pruebas de humo automáticas unos segundos después de iniciar."""
    time.sleep(INTERVALO_REVISION + 8)
    try:
        informe = humo.ejecutar(sys.modules[__name__], incluir_outlook=False)
        humo.guardar(sys.modules[__name__], informe)
        print("\n" + humo.texto(informe) + "\n")
    except Exception:  # noqa: BLE001
        app.logger.exception("No se pudieron ejecutar las pruebas de humo")


# --------------------------------------------------------------------------
# ¿Se actualizó el estatus desde el último envío? (v4.11)
# --------------------------------------------------------------------------
AVISO_HORAS = 48  # el operativo ve el aviso cuando faltan estas horas o menos para el envío


def huella_estatus(con, pid):
    """Huella de lo que captura el operativo (avance, nota y actividades manuales). Si no cambia entre dos
    envíos, el correo salió sin actualizar."""
    p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone()
    if not p:
        return None
    d = dict(leer_avance(p))
    d.pop("diseno_auto_v48", None)
    tareas = [[t["descripcion"] or "", t["estado"] or "", t["observaciones"] or ""] for t in con.execute(
        "SELECT * FROM tareas WHERE proyecto_id=? AND COALESCE(origen,'manual')<>'tfs' ORDER BY orden, id", (pid,))]
    base = json.dumps({"a": d, "n": (p["nota"] or "").strip(), "t": tareas}, sort_keys=True, ensure_ascii=False)
    return _hashlib.sha256(base.encode("utf-8")).hexdigest()[:20]


def aviso_sin_actualizar(con, p, ahora=None, horas=AVISO_HORAS):
    """dict si el estatus no ha cambiado desde el último envío y hay un envío automático próximo."""
    if not p["activo"] or not p["huella_envio"]:
        return None
    if huella_estatus(con, p["id"]) != p["huella_envio"]:
        return None
    ahora = ahora or datetime.now()
    prox = proximo_envio(p, ahora)
    if not prox:
        return None
    faltan = (prox - ahora).total_seconds() / 3600
    return {"proximo": prox, "horas": round(faltan, 1), "pronto": faltan <= horas, "ultimo": p["ultimo_envio"]}


def proximo_envio(p, ahora=None):
    ahora = ahora or datetime.now()
    dias = lista_dias(p["dias_envio"])
    if not p["activo"] or not dias or not p["hora_envio"]:
        return None
    h, mi = map(int, p["hora_envio"].split(":"))
    for i in range(0, 8):
        dia = (ahora + timedelta(days=i)).date()
        if dia.weekday() not in dias:
            continue
        cuando = datetime(dia.year, dia.month, dia.day, h, mi)
        if i == 0 and p["ultimo_envio"] == dia.isoformat():
            continue
        if i == 0 and cuando <= ahora:
            return ahora
        return cuando
    return None



# ==========================================================================
# Inicio de sesión y roles (v3.0)
# ==========================================================================
ROLES = {"jefe": "Jefe de área", "operativo": "Operativo"}
MAX_INTENTOS = 5
MINUTOS_BLOQUEO = 5
LIBRES = {"static", "login", "primera_cuenta", "registro", "recuperar", "restablecer", "logout", "demostracion_cerrar", "demostracion_perfil"}
SOLO_JEFE_PREFIJOS = ("equipo_", "cuentas_", "resumen_")
# Pantallas que usan los dos roles; todo lo demás es del operativo (sus proyectos y su estatus)
COMUNES = LIBRES | {"demostracion_perfil", "demostracion_accion", "configuracion", "probar_outlook", "probar_tfs", "prueba_dashboard_png", "mi_cuenta",
                    "guia", "guia_pasos", "guia_opinion", "guia_csv", "guia_borrar", "publicar_ahora",
                    "demostracion_abrir", "demostracion_reiniciar", "inicio",
                    "agenda", "agenda_agregar", "agenda_editar", "agenda_eliminar"}


def hay_cuentas(con=None):
    propia = con is None
    con = con or conectar()
    try:
        return bool(con.execute("SELECT 1 FROM cuentas WHERE activo=1 LIMIT 1").fetchone())
    finally:
        if propia:
            con.close()


def validar_clave(clave, usuario=""):
    """Política mínima: 8+ caracteres, letras y números, distinta del usuario."""
    if len(clave or "") < 8:
        return "La contraseña debe tener al menos 8 caracteres."
    if not re.search(r"[A-Za-zÁÉÍÓÚÑáéíóúñ]", clave) or not re.search(r"\d", clave):
        return "La contraseña debe combinar letras y números."
    if usuario and clave.strip().lower() == usuario.strip().lower():
        return "La contraseña no puede ser igual al usuario."
    return None


def crear_cuenta(con, usuario, nombre, correo, rol, clave, cambiar_clave=False, pendiente=False):
    usuario = (usuario or "").strip().lower()
    if not re.fullmatch(r"[a-z0-9._-]{3,40}", usuario):
        raise ValueError("El usuario debe tener de 3 a 40 letras, números, punto, guion o guion bajo (sin espacios).")
    if rol not in ROLES:
        raise ValueError("Rol no válido.")
    if not (nombre or "").strip():
        raise ValueError("Escribe el nombre de la persona.")
    error = validar_clave(clave, usuario)
    if error:
        raise ValueError(error)
    if con.execute("SELECT 1 FROM cuentas WHERE usuario=?", (usuario,)).fetchone():
        raise ValueError(f"Ya existe la cuenta «{usuario}».")
    correo = (correo or "").strip()
    if correo and not re.fullmatch(r"[^@\s]+@[^@\s]+\.[^@\s]+", correo):
        raise ValueError("El correo no es válido.")
    con.execute("INSERT INTO cuentas(usuario, nombre, correo, rol, hash, activo, creado, cambiar_clave, pendiente) "
                "VALUES (?,?,?,?,?,?,?,?,?)",
                (usuario, nombre.strip(), correo, rol, generate_password_hash(clave), 0 if pendiente else 1,
                 datetime.now().strftime("%Y-%m-%d %H:%M"), 1 if cambiar_clave else 0, 1 if pendiente else 0))


def cuenta_actual():
    return getattr(g, "cuenta", None)


def es_jefe():
    c = cuenta_actual()
    return bool(c and c["rol"] == "jefe")


def token_csrf():
    if "csrf" not in session:
        session["csrf"] = secrets.token_urlsafe(32)
    return session["csrf"]


def cliente_interno(rol="operativo"):
    """Cliente de pruebas con sesión ya iniciada (pruebas de humo y automáticas)."""
    cliente = app.test_client()
    with cliente.session_transaction() as s:
        s.update({"cuenta_id": 0, "interno": rol, "csrf": "interno"})
    cliente.environ_base["HTTP_X_CSRF_TOKEN"] = "interno"
    return cliente


def _destino_seguro(destino):
    return destino if destino and destino.startswith("/") and not destino.startswith("//") else None


@app.before_request
def exigir_sesion():
    g.cuenta = None
    ep = request.endpoint or ""
    if ep == "static":
        return None
    cid = session.get("cuenta_id")
    if cid == 0 and session.get("interno") in ROLES:
        g.cuenta = {"id": 0, "usuario": "sistema", "nombre": "Sistema", "correo": "", "rol": session["interno"]}
    elif cid:
        con = conectar()
        fila = con.execute("SELECT * FROM cuentas WHERE id=? AND activo=1", (cid,)).fetchone()
        con.close()
        if fila and session.get("huella") == fila["hash"][-16:]:
            g.cuenta = dict(fila)
        else:
            session.clear()
    # Protección contra envíos de formularios desde otros sitios
    if request.method == "POST":
        enviado = request.form.get("_csrf") or request.headers.get("X-CSRF-Token")
        if not session.get("csrf") or not enviado or not secrets.compare_digest(str(enviado), session["csrf"]):
            if ep in ("login", "primera_cuenta", "registro", "recuperar", "restablecer"):
                flash("La página estaba abierta desde hace mucho tiempo; vuelve a intentarlo.", "error")
                return redirect(request.path)
            abort(400, "Solicitud no válida (vuelve a cargar la página).")
    d = session.get("deshacer")
    if d and time.time() - d.get("t", 0) > 15 * 60:  # «Deshacer» se ofrece 15 minutos
        session.pop("deshacer", None)
    if ep in LIBRES:
        return None
    if g.cuenta is None:
        if not hay_cuentas():
            return redirect(url_for("primera_cuenta"))
        if request.method == "GET":
            return redirect(url_for("login", siguiente=request.full_path.rstrip("?")))
        return redirect(url_for("login"))
    if g.cuenta.get("cambiar_clave") and ep not in ("mi_cuenta",):
        flash("Por seguridad, cambia la contraseña temporal antes de continuar.", "error")
        return redirect(url_for("mi_cuenta"))
    if ep.startswith(SOLO_JEFE_PREFIJOS) and g.cuenta["rol"] != "jefe":
        abort(403)
    if g.cuenta["rol"] == "jefe" and ep and not ep.startswith(SOLO_JEFE_PREFIJOS) and ep not in COMUNES:
        # el jefe de área tiene sus propias pantallas: no captura estatus de proyectos
        return redirect(url_for("equipo_resumen"))
    if g.cuenta["rol"] == "operativo" and g.cuenta["id"]:
        pid = (request.view_args or {}).get("pid")
        if pid is not None and not proyecto_es_mio(pid):
            abort(403)
    return None


def remitente_actual(con=None):
    """Remitente (usuarios) de la cuenta operativa con la que se entró; lo crea o enlaza la primera vez."""
    c = cuenta_actual()
    if not c or not c["id"] or c["rol"] != "operativo":
        return None
    if getattr(g, "_remitente", None) is not None:
        return g._remitente
    propia = con is None
    con = con or conectar()
    try:
        fila = con.execute("SELECT usuario_id FROM cuentas WHERE id=?", (c["id"],)).fetchone()
        uid = fila["usuario_id"] if fila else None
        if uid and con.execute("SELECT 1 FROM usuarios WHERE id=?", (uid,)).fetchone():
            g._remitente = uid
            return uid
        uid = None
        if (c.get("correo") or "").strip():
            r = con.execute("SELECT id FROM usuarios WHERE LOWER(correo)=LOWER(?)", (c["correo"].strip(),)).fetchone()
            uid = r["id"] if r else None
        if uid is None:
            libres = con.execute("SELECT id FROM usuarios WHERE id NOT IN (SELECT usuario_id FROM cuentas "
                                 "WHERE usuario_id IS NOT NULL)").fetchall()
            operativos = con.execute("SELECT COUNT(*) FROM cuentas WHERE rol='operativo'").fetchone()[0]
            if len(libres) == 1 and operativos == 1:
                uid = libres[0]["id"]  # instalación de un solo operativo: sus proyectos existentes son suyos
        if uid is None:
            uid = con.execute("INSERT INTO usuarios(nombre, correo, firma) VALUES (?,?,?)",
                              (c["nombre"], c.get("correo") or "", c["nombre"])).lastrowid
        con.execute("UPDATE cuentas SET usuario_id=? WHERE id=?", (uid, c["id"]))
        con.commit()
        g._remitente = uid
        return uid
    finally:
        if propia:
            con.close()


def proyecto_es_mio(pid):
    uid = remitente_actual()
    if uid is None:
        return True
    con = conectar()
    fila = con.execute("SELECT usuario_id FROM proyectos WHERE id=?", (pid,)).fetchone()
    if not fila or fila["usuario_id"] == uid:
        con.close()
        return True
    cond, args = sql_mis_proyectos(uid, con)
    ok = con.execute(f"SELECT 1 FROM proyectos WHERE id=? AND {cond}", (pid,) + args).fetchone()
    con.close()
    return bool(ok)


@app.errorhandler(403)
def sin_permiso(_e):
    return render_template("sin_permiso.html"), 403


@app.context_processor
def _ctx_sesion():
    return {"cuenta": cuenta_actual(), "es_jefe": es_jefe(), "ROLES": ROLES,
            "csrf_token": token_csrf, "DEMO": DEMO, "CLAVE_DEMO": demo.CLAVE_DEMO if DEMO else ""}


def _iniciar_sesion(fila):
    session.clear()
    session.permanent = True
    session["cuenta_id"] = fila["id"]
    session["huella"] = fila["hash"][-16:]  # al cambiar la contraseña se cierran las demás sesiones
    session["csrf"] = secrets.token_urlsafe(32)


def _inicio_de(rol):
    if DEMO:
        return url_for("guia")
    return url_for("equipo_resumen") if rol == "jefe" else url_for("mis_proyectos")


@app.route("/login", methods=["GET", "POST"])
def login():
    con = conectar()
    try:
        if not hay_cuentas(con):
            return redirect(url_for("primera_cuenta"))
        if request.method == "POST":
            usuario = request.form.get("usuario", "").strip().lower()
            clave = request.form.get("clave", "")
            fila = con.execute("SELECT * FROM cuentas WHERE usuario=?", (usuario,)).fetchone()
            ahora = datetime.now()
            if fila and fila["bloqueado_hasta"] and fila["bloqueado_hasta"] > ahora.strftime("%Y-%m-%d %H:%M:%S"):
                flash(f"Cuenta bloqueada temporalmente por intentos fallidos. Intenta después de "
                      f"{fila['bloqueado_hasta'][11:16]}.", "error")
            elif fila and fila["pendiente"] and check_password_hash(fila["hash"], clave):
                flash("Tu cuenta de jefe de área está pendiente de aprobación. Pide a un jefe de área del sistema "
                      "que la apruebe en «Cuentas».", "error")
            elif fila and fila["activo"] and check_password_hash(fila["hash"], clave):
                con.execute("UPDATE cuentas SET intentos=0, bloqueado_hasta=NULL, ultimo_acceso=? WHERE id=?",
                            (ahora.strftime("%Y-%m-%d %H:%M"), fila["id"]))
                con.commit()
                _iniciar_sesion(fila)
                destino = _destino_seguro(request.args.get("siguiente"))
                if fila["rol"] != "jefe" and destino and destino.startswith(("/equipo", "/cuentas")):
                    destino = None
                return redirect(destino or _inicio_de(fila["rol"]))
            else:
                if fila:
                    intentos = (fila["intentos"] or 0) + 1
                    hasta = None
                    if intentos >= MAX_INTENTOS:
                        hasta = (ahora + timedelta(minutes=MINUTOS_BLOQUEO)).strftime("%Y-%m-%d %H:%M:%S")
                        intentos = 0
                    con.execute("UPDATE cuentas SET intentos=?, bloqueado_hasta=? WHERE id=?",
                                (intentos, hasta, fila["id"]))
                    con.commit()
                else:
                    check_password_hash(generate_password_hash("x"), clave)  # mismo tiempo de respuesta
                time.sleep(0.4)
                flash("Usuario o contraseña incorrectos.", "error")
        return render_template("login.html")
    finally:
        con.close()


@app.route("/primera-cuenta", methods=["GET", "POST"])
def primera_cuenta():
    """Solo existe mientras no haya ninguna cuenta: crea la primera (normalmente el jefe de área)."""
    con = conectar()
    try:
        if hay_cuentas(con):
            return redirect(url_for("login"))
        if request.method == "POST":
            f = request.form
            if f.get("clave") != f.get("clave2"):
                flash("Las contraseñas no coinciden.", "error")
            else:
                try:
                    crear_cuenta(con, f.get("usuario"), f.get("nombre"), f.get("correo"),
                                 f.get("rol", "jefe"), f.get("clave", ""))
                    con.commit()
                    fila = con.execute("SELECT * FROM cuentas WHERE usuario=?",
                                       (f.get("usuario", "").strip().lower(),)).fetchone()
                    _iniciar_sesion(fila)
                    flash("Cuenta creada. Bienvenido(a).", "ok")
                    return redirect(_inicio_de(fila["rol"]))
                except ValueError as e:
                    flash(str(e), "error")
        return render_template("primera_cuenta.html")
    finally:
        con.close()


@app.route("/registro", methods=["GET", "POST"])
def registro():
    """Crear cuenta desde la pantalla de inicio: operativo (activa al momento) o jefe de área
    (si ya existe un jefe, queda pendiente hasta que un jefe la apruebe)."""
    con = conectar()
    try:
        if not hay_cuentas(con):
            return redirect(url_for("primera_cuenta"))
        if request.method == "POST":
            f = request.form
            rol = f.get("rol", "operativo")
            if f.get("clave") != f.get("clave2"):
                flash("Las contraseñas no coinciden.", "error")
            else:
                hay_jefe = con.execute("SELECT 1 FROM cuentas WHERE rol='jefe' AND activo=1").fetchone()
                pendiente = rol == "jefe" and bool(hay_jefe)
                try:
                    crear_cuenta(con, f.get("usuario"), f.get("nombre"), f.get("correo"), rol, f.get("clave", ""),
                                 pendiente=pendiente)
                    con.commit()
                    if pendiente:
                        alerta("aviso", "Cuenta creada, pendiente de aprobación",
                               "Tu cuenta de jefe de área quedó registrada. Podrás entrar cuando un jefe de área "
                               "del sistema la apruebe en «Cuentas».")
                        return redirect(url_for("login"))
                    fila = con.execute("SELECT * FROM cuentas WHERE usuario=?",
                                       (f.get("usuario", "").strip().lower(),)).fetchone()
                    _iniciar_sesion(fila)
                    alerta("ok", "Cuenta creada", f"Bienvenido(a), {fila['nombre']}. Entraste como "
                                                  f"{ROLES[fila['rol']]}.")
                    return redirect(_inicio_de(fila["rol"]))
                except ValueError as e:
                    flash(str(e), "error")
        return render_template("registro.html", f=request.form)
    finally:
        con.close()


# ---- Restablecer contraseña por correo ------------------------------------
MINUTOS_ENLACE = 30
import hashlib as _hashlib  # noqa: E402


def _hash_token(token):
    return _hashlib.sha256(token.encode()).hexdigest()


def correo_cuenta(asunto, titulo, parrafos, boton=None):
    """HTML sencillo (y en ASCII) para los correos de la cuenta."""
    btn = (f'<p style="margin:22px 0"><a href="{html.escape(boton[1])}" style="background:#006657;color:#ffffff;'
           f'padding:10px 18px;border-radius:6px;text-decoration:none;font-weight:bold">{html.escape(boton[0])}</a></p>'
           f'<p style="font-size:12px;color:#5f6866">Si el botón no funciona, copia esta dirección en tu navegador:<br>'
           f'{html.escape(boton[1])}</p>') if boton else ""
    cuerpo = "".join(f'<p style="margin:0 0 12px">{p}</p>' for p in parrafos)
    return html_ascii(
        f'<!DOCTYPE html><html lang="es"><head><meta charset="utf-8"><title>{html.escape(asunto)}</title></head>'
        f'<body style="margin:0"><div style="font-family:Arial,Helvetica,sans-serif;font-size:11pt;color:#1b1b1b;'
        f'max-width:560px"><p style="font-size:16pt;font-weight:bold;color:#006657;margin:0 0 14px">'
        f'{html.escape(titulo)}</p>{cuerpo}{btn}<p style="font-size:12px;color:#5f6866;margin-top:20px">'
        f'Sistema de Coordinación de Estatus · mensaje automático, no lo respondas.</p></div></body></html>')


def enviar_correo_cuenta(para, asunto, html_cuerpo):
    """Envía un correo de la cuenta por Outlook (aunque esté en modo prueba: es para su dueño)."""
    if DEMO:
        return False, "demostración"
    try:
        outlook.enviar(para=para, cc="", asunto=asunto, html=html_cuerpo, remitente="", modo="enviar")
        return True, ""
    except outlook.ErrorOutlook as e:
        app.logger.warning("No se pudo enviar el correo de la cuenta: %s", e)
        return False, str(e)


@app.route("/recuperar", methods=["GET", "POST"])
def recuperar():
    """Pide el usuario o correo y envía un enlace de un solo uso para restablecer la contraseña."""
    enlace_demo = None
    if request.method == "POST":
        dato = request.form.get("dato", "").strip().lower()
        con = conectar()
        fila = con.execute("SELECT * FROM cuentas WHERE (LOWER(usuario)=? OR LOWER(correo)=?) AND activo=1",
                           (dato, dato)).fetchone() if dato else None
        aviso_general = ("Si el usuario o correo está registrado, te enviamos un correo con un enlace para "
                         f"restablecer tu contraseña. El enlace vale {MINUTOS_ENLACE} minutos y se usa una sola vez.")
        if fila and (fila["correo"] or "").strip():
            ahora = datetime.now()
            reciente = con.execute("SELECT 1 FROM restablecimientos WHERE cuenta_id=? AND usado=0 AND creado>?",
                                   (fila["id"], (ahora - timedelta(minutes=2)).strftime("%Y-%m-%d %H:%M:%S"))).fetchone()
            if not reciente:
                token = secrets.token_urlsafe(32)
                con.execute("UPDATE restablecimientos SET usado=1 WHERE cuenta_id=? AND usado=0", (fila["id"],))
                con.execute("INSERT INTO restablecimientos(cuenta_id, token_hash, creado, expira) VALUES (?,?,?,?)",
                            (fila["id"], _hash_token(token), ahora.strftime("%Y-%m-%d %H:%M:%S"),
                             (ahora + timedelta(minutes=MINUTOS_ENLACE)).strftime("%Y-%m-%d %H:%M:%S")))
                con.commit()
                enlace = url_for("restablecer", token=token, _external=True)
                asunto = "Restablecer tu contraseña · SICE"
                cuerpo = correo_cuenta(asunto, "Restablecer contraseña", [
                    f"Hola {html.escape(fila['nombre'])},",
                    f"Recibimos una solicitud para restablecer la contraseña de tu usuario "
                    f"<b>{html.escape(fila['usuario'])}</b>. Usa el botón para elegir una nueva; el enlace vale "
                    f"{MINUTOS_ENLACE} minutos y se usa una sola vez.",
                    "Ábrelo en el mismo equipo donde usas el sistema. Si tú no lo pediste, ignora este correo: "
                    "tu contraseña no cambia."], boton=("Restablecer mi contraseña", enlace))
                ok, error = enviar_correo_cuenta(fila["correo"], asunto, cuerpo)
                if DEMO:
                    enlace_demo = enlace
                elif not ok:
                    con.close()
                    alerta("error", "No se pudo enviar el correo",
                           "Outlook no respondió en este equipo. Abre Outlook (clásico) y vuelve a intentar, o pide "
                           "a tu jefe de área que restablezca tu contraseña en «Cuentas».")
                    return redirect(url_for("recuperar"))
        con.close()
        if not enlace_demo:
            alerta("ok", "Revisa tu correo", aviso_general)
            return redirect(url_for("login"))
    return render_template("recuperar.html", enlace_demo=enlace_demo)


def _token_valido(con, token):
    fila = con.execute("SELECT r.*, c.usuario, c.nombre, c.correo, c.rol FROM restablecimientos r "
                       "JOIN cuentas c ON c.id=r.cuenta_id WHERE r.token_hash=? AND r.usado=0 AND c.activo=1",
                       (_hash_token(token),)).fetchone()
    if not fila or fila["expira"] < datetime.now().strftime("%Y-%m-%d %H:%M:%S"):
        return None
    return fila


@app.route("/restablecer/<token>", methods=["GET", "POST"])
def restablecer(token):
    con = conectar()
    try:
        fila = _token_valido(con, token)
        if not fila:
            alerta("error", "Enlace no válido", "El enlace ya se usó o venció. Pide uno nuevo en «¿Olvidaste tu "
                                                "contraseña?».")
            return redirect(url_for("recuperar"))
        if request.method == "POST":
            nueva = request.form.get("nueva", "")
            if nueva != request.form.get("nueva2"):
                flash("Las contraseñas no coinciden.", "error")
            elif validar_clave(nueva, fila["usuario"]):
                flash(validar_clave(nueva, fila["usuario"]), "error")
            else:
                con.execute("UPDATE cuentas SET hash=?, cambiar_clave=0, intentos=0, bloqueado_hasta=NULL WHERE id=?",
                            (generate_password_hash(nueva), fila["cuenta_id"]))
                con.execute("UPDATE restablecimientos SET usado=1 WHERE cuenta_id=?", (fila["cuenta_id"],))
                con.commit()
                asunto = "Tu contraseña se cambió · SICE"
                enviar_correo_cuenta(fila["correo"], asunto, correo_cuenta(asunto, "Contraseña actualizada", [
                    f"Hola {html.escape(fila['nombre'])},",
                    f"Te confirmamos que la contraseña de tu usuario <b>{html.escape(fila['usuario'])}</b> se cambió "
                    f"el {datetime.now():%d/%m/%Y} a las {datetime.now():%H:%M}.",
                    "Si no fuiste tú, avisa de inmediato a tu jefe de área para que bloquee la cuenta."]))
                session.clear()
                alerta("ok", "Contraseña actualizada", "Ya puedes entrar con tu nueva contraseña. Te enviamos un "
                                                       "correo de confirmación.")
                return redirect(url_for("login"))
        return render_template("restablecer.html", fila=fila, token=token)
    finally:
        con.close()


@app.route("/logout", methods=["GET", "POST"])
def logout():
    session.clear()
    flash("Sesión cerrada.", "ok")
    return redirect(url_for("login"))


@app.route("/mi-cuenta", methods=["GET", "POST"])
def mi_cuenta():
    c = cuenta_actual()
    if request.method == "POST":
        if not c["id"]:
            abort(400)
        con = conectar()
        try:
            fila = con.execute("SELECT * FROM cuentas WHERE id=?", (c["id"],)).fetchone()
            f = request.form
            nueva = f.get("nueva", "")
            if not check_password_hash(fila["hash"], f.get("actual", "")):
                flash("La contraseña actual no es correcta.", "error")
            elif nueva != f.get("nueva2"):
                flash("Las contraseñas nuevas no coinciden.", "error")
            elif validar_clave(nueva, fila["usuario"]):
                flash(validar_clave(nueva, fila["usuario"]), "error")
            else:
                con.execute("UPDATE cuentas SET hash=?, cambiar_clave=0 WHERE id=?",
                            (generate_password_hash(nueva), c["id"]))
                con.commit()
                _iniciar_sesion(con.execute("SELECT * FROM cuentas WHERE id=?", (c["id"],)).fetchone())
                if (fila["correo"] or "").strip():
                    asunto = "Tu contraseña se cambió · SICE"
                    enviar_correo_cuenta(fila["correo"], asunto, correo_cuenta(asunto, "Contraseña actualizada", [
                        f"Hola {html.escape(fila['nombre'])},",
                        f"Te confirmamos que la contraseña de tu usuario <b>{html.escape(fila['usuario'])}</b> se "
                        f"cambió el {datetime.now():%d/%m/%Y} a las {datetime.now():%H:%M}.",
                        "Si no fuiste tú, avisa de inmediato a tu jefe de área."]))
                flash("Contraseña actualizada. Te enviamos un correo de confirmación.", "ok")
                return redirect(_inicio_de(fila["rol"]))
        finally:
            con.close()
    return render_template("mi_cuenta.html")


@app.route("/cuentas", methods=["GET", "POST"])
def cuentas_lista():
    con = conectar()
    try:
        if request.method == "POST":
            f = request.form
            try:
                crear_cuenta(con, f.get("usuario"), f.get("nombre"), f.get("correo"), f.get("rol", "operativo"),
                             f.get("clave", ""), cambiar_clave=True)
                con.commit()
                flash(f"Cuenta «{f.get('usuario', '').strip().lower()}» creada. Entrega la contraseña temporal "
                      "a la persona; el sistema le pedirá cambiarla al entrar.", "ok")
                return redirect(url_for("cuentas_lista"))
            except ValueError as e:
                flash(str(e), "error")
        filas = con.execute("SELECT * FROM cuentas ORDER BY rol, nombre").fetchall()
        return render_template("cuentas.html", filas=filas, sugerida=_clave_temporal())
    finally:
        con.close()


def _clave_temporal():
    letras = "abcdefghjkmnpqrstuvwxyz"
    return "".join(secrets.choice(letras) for _ in range(5)) + "".join(secrets.choice("23456789") for _ in range(4))


@app.post("/cuentas/<int:cid>/accion")
def cuentas_accion(cid):
    accion = request.form.get("accion")
    con = conectar()
    try:
        fila = con.execute("SELECT * FROM cuentas WHERE id=?", (cid,)).fetchone()
        if not fila:
            abort(404)
        propia = cuenta_actual()["id"] == cid
        jefes_activos = con.execute("SELECT COUNT(*) FROM cuentas WHERE rol='jefe' AND activo=1").fetchone()[0]
        ultimo_jefe = fila["rol"] == "jefe" and fila["activo"] and jefes_activos <= 1
        if accion == "restablecer":
            temporal = _clave_temporal()
            con.execute("UPDATE cuentas SET hash=?, cambiar_clave=1, intentos=0, bloqueado_hasta=NULL WHERE id=?",
                        (generate_password_hash(temporal), cid))
            flash(f"Contraseña temporal de «{fila['usuario']}»: {temporal}  — entrégala a la persona; "
                  "se le pedirá cambiarla al entrar.", "ok")
        elif accion == "desbloquear":
            con.execute("UPDATE cuentas SET intentos=0, bloqueado_hasta=NULL WHERE id=?", (cid,))
            flash(f"Cuenta «{fila['usuario']}» desbloqueada.", "ok")
        elif accion in ("activar", "desactivar"):
            if accion == "desactivar" and (propia or ultimo_jefe):
                flash("No puedes desactivar tu propia cuenta ni la última cuenta de jefe de área.", "error")
            else:
                con.execute("UPDATE cuentas SET activo=?, pendiente=0 WHERE id=?", (1 if accion == "activar" else 0, cid))
                flash(f"Cuenta «{fila['usuario']}» {'activada' if accion == 'activar' else 'desactivada'}.", "ok")
        elif accion == "rol":
            nuevo = request.form.get("rol")
            if nuevo not in ROLES:
                abort(400)
            if ultimo_jefe and nuevo != "jefe":
                flash("Debe quedar al menos una cuenta de jefe de área activa.", "error")
            else:
                con.execute("UPDATE cuentas SET rol=? WHERE id=?", (nuevo, cid))
                flash(f"«{fila['usuario']}» ahora es {ROLES[nuevo]}.", "ok")
        elif accion == "datos":
            con.execute("UPDATE cuentas SET nombre=?, correo=? WHERE id=?",
                        (request.form.get("nombre", fila["nombre"]).strip() or fila["nombre"],
                         request.form.get("correo", "").strip(), cid))
            flash("Datos actualizados.", "ok")
        con.commit()
    finally:
        con.close()
    return redirect(url_for("cuentas_lista"))


# ==========================================================================
# Publicación del estatus del operativo a la carpeta del equipo (v3.0)
# ==========================================================================
_candado_pub = threading.Lock()
ULTIMA_PUBLICACION = {}


def carpeta_equipo(cfg=None):
    if cfg is None:
        con = conectar()
        cfg = leer_config(con)
        con.close()
    return os.path.expandvars(os.path.expanduser((cfg.get("equipo_carpeta") or "").strip().strip('"')))


def publicar_equipo(motivo="", forzar=False):
    """Publica el estatus de este equipo de cómputo en la carpeta compartida. Nunca lanza excepciones."""
    carpeta = carpeta_equipo()
    if not carpeta:
        return False, "Sin carpeta del equipo configurada."
    with _candado_pub:
        try:
            ok, texto = equipo.publicar(sys.modules[__name__], carpeta, forzar=forzar)
        except Exception as e:  # noqa: BLE001
            ok, texto = False, f"{type(e).__name__}: {e}"
        ULTIMA_PUBLICACION.update(t=datetime.now(), ok=ok, texto=texto, motivo=motivo)
        con = conectar()
        con.execute("INSERT OR REPLACE INTO config(clave, valor) VALUES ('equipo_ultima_pub', ?)",
                    (f"{datetime.now():%Y-%m-%d %H:%M} · {'OK' if ok else 'ERROR'} · {texto}",))
        con.commit()
        con.close()
        return ok, texto


def publicar_en_segundo_plano(motivo):
    if carpeta_equipo():
        threading.Thread(target=publicar_equipo, args=(motivo,), daemon=True).start()


_publicacion_pendiente = {}


def programar_publicacion(motivo, segundos=None):
    """Agrupa varios cambios seguidos en una sola publicación."""
    if not carpeta_equipo():
        return
    t = _publicacion_pendiente.get("timer")
    if t and t.is_alive():
        return
    timer = threading.Timer(segundos or (1 if DEMO else 8), publicar_equipo, args=(motivo,))
    timer.daemon = True
    _publicacion_pendiente["timer"] = timer
    timer.start()


@app.after_request
def _publicar_tras_cambios(resp):
    ep = request.endpoint or ""
    if (request.method == "POST" and resp.status_code < 400 and ep not in LIBRES
            and not ep.startswith(SOLO_JEFE_PREFIJOS) and ep not in ("publicar_ahora", "mi_cuenta")
            and not app.testing and session.get("cuenta_id") != 0):
        try:
            programar_publicacion(ep)
        except Exception:  # noqa: BLE001
            pass
    return resp


def revisar_publicacion(ahora=None):
    """Cada 10 minutos: publica si algo cambió (y al menos cada hora para mostrar que sigue activo)."""
    ahora = ahora or datetime.now()
    ultima = ULTIMA_PUBLICACION.get("t")
    if carpeta_equipo() and (not ultima or ahora - ultima >= timedelta(minutes=10)):
        publicar_equipo("automática")


# ==========================================================================
# Vistas del jefe de área (v3.0)
# ==========================================================================
def _equipo_o_aviso():
    carpeta = carpeta_equipo()
    datos = equipo.leer_equipo(carpeta)
    return carpeta, datos


def _avance_reportado(p):
    """Total reportado en el estatus (análisis/diseño/ejecución); si no se capturó, el avance de TFS."""
    t = (p.get("estatus") or {}).get("total")
    return t if t is not None else p["avance"]["pct"]


def _resumen_equipo(datos):
    filas, sprints, inc_estado, inc_resp = [], {}, Counter(), Counter()
    kpi = Counter()
    for clave, e in datos:
        prs = e.get("proyectos", [])
        activos = [p for p in prs if p.get("activo")]
        abiertas = sum(p["incidencias"]["abiertas"] for p in prs)
        enviados = [x for x in e.get("envios", []) if x.get("estado") in ("enviado", "borrador")]
        errores = [x for x in e.get("envios", [])[:10] if x.get("estado") == "error"]
        prom = round(sum(_avance_reportado(p) for p in activos) / len(activos)) if activos else 0
        filas.append({"clave": clave, "nombre": e["operativo"]["nombre"], "correo": e["operativo"]["correo"],
                      "proyectos": len(prs), "activos": len(activos), "avance": prom, "abiertas": abiertas,
                      "ultimo_envio": enviados[0]["fecha"][:16] if enviados else "—",
                      "errores": len(errores), "generado": e.get("generado"),
                      "desactualizado": e.get("desactualizado"), "horas": e.get("horas_sin_publicar")})
        kpi["operativos"] += 1
        kpi["proyectos"] += len(activos)
        kpi["abiertas"] += abiertas
        kpi["cerradas"] += sum(p["incidencias"]["cerradas"] for p in prs)
        kpi["errores"] += len(errores)
        kpi["desactualizados"] += 1 if e.get("desactualizado") else 0
        hoy = datetime.now()
        kpi["envios_semana"] += sum(1 for x in enviados
                                    if x["fecha"][:10] >= (hoy - timedelta(days=hoy.weekday())).strftime("%Y-%m-%d"))
        for p in activos:
            s = sprints.setdefault(p["sprint"], {"sprint": p["sprint"], "proyectos": 0, "suma": 0,
                                                 "abiertas": 0, "cerradas": 0})
            s["proyectos"] += 1
            s["suma"] += _avance_reportado(p)
            s["abiertas"] += p["incidencias"]["abiertas"]
            s["cerradas"] += p["incidencias"]["cerradas"]
        for p in prs:
            inc_estado.update(p["incidencias"]["por_estado"])
            for r, d in p["incidencias"]["por_responsable"].items():
                inc_resp[r] += d["abiertos"]
    for s in sprints.values():
        s["avance"] = round(s["suma"] / s["proyectos"]) if s["proyectos"] else 0
    total_inc = kpi["abiertas"] + kpi["cerradas"]
    kpi["pct_cerradas"] = round(kpi["cerradas"] * 100 / total_inc) if total_inc else 0
    kpi["avance"] = round(sum(f["avance"] * f["activos"] for f in filas) / kpi["proyectos"]) if kpi["proyectos"] else 0
    return {"filas": filas, "kpi": kpi, "sprints": sorted(sprints.values(), key=lambda s: s["sprint"].lower()),
            "inc_estado": inc_estado.most_common(), "inc_resp": [x for x in inc_resp.most_common(10) if x[1]]}


def _dona_incidencias(por_estado, titulo="Incidencias por estado"):
    con = conectar()
    cerrados = conjunto(leer_config(con).get("tfs_estados_cerrados"))
    con.close()
    pares = sorted(por_estado, key=lambda x: -x[1])
    total = sum(n for _, n in pares)
    abiertas = sum(n for e, n in pares if (e or "").strip().lower() not in cerrados)
    segs = [{"etiqueta": e, "valor": n, "color": color_estado(e, cerrados)} for e, n in pares]
    return {"svg": graficas.dona(segs, centro=str(total), subcentro="incidencias", titulo=titulo),
            "ley": [dict(s, pct=round(s["valor"] * 100 / total) if total else 0) for s in segs],
            "total": total, "abiertas": abiertas}


def _buscar_operativo(datos, clave):
    for c, e in datos:
        if c == clave:
            return e
    abort(404)


def _filas_equipo(datos):
    """Operativos y proyectos del equipo para la pantalla «Equipo» (ventana 1)."""
    operativos, proyectos = [], []
    for clave, e in datos:
        prs = e.get("proyectos", [])
        activos = [p for p in prs if p.get("activo")]
        totales = [p["estatus"]["total"] for p in activos if (p.get("estatus") or {}).get("total") is not None]
        envios_ok = [x for x in e.get("envios", []) if x.get("estado") in ("enviado", "borrador")]
        operativos.append({
            "clave": clave, "nombre": e["operativo"]["nombre"], "correo": e["operativo"]["correo"],
            "proyectos": len(prs), "activos": len(activos),
            "avance": round(sum(totales) / len(totales), 2) if totales else None,
            "abiertas": sum(p["incidencias"]["abiertas"] for p in prs),
            "ultimo_envio": envios_ok[0]["fecha"][:16] if envios_ok else None,
            "errores": sum(1 for x in e.get("envios", [])[:10] if x.get("estado") == "error"),
            "desactualizado": e.get("desactualizado"), "generado": e.get("generado"),
            "horas": e.get("horas_sin_publicar")})
        for p in prs:
            ult = next((x for x in e.get("envios", []) if x.get("proyecto") == p["nombre"]
                        and x.get("estado") in ("enviado", "borrador")), None)
            proyectos.append({"clave": clave, "operativo": e["operativo"]["nombre"], "pid": p["id"],
                              "nombre": p["nombre"], "sprint": p.get("sprint"), "activo": p.get("activo"),
                              "estatus": p.get("estatus") or {}, "abiertas": p["incidencias"]["abiertas"],
                              "ultimo_envio": ult["fecha"][:16] if ult else None,
                              "proximo": p.get("proximo_envio")})
    proyectos.sort(key=lambda x: (not x["activo"], x["nombre"].lower()))
    return operativos, proyectos


def alertas_equipo(datos, ahora=None, horas=AVISO_HORAS):
    """Correos que salieron sin actualizar el avance y proyectos que saldrán igual si no se actualizan."""
    ahora = ahora or datetime.now()
    enviados, por_enviar = [], []
    for clave, e in datos:
        correos = set(e.get("correos") or [])
        for p in e.get("proyectos", []):
            if not p.get("activo"):
                continue
            ult = next((x for x in e.get("envios", []) if x.get("proyecto") == p["nombre"]
                        and x.get("estado") in ("enviado", "borrador")), None)
            base = {"clave": clave, "operativo": e["operativo"]["nombre"], "pid": p["id"], "proyecto": p["nombre"]}
            if ult and ult.get("sin_cambios"):
                archivo = None
                try:
                    f = datetime.strptime(ult["fecha"][:19], "%Y-%m-%d %H:%M:%S")
                    archivo = f"{f:%Y%m%d_%H%M%S}__{equipo.slug(p['nombre'])}__{equipo.slug(ult['estado'])}.html"
                except ValueError:
                    pass
                enviados.append(dict(base, fecha=ult["fecha"][:16], asunto=ult.get("asunto") or "",
                                     archivo=archivo if archivo in correos else None))
            if p.get("sin_actualizar") and p.get("proximo_envio"):
                try:
                    prox = datetime.strptime(p["proximo_envio"], "%Y-%m-%d %H:%M")
                except ValueError:
                    continue
                if (prox - ahora).total_seconds() / 3600 <= horas:
                    por_enviar.append(dict(base, proximo=prox, ultimo=p.get("ultimo_envio")))
    enviados.sort(key=lambda x: x["fecha"], reverse=True)
    por_enviar.sort(key=lambda x: x["proximo"])
    return {"enviados": enviados, "por_enviar": por_enviar, "total": len(enviados) + len(por_enviar)}


@app.route("/equipo")
def equipo_resumen():
    """Ventana 1: operativos a cargo y sus proyectos (al elegir uno se filtra el otro)."""
    carpeta, datos = _equipo_o_aviso()
    operativos, proyectos = _filas_equipo(datos)
    r = _resumen_equipo(datos)
    al = alertas_equipo(datos)
    marcas = {(x["clave"], x["pid"]): "enviado" for x in al["enviados"]}
    marcas.update({(x["clave"], x["pid"]): "por_enviar" for x in al["por_enviar"]})
    for p in proyectos:
        p["alerta"] = marcas.get((p["clave"], p["pid"]))
    return render_template("equipo.html", carpeta=carpeta, datos=datos, operativos=operativos,
                           proyectos=proyectos, r=r, sel=request.args.get("op", ""), alertas=al,
                           existe=bool(carpeta) and os.path.isdir(carpeta))


@app.route("/equipo/operativo/<clave>")
def equipo_operativo(clave):
    return redirect(url_for("equipo_resumen", op=clave))


@app.route("/equipo/operativo/<clave>/proyecto/<int:pid>")
def equipo_proyecto(clave, pid):
    """Ventana 2: resumen del estatus de un proyecto."""
    _, datos = _equipo_o_aviso()
    e = _buscar_operativo(datos, clave)
    p = next((x for x in e["proyectos"] if x["id"] == pid), None)
    if not p:
        abort(404)
    correos = [equipo.describir_correo(x, e) for x in e.get("correos", [])
               if f"__{equipo.slug(p['nombre'])}__" in x]
    envios = [x for x in e.get("envios", []) if x.get("proyecto") == p["nombre"]]
    return render_template("equipo_proyecto.html", e=e, clave=clave, p=p, correos=correos, envios=envios,
                           est=p.get("estatus") or {})


def _graficas_tfs(p, cerrados):
    """Dashboard de TFS de un proyecto a partir de lo publicado por el operativo."""
    items = p.get("items") or []
    abiertos = [h for h in items if (h["estado"] or "").strip().lower() not in cerrados]
    por_estado = Counter(h["estado"] or "Sin estado" for h in items)
    resp = {}
    for h in items:
        r = (h["asignado"] or "").split("<")[0].strip() or "Sin asignar"
        d = resp.setdefault(r, {"Abiertos": 0, "Cerrados": 0})
        d["Cerrados" if (h["estado"] or "").strip().lower() in cerrados else "Abiertos"] += 1
    meses = Counter((h["creado"] or "")[:7] for h in items if h.get("creado"))
    hus = p.get("hus") or []
    hus_ok = sum(1 for h in hus if (h["estado"] or "").strip().lower() in cerrados)
    sem = p.get("semanas") or []
    return {
        "hay": bool(items),
        "abiertos": sorted(abiertos, key=lambda h: (orden_severidad(h["severidad"]), str(h["id"]).zfill(12))),
        "dona": _dona_incidencias(list(por_estado.items()), "Hallazgos por estado"),
        "responsables": graficas.barras_apiladas(
            sorted(resp.items(), key=lambda x: -sum(x[1].values())),
            [("Abiertos", graficas.NARANJA), ("Cerrados", graficas.VERDE)]),
        "criticidad": graficas.barras(sorted(Counter(h["severidad"] for h in items if h["severidad"]).items(),
                                             key=lambda x: orden_severidad(x[0])), color="#b3261e"),
        "modulos": graficas.barras(Counter(h["area"] or "Sin módulo" for h in items).most_common(),
                                   color=graficas.SERIES[0]),
        "meses": graficas.columnas([(f"{MESES[int(k[5:7]) - 1][:3]} {k[2:4]}", v) for k, v in sorted(meses.items())
                                    if len(k) == 7 and k[5:7].isdigit()][-8:], color=graficas.SERIES[1]),
        "hus": graficas.dona(
            [{"etiqueta": "HU concluidas", "valor": hus_ok, "color": graficas.VERDE},
             {"etiqueta": "HU pendientes", "valor": len(hus) - hus_ok, "color": graficas.PISTA}],
            centro=f"{round(hus_ok * 100 / len(hus)) if hus else 0}%", subcentro=f"{hus_ok} de {len(hus)} HU",
            titulo="Historias de usuario") if hus else None,
        "semanas": graficas.columnas([(f"{w['semana'][8:10]}/{w['semana'][5:7]}", w["avance_cp"] or 0) for w in sem],
                                     color=graficas.SERIES[0]) if sem else None,
        "abiertas_sem": graficas.columnas([(f"{w['semana'][8:10]}/{w['semana'][5:7]}", w["abiertos"] or 0)
                                           for w in sem], color=graficas.NARANJA) if sem else None,
    }


@app.route("/equipo/dashboard")
def equipo_dashboard():
    """Ventana 3: dashboard general del equipo o dashboard de TFS de un proyecto."""
    carpeta, datos = _equipo_o_aviso()
    operativos, proyectos = _filas_equipo(datos)
    con = conectar()
    cerrados = conjunto(leer_config(con).get("tfs_estados_cerrados"))
    con.close()
    sel = request.args.get("p", "")
    if sel:
        clave, _, pid = sel.partition(":")
        e = _buscar_operativo(datos, clave)
        p = next((x for x in e["proyectos"] if str(x["id"]) == pid), None)
        if not p:
            abort(404)
        return render_template("equipo_dashboard.html", vista="proyecto", proyectos=proyectos, sel=sel, e=e,
                               clave=clave, p=p, est=p.get("estatus") or {}, gr=_graficas_tfs(p, cerrados))
    r = _resumen_equipo(datos)
    r["dona"] = _dona_incidencias(r["inc_estado"])
    # incidencias abiertas de todo el equipo, con filtros
    filas = []
    crit = Counter()
    for clave, e in datos:
        for p in e["proyectos"]:
            for h in p["incidencias"]["abiertas_lista"]:
                filas.append(dict(h, operativo=e["operativo"]["nombre"], clave=clave, proyecto=p["nombre"],
                                  pid=p["id"], sprint=p["sprint"]))
                crit[h.get("severidad") or "Sin criticidad"] += 1
    f = request.args
    opciones = {k: sorted({x[k] for x in filas if x[k]}) for k in ("operativo", "proyecto", "sprint", "estado",
                                                                   "severidad", "asignado")}
    for k in opciones:
        if f.get(k):
            filas = [x for x in filas if x[k] == f.get(k)]
    filas.sort(key=lambda x: (orden_severidad(x["severidad"]), x["creado"]))
    return render_template("equipo_dashboard.html", vista="general", proyectos=proyectos, operativos=operativos,
                           sel="", r=r, filas=filas, opciones=opciones, f=f, carpeta=carpeta,
                           criticidad=graficas.barras(sorted(crit.items(), key=lambda x: orden_severidad(x[0])),
                                                      color="#b3261e"))


@app.route("/equipo/incidencias")
def equipo_incidencias():
    return redirect(url_for("equipo_dashboard", **request.args) + "#incidencias")


@app.route("/equipo/correos")
def equipo_correos():
    """Correos de estatus del equipo (para verlos y responderlos) y el resumen automático del jefe."""
    _, datos = _equipo_o_aviso()
    lista = []
    for clave, e in datos:
        envios = e.get("envios", [])
        for x in e.get("correos", []):
            d = equipo.describir_correo(x, e)
            env = next((v for v in envios if v.get("proyecto") == d["proyecto"]
                        and (v.get("fecha") or "")[:16] == d["fecha"]), None)
            d.update(operativo=e["operativo"]["nombre"], correo=e["operativo"]["correo"], clave=clave,
                     sin_cambios=bool((env or {}).get("sin_cambios")),
                     asunto=(env or {}).get("asunto") or f"Estatus del proyecto {d['proyecto']}")
            lista.append(d)
    lista.sort(key=lambda d: d["archivo"][:15], reverse=True)
    con = conectar()
    cfg = leer_config(con)
    con.close()
    return render_template("equipo_correos.html", lista=lista[:200], cfg=cfg, ultimo_resumen=cfg.get("resumen_ultimo"))

# ---- Correo automático de resumen para el jefe de área ----------------------
def datos_resumen_equipo(momento=None):
    momento = momento or datetime.now()
    carpeta = carpeta_equipo()
    datos = equipo.leer_equipo(carpeta)
    operativos, proyectos = _filas_equipo(datos)
    r = _resumen_equipo(datos)
    asunto = f"Resumen de avance del equipo - Semana {texto_semana(momento.date())}"
    html = render_template("correo_equipo.html", operativos=operativos, proyectos=proyectos, r=r,
                           fecha=fecha_larga(momento.date()), asunto=asunto, fmt_pct=fmt_pct,
                           alertas=alertas_equipo(datos, momento))
    return {"asunto": asunto, "html": html, "operativos": operativos, "proyectos": proyectos}


def enviar_resumen_equipo(origen="manual", momento=None):
    """Envía (o guarda, en modo prueba) el resumen del equipo al jefe de área. Devuelve (ok, texto)."""
    momento = momento or datetime.now()
    with app.app_context(), app.test_request_context():
        con = conectar()
        cfg = leer_config(con)
        jefe = con.execute("SELECT * FROM cuentas WHERE rol='jefe' AND activo=1 AND COALESCE(correo,'')<>'' "
                           "ORDER BY id LIMIT 1").fetchone()
        con.close()
        para = (cfg.get("resumen_para") or "").strip() or (jefe["correo"] if jefe else "")
        if not separar_correos(para):
            return False, "Escribe a quién se envía el resumen (Configuración → Resumen automático)."
        d = datos_resumen_equipo(momento)
        if not d["operativos"]:
            return False, "La carpeta del equipo no tiene publicaciones todavía; no hay nada que resumir."
        try:
            if cfg.get("modo_prueba") == "1":
                os.makedirs(SALIDA, exist_ok=True)
                ruta = os.path.join(SALIDA, f"{momento:%Y%m%d_%H%M%S}_resumen_equipo.html")
                with open(ruta, "w", encoding="utf-8") as fh:
                    fh.write(d["html"])
                estado, detalle = "modo prueba", f"Guardado en {ruta}"
            else:
                r = outlook.enviar(para="; ".join(separar_correos(para)), cc="", asunto=d["asunto"], html=d["html"],
                                   remitente=jefe["correo"] if jefe else "", modo=cfg.get("outlook_modo", "enviar"))
                estado = "borrador" if cfg.get("outlook_modo") == "borrador" else "enviado"
                detalle = f"Outlook ({r.get('cuenta')}): {r.get('detalle')}"
            ok = True
        except Exception as e:  # noqa: BLE001
            ok, estado, detalle = False, "error", f"{type(e).__name__}: {e}"
        con = conectar()
        con.execute("INSERT INTO historial(proyecto_id, proyecto_nombre, fecha, origen, destinatarios, asunto, "
                    "estado, detalle) VALUES (NULL,?,?,?,?,?,?,?)",
                    ("Resumen del equipo", momento.strftime("%Y-%m-%d %H:%M:%S"), origen, para, d["asunto"],
                     estado, detalle))
        if ok:
            con.execute("INSERT OR REPLACE INTO config(clave, valor) VALUES ('resumen_ultimo', ?)",
                        (momento.strftime("%Y-%m-%d %H:%M"),))
        con.commit()
        con.close()
        textos = {"modo prueba": "Resumen generado en modo prueba (no se envió). ",
                  "enviado": f"Resumen enviado a {para}. ", "borrador": "Resumen guardado en Borradores de Outlook. ",
                  "error": "No se pudo enviar el resumen: "}
        return ok, textos[estado] + detalle


def revisar_resumen_jefe(ahora=None):
    if DEMO:
        return False
    ahora = ahora or datetime.now()
    con = conectar()
    cfg = leer_config(con)
    hay_jefe = con.execute("SELECT 1 FROM cuentas WHERE rol='jefe' AND activo=1").fetchone()
    con.close()
    if (cfg.get("resumen_activo") != "1" or not hay_jefe or not carpeta_equipo(cfg)
            or ahora.weekday() not in lista_dias(cfg.get("resumen_dias"))
            or (cfg.get("resumen_hora") or "99:99") > ahora.strftime("%H:%M")
            or (cfg.get("resumen_ultimo") or "")[:10] == ahora.date().isoformat()):
        return False
    ok, texto = enviar_resumen_equipo("programado", ahora)
    app.logger.info("Resumen del equipo: %s", texto)
    return ok


@app.route("/equipo/resumen")
def resumen_vista():
    return Response(datos_resumen_equipo()["html"], mimetype="text/html")


@app.post("/equipo/resumen/enviar")
def resumen_enviar():
    ok, texto = enviar_resumen_equipo("manual")
    alerta("ok" if ok else "error", "Resumen del equipo" if ok else "No se envió el resumen", texto)
    return redirect(url_for("equipo_correos"))


@app.route("/equipo/correo/<clave>/<archivo>")
def equipo_correo(clave, archivo):
    carpeta = carpeta_equipo()
    if not archivo.endswith(".html"):
        abort(404)
    try:
        ruta = equipo.ruta_segura(carpeta, clave, "correos", archivo)
    except ValueError:
        abort(404)
    if not os.path.isfile(ruta):
        abort(404)
    with open(ruta, encoding="utf-8", errors="replace") as fh:
        contenido = fh.read()
    resp = Response(contenido, mimetype="text/html")
    # El correo se muestra sin scripts ni conexiones externas
    resp.headers["Content-Security-Policy"] = "default-src 'none'; img-src data:; style-src 'unsafe-inline'; sandbox"
    return resp


@app.route("/equipo/img/<clave>/<archivo>")
def equipo_img(clave, archivo):
    carpeta = carpeta_equipo()
    if not re.fullmatch(r"[\w.-]+\.png", archivo):
        abort(404)
    try:
        ruta = equipo.ruta_segura(carpeta, clave, "img", archivo)
    except ValueError:
        abort(404)
    if not os.path.isfile(ruta):
        abort(404)
    with open(ruta, "rb") as fh:
        return Response(fh.read(), mimetype="image/png")


@app.route("/equipo/carpeta", methods=["GET", "POST"])
def equipo_carpeta_vista():
    """Configuración de la carpeta del equipo (también la usa el operativo para publicar)."""
    return redirect(url_for("configuracion") + "#equipo")


@app.post("/publicar-ahora")
def publicar_ahora():
    ok, texto = publicar_equipo("manual", forzar=True)
    flash(("Estatus publicado en la carpeta del equipo. " if ok else "No se pudo publicar: ") + texto,
          "ok" if ok else "error")
    return redirect(request.referrer or url_for("dashboard"))


# ==========================================================================
# Guía del sistema, evaluación de pantallas y demostración (v3.1)
# ==========================================================================
PASOS_JEFE = [
    ("equipo", "/equipo", ".col-op", "Tus operativos",
     "Todos los operativos a tu cargo con su avance, incidencias abiertas y si su información está al día. "
     "Haz clic en uno para ver solo sus proyectos."),
    ("equipo", "/equipo", ".col-proy", "Sus proyectos",
     "Los proyectos con Análisis, Diseño, Ejecución y Total reportado. El nombre del operativo filtra la lista; "
     "el nombre del proyecto abre su resumen."),
    ("resumen_proyecto", "/equipo/operativo/{clave}/proyecto/{pid}", ".kpis", "Resumen del proyecto",
     "El estatus del proyecto: porcentajes, actividades de la semana, incidencias, ejecución y sus correos "
     "(con «Responder» para contestarle al operativo)."),
    ("dashboard_proyecto", "/equipo/dashboard?p={clave}:{pid}", ".rejilla-2", "Dashboard del proyecto (TFS)",
     "Gráficas de TFS del proyecto: hallazgos por estado, responsable, criticidad y módulo, historias de usuario, "
     "tendencia y dashboards capturados."),
    ("dashboard_general", "/equipo/dashboard", ".kpis", "Dashboard general",
     "Todo el equipo: avance por operativo y por sprint o ciclo, incidencias por estado y criticidad."),
    ("dashboard_general", "/equipo/dashboard", "#incidencias", "Incidencias del equipo",
     "Todas las incidencias abiertas con filtros por operativo, proyecto, sprint, estado, criticidad o responsable."),
    ("correos", "/equipo/correos", ".tarjeta-demo", "Resumen automático",
     "Un correo con el avance de todo el equipo que te llega solo (día y hora en Configuración) para que lo "
     "revises y respondas."),
    ("correos", "/equipo/correos", "table.lista", "Correos de tus operativos",
     "Cada estatus enviado, tal como salió. «Ver» lo abre aquí y «Responder» te abre Outlook para contestar."),
    ("cuentas", "/cuentas", "main .tarjeta", "Cuentas",
     "Alta de operativos, cambio de rol, contraseñas temporales y desbloqueo."),
    ("configuracion", "/configuracion", "#resumen", "Configuración",
     "Programa tu resumen automático y la carpeta del equipo desde la que ves a tus operativos."),
]
PASOS_OPERATIVO = [
    ("mis_proyectos", "/mis-proyectos", ".rejilla-mis", "Mis proyectos",
     "Tus proyectos con su Análisis, Diseño, Ejecución y Total, el estado del último correo y el próximo envío. "
     "Elige uno para actualizarlo."),
    ("estatus", "/proyectos/{pid}/avance", ".pct-estatus", "1 · Estatus: avance",
     "Captura Análisis %. Diseño se calcula con los CP de la sección 3 (o lo capturas a mano) y Ejecución sale "
     "de la misma tabla; el Total se calcula solo, igual que en el correo."),
    ("estatus", "/proyectos/{pid}/avance", "#tabla-tareas", "1 · Estatus: actividades",
     "Las actividades de la semana con su estado y observaciones. Más abajo: ejecución de casos de prueba "
     "(se puede cargar el Excel SGMP), nota y enlaces de TFS y SharePoint."),
    ("tfs", "/proyectos/{pid}/importar", "main .tarjeta", "2 · Datos de TFS",
     "Trae hallazgos y dashboards de TFS con tu usuario de Windows, o pega una imagen o los datos copiados."),
    ("dashboard", "/proyectos/{pid}/dashboard", ".kpis", "3 · Dashboard",
     "Las gráficas del proyecto con los datos de TFS: hallazgos por estado, responsable y criticidad, y tendencia."),
    ("correo", "/proyectos/{pid}/vista-previa", "main .acciones", "4 · Correo y envío",
     "Así se verá el correo. Puedes enviarte una prueba o enviarlo ya; si no, sale solo el día y hora programados."),
    ("ajustes", "/proyectos/{pid}/editar", "#tfs", "Ajustes del proyecto",
     "Lo que casi no cambia: horario de dailys (o búscalo en Teams), destinatarios, día y hora de envío, "
     "enlaces de TFS y textos fijos del correo."),
    ("historial", "/historial", "main .tarjeta", "Historial",
     "Cada envío con fecha, destinatarios y resultado."),
    ("configuracion", "/configuracion", "#copia-jefe", "Copia a tu jefe de área",
     "Con su correo aquí, cada estatus le llega en copia para que pueda responderte."),
    ("configuracion", "/configuracion", "#equipo", "Carpeta del equipo",
     "Tu sistema publica ahí tu avance para que tu jefe de área lo vea sin pedirte reportes."),
]
OPINIONES = {"util": "Útil", "mejorar": "Mejorar", "descartar": "Descartar"}


def pasos_guia():
    """Pasos de la guía para la cuenta actual, con rutas reales (primer proyecto / primer operativo)."""
    con = conectar()
    uid = remitente_actual(con)
    cond, args = sql_mis_proyectos(uid, con) if uid else ("", ())
    fila = con.execute("SELECT id FROM proyectos" + (f" WHERE {cond}" if uid else "") +
                       " ORDER BY activo DESC, id LIMIT 1", args).fetchone()
    con.close()
    pid = fila["id"] if fila else None
    datos = equipo.leer_equipo(carpeta_equipo()) if es_jefe() else []
    clave, pid_eq = None, None
    for c, e in sorted(datos, key=lambda x: -len(x[1].get("correos", []))):
        if e.get("proyectos"):
            clave, pid_eq = c, e["proyectos"][0]["id"]
            break
    salida = []
    for lista in ((PASOS_JEFE,) if es_jefe() else (PASOS_OPERATIVO,)):
        for pantalla, ruta, sel, titulo, texto in lista:
            if "{clave}" in ruta and not clave or "{pid}" in ruta and (
                    pid_eq if ruta.startswith("/equipo") else pid) is None:
                continue
            ruta = ruta.replace("{clave}", clave or "").replace(
                "{pid}", str(pid_eq if ruta.startswith("/equipo") else pid))
            salida.append({"pantalla": pantalla, "ruta": ruta, "sel": sel, "titulo": titulo, "texto": texto})
    salida.append({"pantalla": "fin", "ruta": "/guia", "sel": "#resultado-evaluacion", "titulo": "¡Listo!",
                   "texto": "Aquí ves el resumen de lo que marcaste como útil, por mejorar o por descartar. "
                            "Puedes descargarlo y repetir la guía cuando quieras."})
    return salida


@app.route("/guia")
def guia():
    con = conectar()
    filas = con.execute("SELECT * FROM evaluaciones ORDER BY id DESC").fetchall()
    con.close()
    resumen = {}
    for f in filas:
        r = resumen.setdefault(f["pantalla"], {"util": 0, "mejorar": 0, "descartar": 0, "comentarios": []})
        if f["opinion"] in r:
            r[f["opinion"]] += 1
        if (f["comentario"] or "").strip():
            r["comentarios"].append(f["comentario"].strip())
    pasos = pasos_guia()
    titulos = {}
    for pso in pasos:
        titulos.setdefault(pso["pantalla"], pso["titulo"])
    return render_template("guia.html", pasos=pasos, resumen=resumen, titulos=titulos, OPINIONES=OPINIONES,
                           demo_activa=_demo_activa())


@app.route("/guia/pasos.json")
def guia_pasos():
    if DEMO and request.args.get("recorrido") == "interaccion":
        return {"pasos": PASOS_INTERACCION, "opiniones": list(OPINIONES.items()), "recorrido": "interaccion",
                "rol": cuenta_actual()["rol"]}
    return {"pasos": pasos_guia(), "opiniones": list(OPINIONES.items())}


# ---- Demostración: cómo interactúan el operativo y el jefe de área ----------------
CLAVE_OP_DEMO = "usuario.ejemplo.demo"
PASOS_INTERACCION = [
    {"rol": "operativo", "pantalla": "i_mis", "ruta": "/mis-proyectos", "sel": ".rejilla-mis",
     "titulo": "1 · Operativo: sus proyectos",
     "texto": "Raúl (operativo) entra y ve sus proyectos: 2 como líder y MOCE como integrante. «Receta Colectiva» es el que va a actualizar. "
              "Vamos a actualizar su estatus de la semana."},
    {"rol": "operativo", "pantalla": "i_estatus", "ruta": "/proyectos/1/avance", "sel": ".pct-estatus",
     "titulo": "2 · Operativo: actualiza el estatus",
     "texto": "Completa el diseño de los CP y avanza la ejecución; Diseño y Total se recalculan solos. Puedes hacerlo a mano y "
              "presionar «Guardar», o usar el botón de abajo.",
     "accion": "actualizar_estatus", "boton": "▶ Actualizar el estatus por mí"},
    {"rol": "operativo", "pantalla": "i_correo", "ruta": "/proyectos/1/vista-previa", "sel": "main .acciones",
     "titulo": "3 · Operativo: envía el correo",
     "texto": "El correo ya trae el nuevo avance. Al enviarlo, la jefa lo recibe en copia y el sistema publica el "
              "estatus en la carpeta del equipo (en la demostración no sale ningún correo real).",
     "accion": "enviar_correo", "boton": "▶ Enviar el estatus"},
    {"rol": "jefe", "pantalla": "i_equipo", "ruta": "/equipo?op=" + CLAVE_OP_DEMO, "sel": ".col-proy",
     "titulo": "4 · Jefa: ve el avance al momento",
     "texto": "Laura (jefa de área) entra a «Equipo»: «Receta Colectiva» ya muestra el nuevo Diseño y Total, "
              "sin que Raúl le mande un reporte aparte."},
    {"rol": "jefe", "pantalla": "i_resumen", "ruta": "/equipo/operativo/" + CLAVE_OP_DEMO + "/proyecto/1",
     "sel": ".kpis", "titulo": "5 · Jefa: resumen del proyecto",
     "texto": "Análisis, Diseño, Ejecución y Total, las actividades de la semana, las incidencias y el correo "
              "recién enviado."},
    {"rol": "jefe", "pantalla": "i_dash", "ruta": "/equipo/dashboard?p=" + CLAVE_OP_DEMO + ":1", "sel": ".rejilla-2",
     "titulo": "6 · Jefa: dashboard de TFS del proyecto",
     "texto": "Las gráficas de TFS del proyecto: hallazgos por estado, responsable, criticidad y módulo."},
    {"rol": "jefe", "pantalla": "i_correos", "ruta": "/equipo/correos", "sel": "table.lista",
     "titulo": "7 · Jefa: lee y responde",
     "texto": "El correo de Raúl aparece arriba. «Ver» lo abre tal como salió y «Responder» abre Outlook con "
              "«RE: Estatus del proyecto…» dirigido a Raúl."},
    {"rol": "jefe", "pantalla": "i_resumen_auto", "ruta": "/equipo/correos", "sel": ".tarjeta-demo",
     "titulo": "8 · Jefa: resumen automático del equipo",
     "texto": "Cada semana le llega a la jefa un correo con el avance de todos sus operativos. "
              "Pruébalo con el botón de abajo y luego «Ver resumen».",
     "accion": "resumen_jefe", "boton": "▶ Generar el resumen"},
    {"rol": "operativo", "pantalla": "i_copia", "ruta": "/configuracion", "sel": "#copia-jefe",
     "titulo": "9 · Operativo: copia a su jefa",
     "texto": "Así queda conectado el operativo con su jefa: con este correo, cada estatus le llega en copia; "
              "y la carpeta del equipo (más abajo) hace que su avance aparezca en las pantallas de la jefa."},
    {"rol": "operativo", "pantalla": "fin", "ruta": "/guia", "sel": ".tarjeta-demo", "titulo": "¡Listo!",
     "texto": "Ese es el ciclo completo: el operativo actualiza y envía, la jefa ve, revisa y responde. "
              "Usa «Ver como» en la franja amarilla para cambiar de perfil cuando quieras."},
]


@app.route("/demostracion/perfil/<rol>")
def demostracion_perfil(rol):
    """Solo en la demostración: cambia entre la cuenta del operativo y la de la jefa."""
    if not DEMO or rol not in ROLES:
        abort(404)
    usuario = "demo.jefe" if rol == "jefe" else "demo.operativo"
    con = conectar()
    fila = con.execute("SELECT * FROM cuentas WHERE usuario=?", (usuario,)).fetchone()
    con.close()
    if not fila:
        abort(404)
    _iniciar_sesion(fila)
    destino = _destino_seguro(request.args.get("siguiente"))
    return redirect(destino or _inicio_de(rol).replace("?iniciar=1", ""))


@app.post("/demostracion/accion/<nombre>")
def demostracion_accion(nombre):
    """Solo en la demostración: hace por el usuario un paso del recorrido de interacción."""
    if not DEMO:
        abort(404)
    con = conectar()
    try:
        if nombre == "actualizar_estatus":
            p = con.execute("SELECT * FROM proyectos WHERE id=1").fetchone()
            d = leer_avance(p)
            for a in d["resumen"]["actividades"]:
                if RE_DISENO.search(a["nombre"]):
                    a["avance"] = 100
            total_cp = 0
            for f in d["ejecucion"]["filas"]:
                if f["nombre"].startswith(("HU003", "Notificaciones")):
                    f.update(exitosos=22, fallidos=3, pendientes="", obs="Se ejecutaron en el ambiente de QA")
                if f["nombre"].startswith(("HU004", "Reagendar")):
                    f.update(exitosos=13, fallidos=1, pendientes="", obs="")
                total_cp += _ent(f.get("total"))
            d["ejecucion"]["identificados"] = str(total_cp)  # todos los CP identificados ya están diseñados
            con.execute("UPDATE proyectos SET avance_json=?, nota=? WHERE id=1",
                        (json.dumps(d, ensure_ascii=False),
                         "Se concluyó el diseño de casos de prueba y avanzó la ejecución del surtido en farmacia."))
            con.execute("UPDATE tareas SET estado='Concluido', observaciones='Diseño al 100%' "
                        "WHERE proyecto_id=1 AND descripcion LIKE 'Diseño%'")
            con.execute("UPDATE casos SET disenados=identificados WHERE proyecto_id=1")
            con.commit()
            texto = "Estatus actualizado: Diseño 100% y más casos ejecutados."
        elif nombre == "enviar_correo":
            con.close()
            con = None
            ok, texto = enviar_estatus(1, origen="manual")
            c2 = conectar()
            c2.execute("UPDATE historial SET estado='enviado', detalle='Demostración: correo generado, no se envió.' "
                       "WHERE id=(SELECT MAX(id) FROM historial WHERE proyecto_id=1)")
            c2.commit()
            c2.close()
            carpeta = carpeta_equipo()
            dest = os.path.join(carpeta, CLAVE_OP_DEMO, "correos")
            if os.path.isdir(dest):
                for f in os.listdir(dest):
                    if "__modo_prueba" in f:
                        os.replace(os.path.join(dest, f), os.path.join(dest, f.replace("__modo_prueba", "__enviado")))
            texto = "Correo enviado (en la demostración se genera sin salir) con copia a la jefa."
        elif nombre == "resumen_jefe":
            con.close()
            con = None
            ok, texto = enviar_resumen_equipo("manual")
            texto = "Resumen del equipo generado. Ábrelo con «Ver resumen»."
        else:
            abort(404)
    finally:
        if con:
            con.close()
    publicar_equipo("demostración", forzar=True)
    return {"ok": True, "texto": texto}



@app.post("/guia/opinion")
def guia_opinion():
    d = request.get_json(silent=True) or request.form
    opinion = d.get("opinion")
    if opinion not in OPINIONES:
        abort(400)
    con = conectar()
    con.execute("INSERT INTO evaluaciones(pantalla, opinion, comentario, cuenta, fecha) VALUES (?,?,?,?,?)",
                (str(d.get("pantalla", ""))[:60], opinion, str(d.get("comentario", ""))[:1000],
                 cuenta_actual()["usuario"], datetime.now().strftime("%Y-%m-%d %H:%M")))
    con.commit()
    con.close()
    return {"ok": True}


@app.route("/guia/evaluacion.csv")
def guia_csv():
    import csv
    import io
    con = conectar()
    filas = con.execute("SELECT fecha, cuenta, pantalla, opinion, comentario FROM evaluaciones ORDER BY id").fetchall()
    con.close()
    buf = io.StringIO()
    w = csv.writer(buf)
    w.writerow(["Fecha", "Cuenta", "Pantalla", "Opinión", "Comentario"])
    for f in filas:
        w.writerow([f["fecha"], f["cuenta"], f["pantalla"], OPINIONES.get(f["opinion"], f["opinion"]), f["comentario"]])
    return Response("﻿" + buf.getvalue(), mimetype="text/csv",
                    headers={"Content-Disposition": "attachment; filename=evaluacion_sistema.csv"})


@app.post("/guia/evaluacion/borrar")
def guia_borrar():
    con = conectar()
    con.execute("DELETE FROM evaluaciones")
    con.commit()
    con.close()
    flash("Evaluación borrada.", "ok")
    return redirect(url_for("guia"))


def _demo_activa():
    import socket
    if DEMO:
        return True
    try:
        with socket.create_connection(("127.0.0.1", PUERTO_DEMO), timeout=0.3):
            return True
    except OSError:
        return False


@app.post("/demostracion/abrir")
def demostracion_abrir():
    """Arranca (si no está) la instancia de demostración en el puerto 5001 y la abre."""
    if DEMO:
        return redirect(url_for("guia"))
    destino = f"http://127.0.0.1:{PUERTO_DEMO}/login"
    if not _demo_activa():
        import subprocess
        env = dict(os.environ, ESTATUS_DEMO="1", ESTATUS_PUERTO=str(PUERTO_DEMO), ESTATUS_NO_NAVEGADOR="1")
        env.pop("ESTATUS_DB", None)
        env.pop("ESTATUS_SECRET", None)
        subprocess.Popen([sys.executable, os.path.join(BASE, "app.py")], cwd=BASE, env=env,
                         stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                         creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
        for _ in range(120):
            time.sleep(0.5)
            if _demo_activa():
                break
        else:
            flash("No se pudo iniciar la demostración. Ábrela con demo.bat para ver el detalle.", "error")
            return redirect(url_for("guia"))
    return redirect(destino)


@app.post("/demostracion/reiniciar")
def demostracion_reiniciar():
    if not DEMO:
        abort(404)
    demo.preparar(sys.modules[__name__], reiniciar=True)
    session.clear()
    flash("Datos de demostración restablecidos. Entra de nuevo.", "ok")
    return redirect(url_for("login"))


@app.post("/demostracion/cerrar")
def demostracion_cerrar():
    if not DEMO:
        abort(404)
    threading.Timer(0.8, lambda: os._exit(0)).start()
    return ("<!doctype html><meta charset=utf-8><title>Demostración cerrada</title>"
            "<body style='font-family:sans-serif;padding:40px'><h2>Demostración cerrada.</h2>"
            "<p>Puedes cerrar esta pestaña y volver a tu sistema en "
            "<a href='http://127.0.0.1:5000/guia'>http://127.0.0.1:5000</a>.</p></body>")

# ==========================================================================
# Vistas generales
# ==========================================================================
@app.context_processor
def globales():
    return {"DIAS": DIAS, "ESTADOS": ESTADOS, "SALUDOS": SALUDOS, "VERSION": VERSION,
            "ahora": datetime.now(), "lista_dias": lista_dias, "MARCADORES": MARCADORES,
            "leer_horario": leer_horario, "hora_12": hora_12, "HORAS_DAILY": HORAS_DAILY}


@app.template_filter("fecha")
def filtro_fecha(texto):
    """'2026-12-07 14:58:25' -> '07/12/2026 14:58'; '2026-12-07' -> '07/12/2026'."""
    t = str(texto or "").strip()
    m = re.match(r"^(\d{4})-(\d{2})-(\d{2})(?:[ T](\d{2}):(\d{2}))?", t)
    if not m:
        return t or "—"
    a, me, d, h, mi = m.groups()
    return f"{d}/{me}/{a}" + (f" {h}:{mi}" if h else "")


@app.context_processor
def aviso_proyecto_actual():
    """Aviso «sin actualizar» para la barra de pestañas del proyecto que el operativo tiene abierto."""
    pid = (request.view_args or {}).get("pid") if request else None
    if not pid or es_jefe():
        return {}
    try:
        con = conectar()
        p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone()
        aviso = aviso_sin_actualizar(con, p) if p else None
        con.close()
    except sqlite3.Error:
        aviso = None
    return {"aviso_act": aviso}


@app.template_filter("fecha_hora")
def filtro_fecha_hora(dt):
    if not dt:
        return "—"
    return f"{DIAS[dt.weekday()]} {dt.day:02d}/{dt.month:02d}/{dt.year} {dt:%H:%M}"


def frases_por_tipo(con):
    salida = {"tarea": [], "observacion": [], "nota": []}
    for f in con.execute("SELECT * FROM frases ORDER BY tipo, orden, id"):
        salida.setdefault(f["tipo"], []).append(f["texto"])
    return salida


def sugerencias_tareas(con, frases):
    vistas = list(frases.get("tarea", []))
    for r in con.execute("SELECT DISTINCT descripcion FROM tareas WHERE origen='manual' "
                         "AND descripcion<>'' LIMIT 150"):
        if r["descripcion"] not in vistas:
            vistas.append(r["descripcion"])
    return vistas


@app.route("/")
def inicio():
    return redirect(url_for("equipo_resumen") if es_jefe() else url_for("mis_proyectos"))


@app.route("/mis-proyectos")
def mis_proyectos():
    """Inicio del operativo: sus proyectos con el avance del estatus y el estado del envío."""
    con = conectar()
    uid = remitente_actual(con)
    cfg = leer_config(con)
    cond, args = sql_mis_proyectos(uid, con) if uid else ("", ())
    sql = "SELECT * FROM proyectos" + (f" WHERE {cond}" if uid else "") + " ORDER BY activo DESC, nombre"
    proyectos = con.execute(sql, args).fetchall()
    ultimos = {r["proyecto_id"]: r for r in con.execute(
        "SELECT h.* FROM historial h JOIN (SELECT proyecto_id, MAX(id) mid FROM historial "
        "GROUP BY proyecto_id) x ON x.mid = h.id")}
    tarjetas = []
    for p in proyectos:
        m = metricas(con, p["id"], cfg)
        tarjetas.append({"p": p, "e": estatus_resumen(p, m), "m": m, "proximo": proximo_envio(p),
                         "ultimo": ultimos.get(p["id"]), "sprint": equipo.sprint_de(con, p, calcular_avance(p, m)),
                         "aviso": aviso_sin_actualizar(con, p), "equipo": integrantes_de(con, p["id"]),
                         "soy_lider": not uid or p["usuario_id"] == uid})
    con.close()
    pronto = [t for t in tarjetas if t["aviso"] and t["aviso"]["pronto"]]
    hoy = datetime.now().strftime("%Y-%m-%d")
    if pronto and session.get("aviso_act_visto") != hoy:  # ventana emergente una vez al día
        session["aviso_act_visto"] = hoy
        nombres = ", ".join(f"«{t['p']['nombre']}» ({filtro_fecha_hora(t['aviso']['proximo'])})" for t in pronto)
        alerta("aviso", "No has actualizado el avance",
               f"No se ha realizado el cambio de avance desde el último envío en: {nombres}. "
               "Si no lo actualizas, el correo se enviará el día de envío automático con la misma información.")
    return render_template("mis_proyectos.html", tarjetas=tarjetas, pronto=pronto)


@app.route("/proyectos")
def panel():
    con = conectar()
    usuarios = con.execute("SELECT * FROM usuarios ORDER BY nombre").fetchall()
    proyectos = con.execute("SELECT * FROM proyectos ORDER BY nombre").fetchall()
    ultimos = {r["proyecto_id"]: r for r in con.execute(
        "SELECT h.* FROM historial h JOIN (SELECT proyecto_id, MAX(id) mid FROM historial "
        "GROUP BY proyecto_id) x ON x.mid = h.id")}
    cfg = leer_config(con)
    con.close()
    grupos = []
    for u in usuarios:
        filas = [{"p": p, "proximo": proximo_envio(p), "ultimo": ultimos.get(p["id"])}
                 for p in proyectos if p["usuario_id"] == u["id"]]
        grupos.append({"u": u, "filas": filas})
    return render_template("panel.html", grupos=grupos, cfg=cfg)


@app.route("/dashboard")
def dashboard():
    uid = request.args.get("usuario_id", type=int)
    con = conectar()
    cfg = leer_config(con)
    usuarios = con.execute("SELECT * FROM usuarios ORDER BY nombre").fetchall()
    sql = "SELECT p.*, u.nombre AS usuario_nombre FROM proyectos p JOIN usuarios u ON u.id=p.usuario_id"
    proyectos = con.execute(sql + (" WHERE p.usuario_id=?" if uid else "") + " ORDER BY p.nombre",
                            (uid,) if uid else ()).fetchall()
    ultimos = {r["proyecto_id"]: r for r in con.execute(
        "SELECT h.* FROM historial h JOIN (SELECT proyecto_id, MAX(id) mid FROM historial "
        "GROUP BY proyecto_id) x ON x.mid = h.id")}
    tarjetas, abiertos_todos = [], []
    tot_i = tot_d = tot_ab = 0
    for p in proyectos:
        m = metricas(con, p["id"], cfg)
        hist = con.execute("SELECT * FROM estatus_semanal WHERE proyecto_id=? ORDER BY semana DESC "
                           "LIMIT 8", (p["id"],)).fetchall()[::-1]
        serie_cp = [h["avance_cp"] for h in hist] + [m["avance_cp"]]
        serie_hall = [h["hallazgos_abiertos"] for h in hist] + [m["hallazgos_abiertos"]]
        tot_i += m["cp_identificados"]
        tot_d += m["cp_disenados"]
        tot_ab += m["hallazgos_abiertos"] if p["activo"] else 0
        for h in m["abiertos"]:
            abiertos_todos.append({"h": h, "proyecto": p["nombre"]})
        url_q = None
        if (p["tfs_consulta_url"] or "").strip():
            url_q = p["tfs_consulta_url"].strip()
        tarjetas.append({
            "p": p, "m": m, "proximo": proximo_envio(p), "ultimo": ultimos.get(p["id"]),
            "spark_cp": sparkline(serie_cp, color="#1d7a46", sufijo="%"),
            "spark_hall": sparkline(serie_hall, color="#b3261e"),
            "url_q": url_q, "semanas": len(hist),
            "por_resp": Counter((h["asignado"] or "").strip() or "Sin asignar" for h in m["abiertos"]).most_common(4),
        })
    abiertos_todos.sort(key=lambda x: (orden_severidad(x["h"]["severidad"]), x["h"]["creado"] or ""))
    hoy = datetime.now().date()
    desde = lunes_de(hoy).isoformat()
    sem = con.execute("SELECT estado, COUNT(*) n FROM historial WHERE fecha >= ? "
                      "AND origen <> 'prueba a mí' GROUP BY estado", (desde,)).fetchall()
    con.close()
    envios = {r["estado"]: r["n"] for r in sem}
    kpis = {
        "activos": sum(1 for p in proyectos if p["activo"]), "total": len(proyectos),
        "avance": porcentaje(tot_d, tot_i), "cp_d": tot_d, "cp_i": tot_i,
        "abiertos": tot_ab, "envios_ok": envios.get("enviado", 0) + envios.get("modo prueba", 0) + envios.get("borrador", 0),
        "envios_error": envios.get("error", 0),
    }
    for x in abiertos_todos:
        try:
            x["dias"] = (hoy - datetime.fromisoformat(x["h"]["creado"][:10]).date()).days
        except (ValueError, TypeError):
            x["dias"] = None
    return render_template("dashboard.html", tarjetas=tarjetas, kpis=kpis, usuarios=usuarios,
                           uid=uid, abiertos=abiertos_todos[:60], n_abiertos=len(abiertos_todos),
                           cfg=cfg)


@app.post("/tfs/sincronizar-todo")
def sincronizar_todo():
    con = conectar()
    ids = [p["id"] for p in con.execute("SELECT * FROM proyectos WHERE activo=1") if tfs_configurado(p)]
    con.close()
    if not ids:
        flash("Ningún proyecto activo tiene carpeta de importación. Carga los datos desde "
              "“Importar datos de TFS” en cada proyecto.", "error")
    errores = 0
    for pid in ids:
        ok, txt = actualizar_datos(pid, forzar=True)
        if not ok:
            errores += 1
            flash(txt, "error")
    if ids:
        flash(f"Datos de TFS actualizados en {len(ids) - errores} de {len(ids)} proyectos.",
              "ok" if not errores else "error")
    return redirect(request.referrer or url_for("dashboard"))


# ---- Actualización rápida ------------------------------------------------
@app.route("/rapido", methods=["GET", "POST"])
def rapido():
    con = conectar()
    if request.method == "POST":
        f = request.form
        for clave, valor in f.items():
            m = re.match(r"(estado|obs|cpi|cpd|nota|desc)_(\d+)$", clave)
            if not m:
                continue
            campo, ident = m.group(1), int(m.group(2))
            if campo == "estado":
                con.execute("UPDATE tareas SET estado=? WHERE id=?", (valor, ident))
            elif campo == "obs":
                con.execute("UPDATE tareas SET observaciones=? WHERE id=?", (valor, ident))
            elif campo == "desc":
                con.execute("UPDATE tareas SET descripcion=? WHERE id=?", (valor, ident))
            elif campo == "cpi":
                con.execute("UPDATE casos SET identificados=? WHERE id=?", (int(valor or 0), ident))
            elif campo == "cpd":
                con.execute("UPDATE casos SET disenados=? WHERE id=?", (int(valor or 0), ident))
            elif campo == "nota":
                con.execute("UPDATE proyectos SET nota=? WHERE id=?", (valor, ident))
                guardar_enlaces(con, ident, f, f"_{ident}")
        for pid in f.getlist("nueva_tarea_pid"):
            texto = f.get(f"nueva_{pid}", "").strip()
            if texto:
                con.execute("INSERT INTO tareas(proyecto_id, orden, descripcion, estado, observaciones) "
                            "VALUES (?, 999, ?, 'En proceso', '')", (int(pid), texto))
        con.commit()
        con.close()
        flash("Cambios guardados.", "ok")
        destino = f.get("despues")
        if destino and destino.startswith("vista_"):
            return redirect(url_for("vista_previa", pid=int(destino[6:])))
        return redirect(url_for("rapido", usuario_id=f.get("usuario_id") or None))

    uid = request.args.get("usuario_id", type=int)
    usuarios = con.execute("SELECT * FROM usuarios ORDER BY nombre").fetchall()
    sql = "SELECT * FROM proyectos WHERE activo=1" + (" AND usuario_id=?" if uid else "") + " ORDER BY nombre"
    proyectos = con.execute(sql, (uid,) if uid else ()).fetchall()
    bloques = []
    for p in proyectos:
        bloques.append({
            "p": p,
            "tareas": con.execute("SELECT * FROM tareas WHERE proyecto_id=? ORDER BY orden, id",
                                  (p["id"],)).fetchall(),
            "casos": con.execute("SELECT * FROM casos WHERE proyecto_id=? ORDER BY orden, id",
                                 (p["id"],)).fetchall(),
            "m": metricas(con, p["id"]), "proximo": proximo_envio(p),
        })
    frases = frases_por_tipo(con)
    sugeridas = sugerencias_tareas(con, frases)
    con.close()
    return render_template("rapido.html", bloques=bloques, usuarios=usuarios, uid=uid,
                           frases=frases, sugeridas=sugeridas)


# ---- Frases --------------------------------------------------------------
@app.route("/frases", methods=["GET", "POST"])
def frases_vista():
    con = conectar()
    if request.method == "POST":
        con.execute("DELETE FROM frases")
        for tipo in ("tarea", "observacion", "nota"):
            lineas = [x.strip() for x in request.form.get(tipo, "").splitlines() if x.strip()]
            for i, t in enumerate(lineas):
                con.execute("INSERT INTO frases(tipo, texto, orden) VALUES (?,?,?)", (tipo, t, i))
        con.commit()
        flash("Frases guardadas.", "ok")
    frases = frases_por_tipo(con)
    con.close()
    return render_template("frases.html", frases=frases)


# ---- Usuarios ------------------------------------------------------------
@app.route("/usuarios/nuevo", methods=["GET", "POST"])
@app.route("/usuarios/<int:uid>/editar", methods=["GET", "POST"])
def usuario_form(uid=None):
    con = conectar()
    u = con.execute("SELECT * FROM usuarios WHERE id=?", (uid,)).fetchone() if uid else None
    if uid and not u:
        abort(404)
    if request.method == "POST":
        f = request.form
        nombre, correo = f.get("nombre", "").strip(), f.get("correo", "").strip()
        if not nombre or "@" not in correo:
            flash("Captura nombre y un correo válido.", "error")
            return render_template("usuario_form.html", u=f, uid=uid)
        datos = (nombre, correo, f.get("firma", "") or FIRMA_DEFAULT)
        if uid:  # solo correo institucional por Outlook: se borran credenciales SMTP/token guardadas antes
            con.execute("UPDATE usuarios SET nombre=?, correo=?, firma=? WHERE id=?", datos + (uid,))
        else:
            con.execute("INSERT INTO usuarios(nombre, correo, firma) VALUES (?,?,?)", datos)
        con.commit()
        con.close()
        flash("Usuario guardado.", "ok")
        return redirect(url_for("mis_proyectos"))
    con.close()
    return render_template("usuario_form.html", u=u or {"firma": FIRMA_DEFAULT}, uid=uid)


@app.post("/usuarios/<int:uid>/eliminar")
def usuario_eliminar(uid):
    con = conectar()
    con.execute("DELETE FROM usuarios WHERE id=?", (uid,))
    con.commit()
    con.close()
    flash("Usuario y sus proyectos eliminados.", "ok")
    return redirect(url_for("mis_proyectos"))


# ---- Proyectos -----------------------------------------------------------
def proyecto_vacio(usuario_id):
    return {"usuario_id": usuario_id, "asunto": ASUNTO_DEFAULT, "intro": INTRO_DEFAULT,
            "cierre": CIERRE_DEFAULT, "titulo_cp": TITULO_CP_DEFAULT, "saludo": "auto",
            "dias_envio": "3", "hora_envio": "18:00", "activo": 1,
            "horario": "10:00 AM - 10:30 AM", "dias_daily": "0,1,2,3,4", "nota": "", "tfs_casos_agrupar": "area",
            "tfs_estados_disenado": ESTADOS_DISENADO_DEFAULT, "tfs_sync_antes": 1,
            "incluir_hallazgos": 1, "limpiar_concluidas": 0,
            "import_pat_hallazgo": PATRONES_DEFAULT["hallazgo"], "import_pat_tarea": PATRONES_DEFAULT["tarea"],
            "import_pat_caso": PATRONES_DEFAULT["caso"], "import_pat_hu": PATRONES_DEFAULT["hu"]}


@app.route("/proyectos/nuevo", methods=["GET", "POST"])
@app.route("/proyectos/<int:pid>/editar", methods=["GET", "POST"])
def proyecto_form(pid=None):
    con = conectar()
    mi_uid = remitente_actual(con)
    usuarios = con.execute("SELECT * FROM usuarios" + (" WHERE id=?" if mi_uid else "") + " ORDER BY nombre",
                           (mi_uid,) if mi_uid else ()).fetchall()
    if not usuarios:
        con.close()
        flash("Primero registra un usuario (remitente).", "error")
        return redirect(url_for("usuario_form"))
    p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone() if pid else None
    if pid and not p:
        abort(404)
    cfg = leer_config(con)
    frases = frases_por_tipo(con)
    sugeridas = sugerencias_tareas(con, frases)

    sincronizar_agenda(con, carpeta_equipo(cfg))
    con.commit()
    agenda = agenda_lista(con)
    mi_correo = ""
    if mi_uid:
        r = con.execute("SELECT correo FROM usuarios WHERE id=?", (mi_uid,)).fetchone()
        mi_correo = _correo_simple(r["correo"]) if r else ""

    def pintar(proy, tareas, casos, equipo_form=None):
        if equipo_form is None:
            ints = integrantes_de(con, pid)
            lider = next((i["correo"] for i in ints if i["lider"]), None)
            if not lider and proy and proy["usuario_id"]:
                u = con.execute("SELECT correo FROM usuarios WHERE id=?", (proy["usuario_id"],)).fetchone()
                lider = _correo_simple(u["correo"]) if u else ""
            equipo_form = {"lider": lider or mi_correo, "integrantes": [i["correo"] for i in ints if not i["lider"]]}
        con.close()
        return render_template("proyecto_form.html", p=proy, pid=pid, usuarios=usuarios,
                               agenda=agenda, equipo_form=equipo_form, mi_correo=mi_correo,
                               tareas=tareas, casos=casos, frases=frases, sugeridas=sugeridas,
                               cfg=cfg, agrupaciones=AGRUPACIONES, wiql_ejemplo=WIQL_EJEMPLO,
                               patrones=PATRONES_DEFAULT,
                               importaciones=importaciones_de(proy) if pid and hasattr(proy, "keys") and "tfs_importaciones" in proy.keys() else {})

    if request.method == "POST":
        f = request.form
        nombre = f.get("nombre", "").strip()
        para = f.get("para", "").strip()
        if not nombre or not separar_correos(para):
            flash("El nombre del proyecto y al menos un destinatario son obligatorios.", "error")
            tareas = [{"descripcion": d, "estado": e, "observaciones": o, "origen": org,
                       "tfs_id": ti, "recurrente": int(r or 0)} for d, e, o, org, ti, r in
                      zip(f.getlist("t_desc"), f.getlist("t_estado"), f.getlist("t_obs"),
                          f.getlist("t_origen"), f.getlist("t_tfsid"), f.getlist("t_rec"))]
            casos = [{"nombre": n, "identificados": a, "disenados": b, "origen": o} for n, a, b, o in
                     zip(f.getlist("c_nombre"), f.getlist("c_ident"), f.getlist("c_dis"),
                         f.getlist("c_origen"))]
            previo = dict(f)
            previo["dias_envio"] = ",".join(f.getlist("dias_envio"))
            previo["dias_daily"] = ",".join(f.getlist("dias_daily"))
            for k in ("activo", "tfs_sync_antes", "incluir_hallazgos", "limpiar_concluidas"):
                previo[k] = 1 if f.get(k) else 0
            return pintar(previo, tareas, casos, {"lider": f.get("lider", mi_correo),
                                                  "integrantes": f.getlist("integrante")})

        # Equipo: el líder envía el correo; los integrantes van en copia
        lider_correo = _correo_simple(f.get("lider", ""))
        integrantes = [_correo_simple(c) for c in f.getlist("integrante")]
        if lider_correo:
            uid_lider = usuario_para_lider(con, lider_correo)
        else:
            uid_lider = mi_uid or int(f.get("usuario_id") or usuarios[0]["id"])
        if mi_uid and mi_correo and lider_correo and lider_correo != mi_correo and mi_correo not in integrantes:
            integrantes.append(mi_correo)  # quien da de alta el proyecto sigue viéndolo como integrante

        dias = ",".join(sorted(set(f.getlist("dias_envio")), key=int))
        hora = f.get("hora_envio", "18:00") or "18:00"
        campos = dict(
            usuario_id=uid_lider, nombre=nombre,
            destinatario_nombre=f.get("destinatario_nombre", "").strip(),
            para=para, cc=f.get("cc", "").strip(),
            asunto=f.get("asunto", "") or ASUNTO_DEFAULT,
            saludo=f.get("saludo", "auto"), intro=f.get("intro", ""),
            horario=f.get("horario", "").strip(),
            dias_daily=(",".join(sorted(set(f.getlist("dias_daily")), key=int)) if f.get("dias_daily_presente")
                        else ((p["dias_daily"] if p and "dias_daily" in p.keys() else None) or "0,1,2,3,4")),
            titulo_cp=f.get("titulo_cp", "") or TITULO_CP_DEFAULT,
            nota=f.get("nota", ""), cierre=f.get("cierre", ""),
            dias_envio=dias, hora_envio=hora, activo=1 if f.get("activo") else 0,
            tfs_proyecto=f.get("tfs_proyecto", "").strip(),
            tfs_dashboards=f.get("tfs_dashboards", "").strip(),
            tfs_consulta_url=f.get("tfs_consulta_url", "").strip(),
            sprint_actual=f.get("sprint_actual", "").strip(),
            tfs_casos_agrupar=f.get("tfs_casos_agrupar", "area"),
            tfs_estados_disenado=f.get("tfs_estados_disenado", "").strip() or ESTADOS_DISENADO_DEFAULT,
            tfs_sync_antes=1 if f.get("tfs_sync_antes") else 0,
            incluir_hallazgos=1 if f.get("incluir_hallazgos") else 0,
            limpiar_concluidas=1 if f.get("limpiar_concluidas") else 0,
            import_carpeta=f.get("import_carpeta", "").strip().strip('"'),
            tfs_enlace=f.get("tfs_enlace", "").strip(),
            import_pat_hallazgo=f.get("import_pat_hallazgo", "").strip() or PATRONES_DEFAULT["hallazgo"],
            import_pat_tarea=f.get("import_pat_tarea", "").strip() or PATRONES_DEFAULT["tarea"],
            import_pat_caso=f.get("import_pat_caso", "").strip() or PATRONES_DEFAULT["caso"],
            import_pat_hu=f.get("import_pat_hu", "").strip() or PATRONES_DEFAULT["hu"],
        )
        if "nota" not in f:
            campos.pop("nota")  # la nota se captura en «Estatus»
        ahora = datetime.now()
        cambio_horario = (not p) or p["dias_envio"] != dias or p["hora_envio"] != hora
        ultimo = p["ultimo_envio"] if p else None
        if cambio_horario and ahora.weekday() in lista_dias(dias) and hora <= ahora.strftime("%H:%M"):
            ultimo = ahora.date().isoformat()
        campos["ultimo_envio"] = ultimo

        if campos["import_carpeta"].lower().startswith(("http://", "https://")):
            # pegaron el enlace de TFS en el campo de carpeta: se guarda como enlace del proyecto
            campos["tfs_enlace"] = campos["tfs_enlace"] or campos["import_carpeta"]
            campos["import_carpeta"] = ""
        if campos["tfs_enlace"] and not campos["tfs_enlace"].lower().startswith(("http://", "https://")):
            campos["tfs_enlace"] = "http://" + campos["tfs_enlace"]
        if p and (p["import_carpeta"] or "") != campos["import_carpeta"]:
            campos["tfs_error"] = None  # el error de la carpeta anterior ya no aplica
        if p:
            sets = ", ".join(f"{k}=?" for k in campos)
            con.execute(f"UPDATE proyectos SET {sets} WHERE id=?", list(campos.values()) + [pid])
        else:
            cur = con.execute(f"INSERT INTO proyectos({', '.join(campos)}) VALUES "
                              f"({', '.join('?' for _ in campos)})", list(campos.values()))
            pid = cur.lastrowid

        if f.get("equipo_presente"):
            u = con.execute("SELECT correo FROM usuarios WHERE id=?", (uid_lider,)).fetchone()
            guardar_equipo(con, pid, lider_correo or (_correo_simple(u["correo"]) if u else ""), integrantes)
        guardar_enlaces(con, pid, f)
        guardar_tareas_casos(con, pid, f)
        con.commit()
        con.close()
        despues = f.get("despues")
        if campos["import_carpeta"] and not os.path.isdir(campos["import_carpeta"]):
            flash(f"Aviso: no encuentro la carpeta “{campos['import_carpeta']}” en este equipo.", "error")
        if despues == "sync":
            ok, txt = actualizar_datos(pid, forzar=True)
            flash(("Proyecto guardado. " if ok else "Proyecto guardado, pero ") + txt,
                  "ok" if ok else "error")
            return redirect(url_for("proyecto_form", pid=pid) + "#tfs")
        if despues == "importar":
            flash("Proyecto guardado.", "ok")
            return redirect(url_for("proyecto_importar", pid=pid))
        flash("Proyecto guardado.", "ok")
        if despues == "vista":
            return redirect(url_for("vista_previa", pid=pid))
        if not p:  # proyecto nuevo: lo siguiente es capturar su estatus
            return redirect(url_for("proyecto_avance", pid=pid))
        return redirect(url_for("mis_proyectos"))

    if p:
        tareas = con.execute("SELECT * FROM tareas WHERE proyecto_id=? ORDER BY orden, id", (pid,)).fetchall()
        casos = con.execute("SELECT * FROM casos WHERE proyecto_id=? ORDER BY orden, id", (pid,)).fetchall()
        return pintar(p, tareas, casos)
    proy = proyecto_vacio(request.args.get("usuario_id", type=int) or usuarios[0]["id"])
    tareas = [{"descripcion": a, "estado": b, "observaciones": c, "origen": "manual",
               "recurrente": r} for a, b, c, r in TAREAS_EJEMPLO]
    return pintar(proy, tareas, [])


def guardar_tareas_casos(con, pid, f):
    """Tareas y casos de prueba del estatus (solo si el formulario los trae)."""
    if "t_presente" in f or "t_desc" in f:
        con.execute("DELETE FROM tareas WHERE proyecto_id=?", (pid,))
        filas = zip_longest(f.getlist("t_desc"), f.getlist("t_estado"), f.getlist("t_obs"),
                            f.getlist("t_origen"), f.getlist("t_tfsid"), f.getlist("t_rec"), fillvalue="")
        for i, (d, e, o, org, ti, rec) in enumerate(filas):
            if d.strip() or o.strip():
                con.execute("INSERT INTO tareas(proyecto_id, orden, descripcion, estado, observaciones, "
                            "origen, tfs_id, recurrente) VALUES (?,?,?,?,?,?,?,?)",
                            (pid, i, d.strip(), e.strip(), o, org or "manual",
                             int(ti) if (ti or "").isdigit() else None, 1 if rec == "1" else 0))
    if "c_presente" in f or "c_nombre" in f:
        con.execute("DELETE FROM casos WHERE proyecto_id=?", (pid,))
        for i, (n, ci, cd, org) in enumerate(zip_longest(f.getlist("c_nombre"), f.getlist("c_ident"),
                                                         f.getlist("c_dis"), f.getlist("c_origen"),
                                                         fillvalue="")):
            if n.strip():
                con.execute("INSERT INTO casos(proyecto_id, orden, nombre, identificados, disenados, "
                            "origen) VALUES (?,?,?,?,?,?)",
                            (pid, i, n.strip(), _ent(ci), _ent(cd), org or "manual"))


@app.route("/proyectos/<int:pid>/dashboard")
def proyecto_dashboard(pid):
    con = conectar()
    p = con.execute("SELECT p.*, u.nombre AS usuario_nombre FROM proyectos p JOIN usuarios u "
                    "ON u.id=p.usuario_id WHERE p.id=?", (pid,)).fetchone()
    if not p:
        con.close()
        abort(404)
    cfg = leer_config(con)
    a = analisis_proyecto(con, p, cfg)
    hist = con.execute("SELECT * FROM estatus_semanal WHERE proyecto_id=? ORDER BY semana DESC LIMIT 12",
                       (pid,)).fetchall()[::-1]
    ultimo = con.execute("SELECT * FROM historial WHERE proyecto_id=? AND origen <> 'prueba a mí' "
                         "ORDER BY id DESC LIMIT 1", (pid,)).fetchone()
    tareas = con.execute("SELECT * FROM tareas WHERE proyecto_id=? ORDER BY orden, id", (pid,)).fetchall()
    con.close()
    tendencia = {
        "cp": graficas.columnas([(f"{h['semana'][8:10]}/{h['semana'][5:7]}", h["avance_cp"] or 0) for h in hist],
                                color=graficas.VERDE),
        "hall": graficas.columnas([(f"{h['semana'][8:10]}/{h['semana'][5:7]}", h["hallazgos_abiertos"] or 0)
                                   for h in hist], color=graficas.NARANJA),
        "semanas": len(hist),
    }
    return render_template("proyecto_dashboard.html", p=p, pid=pid, a=a, m=a["m"], tendencia=tendencia,
                           ultimo=ultimo, proximo=proximo_envio(p), tareas=tareas,
                           importaciones=importaciones_de(p), cfg=cfg)


def guardar_imagen_tfs(pid, datos):
    """Valida y guarda la imagen de la consulta de TFS del proyecto. Devuelve (ok, msg, ruta)."""
    if not datos:
        return False, "No se recibió ninguna imagen.", None
    if len(datos) > 8 * 1024 * 1024:
        return False, "La imagen pesa más de 8 MB.", None
    if datos[:8] == b"\x89PNG\r\n\x1a\n":
        ext = "png"
    elif datos[:3] == b"\xff\xd8\xff":
        ext = "jpg"
    else:
        return False, "La imagen debe ser PNG o JPG (por ejemplo, una captura de pantalla).", None
    os.makedirs(ADJUNTOS, exist_ok=True)
    nombre = f"proyecto_{pid}_tfs.{ext}"
    for viejo in os.listdir(ADJUNTOS):  # conservar la anterior en una subcarpeta
        if viejo.startswith(f"proyecto_{pid}_tfs."):
            os.makedirs(os.path.join(ADJUNTOS, "anteriores"), exist_ok=True)
            shutil.move(os.path.join(ADJUNTOS, viejo),
                        os.path.join(ADJUNTOS, "anteriores", f"{datetime.now():%Y%m%d_%H%M%S}_{viejo}"))
    ruta = os.path.join(ADJUNTOS, nombre)
    with open(ruta, "wb") as fh:
        fh.write(datos)
    con = conectar()
    con.execute("UPDATE proyectos SET tfs_imagen=?, tfs_imagen_fecha=? WHERE id=?",
                (nombre, datetime.now().strftime("%Y-%m-%d %H:%M"), pid))
    con.commit()
    con.close()
    return True, "Imagen guardada; se anexará al correo como «Anexo: estatus del TFS».", ruta


def leer_imagen_tfs(pid, ruta):
    """Lee los hallazgos de la imagen con el reconocimiento de texto de Windows."""
    con = conectar()
    p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone()
    cfg = leer_config(con)
    try:
        items, resumen = ocr.items_desde_imagen(ruta, cfg.get("tfs_url") or "", p["tfs_proyecto"] or "")
    except ocr.ErrorOCR as e:
        con.close()
        return False, f"No se pudieron leer los datos de la imagen: {e} Pega los datos de la consulta para el dashboard.", None
    aplicar_items(con, p, "hallazgo", items, "imagen (lectura de texto)")
    con.commit()
    con.close()
    aviso = (f" {resumen['truncados']} títulos venían cortados en la imagen; para verlos completos pega los datos."
             if resumen.get("truncados") else "")
    return True, f"Se leyeron {len(items)} hallazgos de la imagen.{aviso}", resumen


@app.context_processor
def _ctx_enlaces():
    return {"enlaces_para_form": enlaces_para_form, "dashboards_de": dashboards_de,
            "dashboards_capturados": dashboards_capturados}


@app.route("/avance")
def avance_elegir():
    """Menú «Avance de ejecución»: abre el proyecto directo si solo hay uno activo; si no, deja elegir."""
    con = conectar()
    proyectos = con.execute("SELECT p.*, u.nombre AS usuario_nombre FROM proyectos p "
                            "LEFT JOIN usuarios u ON u.id = p.usuario_id ORDER BY p.activo DESC, p.nombre").fetchall()
    con.close()
    activos = [p for p in proyectos if p["activo"]]
    if len(activos) == 1 and request.args.get("todos") is None:
        return redirect(url_for("proyecto_avance", pid=activos[0]["id"]))
    if not proyectos:
        flash("Primero crea un proyecto.", "error")
        return redirect(url_for("proyecto_form"))
    return render_template("avance_elegir.html", proyectos=proyectos,
                           resumen={p["id"]: calcular_avance(p) for p in proyectos})


@app.route("/proyectos/<int:pid>/avance", methods=["GET", "POST"])
def proyecto_avance(pid):
    con = conectar()
    p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone()
    if not p:
        con.close()
        abort(404)
    if request.method == "POST":
        f = request.form
        filas = []
        for nom, tot, exi, fal, pen, obs in zip_longest(*(f.getlist(k) for k in (
                "e_nombre", "e_total", "e_exitosos", "e_fallidos", "e_pendientes", "e_obs")), fillvalue=""):
            if (nom or "").strip() or (tot or "").strip():
                filas.append({"nombre": nom.strip(), "total": _ent(tot), "exitosos": _ent(exi),
                              "fallidos": _ent(fal), "pendientes": pen.strip(), "obs": obs.strip()})
        acts = []
        for nom, av, peso, fuente in zip_longest(*(f.getlist(k) for k in ("a_nombre", "a_avance", "a_peso", "a_fuente")),
                                                 fillvalue=""):
            if (nom or "").strip():
                acts.append({"nombre": nom.strip(), "avance": _num(av), "peso": _num(peso, 0),
                             "fuente": fuente if fuente in ("manual", "ejecucion", "diseno") else "manual"})
        enlaces = [{"texto": t.strip(), "url": u.strip()}
                   for t, u in zip_longest(f.getlist("l_texto"), f.getlist("l_url"), fillvalue="")
                   if (u or "").strip() or (t or "").strip()]
        datos = {
            "titulo": f.get("titulo", "").strip(),
            "ejecucion": {"mostrar": bool(f.get("e_mostrar")), "modo_total": f.get("modo_total", "promedio"),
                          "filas": filas, "identificados": f.get("e_identificados", "").strip()},
            "resumen": {"mostrar": bool(f.get("a_mostrar")), "titulo": f.get("titulo_resumen", "").strip(),
                        "actividades": acts},
            "enlaces": {"mostrar": bool(f.get("l_mostrar")), "lista": enlaces,
                        "recordatorio": f.get("recordatorio", "")},
            "diseno_auto_v48": True,
        }
        con.execute("UPDATE proyectos SET avance_json=?, nota=? WHERE id=?",
                    (json.dumps(datos, ensure_ascii=False), f.get("nota", "").strip(), pid))
        guardar_tareas_casos(con, pid, f)
        con.commit()
        con.close()
        flash("Estatus guardado. Los porcentajes y totales se recalculan solos.", "ok")
        if f.get("despues") == "vista":
            return redirect(url_for("vista_previa", pid=pid))
        return redirect(url_for("proyecto_avance", pid=pid))
    m = metricas(con, pid)
    hus = [r["titulo"] for r in con.execute(
        "SELECT titulo FROM tfs_items WHERE proyecto_id=? AND tipo='hu' ORDER BY tfs_id", (pid,))]
    tareas = con.execute("SELECT * FROM tareas WHERE proyecto_id=? ORDER BY orden, id", (pid,)).fetchall()
    casos = con.execute("SELECT * FROM casos WHERE proyecto_id=? ORDER BY orden, id", (pid,)).fetchall()
    frases = frases_por_tipo(con)
    sugeridas = sugerencias_tareas(con, frases)
    con.close()
    d = leer_avance(p)
    if not d["resumen"].get("actividades"):
        d["resumen"]["actividades"] = [dict(a) for a in ACTIVIDADES_DEFAULT]
    d["enlaces"] = enlaces_para_form(p)
    return render_template("avance.html", p=p, pid=pid, d=d, m=m, hus=hus, calc=calcular_avance(p, m),
                           tareas=tareas, casos=casos, sugeridas=sugeridas, e=estatus_resumen(p, m),
                           observaciones=OBSERVACIONES_FRECUENTES, fmt_pct=fmt_pct,
                           recordatorio_default=RECORDATORIO_DEFAULT)


@app.route("/proyectos/<int:pid>/avance/formato.xlsx")
def avance_formato(pid):
    """Formato de Excel con los criterios de aceptación y la tabla de ejecución actual."""
    con = conectar()
    p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone()
    con.close()
    if not p:
        abort(404)
    d = leer_avance(p)
    datos = formato_excel.generar(p["nombre"], d.get("titulo", ""), d["ejecucion"].get("filas") or [])
    nombre = re.sub(r"[^\w-]+", "_", f"Formato_ejecucion_CP_{p['nombre']}").strip("_") + ".xlsx"
    return Response(datos, mimetype="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    headers={"Content-Disposition": f"attachment; filename={nombre}"})


@app.post("/proyectos/<int:pid>/avance/excel")
def avance_cargar_excel(pid):
    """Carga el formato de Excel lleno: si cumple los criterios, reemplaza la tabla de ejecución."""
    archivo = request.files.get("archivo")
    if not archivo or not archivo.filename:
        alerta("error", "No se cargó nada", "Elige el archivo de Excel con el formato lleno.")
        return redirect(url_for("proyecto_avance", pid=pid) + "#ejecucion")
    try:
        info = {}
        filas, origen = formato_excel.leer(archivo.read(), archivo.filename, info)
    except formato_excel.ErrorFormato as e:
        lista = e.errores[:12]
        extra = f" … y {len(e.errores) - 12} más." if len(e.errores) > 12 else ""
        alerta("error", "El archivo no cumple los criterios de aceptación",
               "No se guardó nada. Corrige y vuelve a cargarlo:\n• " + "\n• ".join(lista) + extra)
        return redirect(url_for("proyecto_avance", pid=pid) + "#ejecucion")
    con = conectar()
    p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone()
    if not p:
        con.close()
        abort(404)
    d = leer_avance(p)
    d["ejecucion"]["filas"] = filas
    d["ejecucion"]["mostrar"] = True
    d["ejecucion"]["identificados"] = info.get("identificados", "")
    if not d["resumen"].get("actividades"):
        d["resumen"]["actividades"] = [dict(a) for a in ACTIVIDADES_DEFAULT]
    con.execute("UPDATE proyectos SET avance_json=? WHERE id=?", (json.dumps(d, ensure_ascii=False), pid))
    con.commit()
    con.close()
    tot = sum(f["total"] for f in filas)
    eje = sum(f["exitosos"] + f["fallidos"] for f in filas)
    ident = info.get("identificados")
    dis = f" Diseño: {tot} de {ident} CP identificados ({fmt_pct(round(tot * 100 / ident, 2))}%)." \
        if ident and ident > tot else ""
    alerta("ok", "Excel cargado", f"Se cargaron {origen}. Total: {tot} CP, {eje} ejecutados.{dis} "
                                  "La tabla de ejecución y los porcentajes ya se actualizaron.")
    return redirect(url_for("proyecto_avance", pid=pid) + "#ejecucion")


# ---- Limpiar el estatus o los datos de TFS (con respaldo para deshacer) ------------
CAMPOS_LIMPIEZA = {
    "estatus": ["avance_json", "nota"],
    "tfs": ["tfs_importaciones", "tfs_imagen", "tfs_imagen_fecha", "tfs_ultima_sync", "tfs_error", "tfs_dash_fecha"],
    "tfs_config": ["tfs_enlace", "tfs_dashboards", "tfs_consulta_url", "import_carpeta"],
}


def _filas_dict(con, sql, args):
    return [dict(r) for r in con.execute(sql, args)]


def _archivos_tfs(p):
    rutas = [ruta_dashboard(p["id"], i) for i in range(20)]
    if p["tfs_imagen"]:
        rutas.append(os.path.join(ADJUNTOS, p["tfs_imagen"]))
    return [r for r in rutas if os.path.exists(r)]


def limpiar_proyecto(con, pid, tipo, con_config=False):
    """Respaldar y limpiar. tipo: 'estatus' (avance, tareas, casos, nota) o 'tfs' (datos traídos de TFS)."""
    p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone()
    campos = list(CAMPOS_LIMPIEZA[tipo]) + (CAMPOS_LIMPIEZA["tfs_config"] if tipo == "tfs" and con_config else [])
    datos = {"campos": {k: p[k] for k in campos}, "archivos": []}
    if tipo == "estatus":
        datos["tareas"] = _filas_dict(con, "SELECT * FROM tareas WHERE proyecto_id=?", (pid,))
        datos["casos"] = _filas_dict(con, "SELECT * FROM casos WHERE proyecto_id=?", (pid,))
    else:
        datos["tfs_items"] = _filas_dict(con, "SELECT * FROM tfs_items WHERE proyecto_id=?", (pid,))
        datos["tareas"] = _filas_dict(con, "SELECT * FROM tareas WHERE proyecto_id=? AND origen='tfs'", (pid,))
        datos["casos"] = _filas_dict(con, "SELECT * FROM casos WHERE proyecto_id=? AND origen='tfs'", (pid,))
    rid = con.execute("INSERT INTO respaldos(proyecto_id, tipo, fecha, datos) VALUES (?,?,?,?)",
                      (pid, tipo, datetime.now().strftime("%Y-%m-%d %H:%M:%S"), "{}")).lastrowid
    if tipo == "tfs":
        carpeta = os.path.join(ADJUNTOS, "respaldos", str(rid))
        os.makedirs(carpeta, exist_ok=True)
        for ruta in _archivos_tfs(p):
            shutil.copy2(ruta, os.path.join(carpeta, os.path.basename(ruta)))
            datos["archivos"].append(os.path.basename(ruta))
            os.remove(ruta)
    con.execute("UPDATE respaldos SET datos=? WHERE id=?", (json.dumps(datos, ensure_ascii=False, default=str), rid))
    # limpiar
    con.execute(f"UPDATE proyectos SET {', '.join(f'{k}=NULL' for k in campos)} WHERE id=?", (pid,))
    if tipo == "estatus":
        con.execute("DELETE FROM tareas WHERE proyecto_id=?", (pid,))
        con.execute("DELETE FROM casos WHERE proyecto_id=?", (pid,))
    else:
        con.execute("DELETE FROM tfs_items WHERE proyecto_id=?", (pid,))
        con.execute("DELETE FROM tareas WHERE proyecto_id=? AND origen='tfs'", (pid,))
        con.execute("DELETE FROM casos WHERE proyecto_id=? AND origen='tfs'", (pid,))
    # solo se guardan los últimos 10 respaldos por proyecto
    viejos = [r["id"] for r in con.execute("SELECT id FROM respaldos WHERE proyecto_id=? ORDER BY id DESC LIMIT -1 "
                                           "OFFSET 10", (pid,))]
    for v in viejos:
        con.execute("DELETE FROM respaldos WHERE id=?", (v,))
        shutil.rmtree(os.path.join(ADJUNTOS, "respaldos", str(v)), ignore_errors=True)
    return rid


def restaurar_respaldo(con, pid, rid):
    r = con.execute("SELECT * FROM respaldos WHERE id=? AND proyecto_id=?", (rid, pid)).fetchone()
    if not r:
        return False
    d = json.loads(r["datos"] or "{}")
    campos = d.get("campos", {})
    if campos:
        con.execute(f"UPDATE proyectos SET {', '.join(f'{k}=?' for k in campos)} WHERE id=?",
                    (*campos.values(), pid))
    def reponer(tabla, filas, donde):
        con.execute(f"DELETE FROM {tabla} WHERE proyecto_id=?{donde}", (pid,))
        for f in filas:
            f = {k: v for k, v in f.items() if k != "id"}
            con.execute(f"INSERT INTO {tabla}({', '.join(f)}) VALUES ({', '.join('?' * len(f))})", tuple(f.values()))
    if r["tipo"] == "estatus":
        reponer("tareas", d.get("tareas", []), "")
        reponer("casos", d.get("casos", []), "")
    else:
        reponer("tfs_items", d.get("tfs_items", []), "")
        reponer("tareas", d.get("tareas", []), " AND origen='tfs'")
        reponer("casos", d.get("casos", []), " AND origen='tfs'")
        carpeta = os.path.join(ADJUNTOS, "respaldos", str(rid))
        for nombre in d.get("archivos", []):
            origen = os.path.join(carpeta, nombre)
            if os.path.exists(origen):
                shutil.copy2(origen, os.path.join(ADJUNTOS, nombre))
    con.execute("DELETE FROM respaldos WHERE id=?", (rid,))
    shutil.rmtree(os.path.join(ADJUNTOS, "respaldos", str(rid)), ignore_errors=True)
    return True


@app.post("/proyectos/<int:pid>/limpiar/<tipo>")
def proyecto_limpiar(pid, tipo):
    if tipo not in ("estatus", "tfs"):
        abort(404)
    con = conectar()
    if not con.execute("SELECT 1 FROM proyectos WHERE id=?", (pid,)).fetchone():
        con.close()
        abort(404)
    rid = limpiar_proyecto(con, pid, tipo, con_config=request.form.get("config") == "1")
    con.commit()
    con.close()
    session["deshacer"] = {"pid": pid, "rid": rid, "tipo": tipo, "t": time.time()}
    if tipo == "estatus":
        flash("Se limpió el estatus: avance, actividades, ejecución, casos de prueba y nota. "
              "Los destinatarios, la programación y los datos de TFS no cambiaron.", "ok")
        return redirect(url_for("proyecto_avance", pid=pid))
    flash("Se eliminaron los datos de TFS de este proyecto (hallazgos, HU, imágenes y dashboards capturados)"
          + (" y su configuración de TFS." if request.form.get("config") == "1" else ". La configuración de TFS se conservó."),
          "ok")
    return redirect(url_for("proyecto_importar", pid=pid))


@app.post("/proyectos/<int:pid>/deshacer/<int:rid>")
def proyecto_deshacer(pid, rid):
    con = conectar()
    ok = restaurar_respaldo(con, pid, rid)
    con.commit()
    con.close()
    session.pop("deshacer", None)
    flash("Se restauraron los datos tal como estaban antes de limpiar." if ok else
          "Ese respaldo ya no existe; no se pudo deshacer.", "ok" if ok else "error")
    return redirect(request.referrer or url_for("proyecto_avance", pid=pid))


@app.route("/proyectos/<int:pid>/importar", methods=["GET", "POST"])
def proyecto_importar(pid):
    con = conectar()
    p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone()
    con.close()
    if not p:
        abort(404)
    resumen = None
    if request.method == "POST":
        f = request.form
        if f.get("modo") == "imagen":
            archivo = request.files.get("imagen")
            datos = archivo.read() if archivo and archivo.filename else b""
            if not datos and f.get("imagen_b64"):
                try:
                    datos = base64.b64decode(f["imagen_b64"].split(",", 1)[-1])
                except (ValueError, TypeError):
                    datos = b""
            ok, txt, ruta = guardar_imagen_tfs(pid, datos)
            flash(txt, "ok" if ok else "error")
            if ok and f.get("leer"):
                ok2, txt2, resumen = leer_imagen_tfs(pid, ruta)
                flash(txt2, "ok" if ok2 else "error")
                if ok2:
                    resumen = dict(resumen, tipo="hallazgo")
        else:
            tipo = f.get("tipo", "hallazgo")
            if tipo not in NOMBRES_TIPO:
                abort(400)
            archivo = request.files.get("archivo")
            texto = f.get("texto", "")
            if archivo and archivo.filename:
                ok, txt, resumen = importar_datos(pid, tipo, archivo.filename, datos=archivo.read())
            elif texto.strip():
                ok, txt, resumen = importar_datos(pid, tipo, texto=texto)
            else:
                ok, txt = False, "Pega la tabla copiada de TFS o elige el archivo exportado."
            flash(txt, "ok" if ok else "error")
            if ok:
                resumen = dict(resumen, tipo=tipo)
        con = conectar()
        p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone()
        con.close()
    con = conectar()
    conteos = {t: con.execute("SELECT COUNT(*) FROM tfs_items WHERE proyecto_id=? AND tipo=?",
                              (pid, t)).fetchone()[0] for t in NOMBRES_TIPO}
    analisis = analisis_proyecto(con, p)
    con.close()
    return render_template("importar.html", p=p, pid=pid, resumen=resumen, conteos=conteos, a=analisis,
                           importaciones=importaciones_de(p), nombres=NOMBRES_TIPO,
                           imagen=ruta_imagen_tfs(p))


@app.route("/proyectos/<int:pid>/imagen-tfs")
def imagen_tfs(pid):
    con = conectar()
    p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone()
    con.close()
    ruta = ruta_imagen_tfs(p)
    if not ruta:
        abort(404)
    with open(ruta, "rb") as fh:
        datos = fh.read()
    return Response(datos, mimetype="image/png" if ruta.endswith(".png") else "image/jpeg")


@app.route("/configuracion/prueba-dashboard.png")
def prueba_dashboard_png():
    ruta = os.path.join(ADJUNTOS, "prueba_dashboard.png")
    if not os.path.exists(ruta):
        abort(404)
    with open(ruta, "rb") as fh:
        return Response(fh.read(), mimetype="image/png", headers={"Cache-Control": "no-store"})


@app.route("/proyectos/<int:pid>/dashboard-tfs/<int:n>")
def dashboard_tfs(pid, n):
    ruta = ruta_dashboard(pid, n - 1)
    if n < 1 or not os.path.exists(ruta):
        abort(404)
    with open(ruta, "rb") as fh:
        return Response(fh.read(), mimetype="image/png")


@app.post("/proyectos/<int:pid>/imagen-tfs/quitar")
def quitar_imagen_tfs(pid):
    con = conectar()
    con.execute("UPDATE proyectos SET tfs_imagen=NULL, tfs_imagen_fecha=NULL WHERE id=?", (pid,))
    con.commit()
    con.close()
    flash("La imagen ya no se anexará al correo (el archivo se conserva en la carpeta adjuntos).", "ok")
    return redirect(url_for("proyecto_importar", pid=pid))


@app.post("/proyectos/<int:pid>/sincronizar")
def proyecto_sincronizar(pid):
    ok, txt = actualizar_datos(pid, forzar=True)
    flash(txt, "ok" if ok else "error")
    return redirect(request.referrer or url_for("dashboard"))


@app.post("/proyectos/<int:pid>/eliminar")
def proyecto_eliminar(pid):
    con = conectar()
    con.execute("DELETE FROM proyectos WHERE id=?", (pid,))
    con.commit()
    con.close()
    flash("Proyecto eliminado.", "ok")
    return redirect(url_for("mis_proyectos"))


@app.post("/proyectos/<int:pid>/duplicar")
def proyecto_duplicar(pid):
    con = conectar()
    p = con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone()
    if not p:
        abort(404)
    datos = dict(p)
    datos.pop("id")
    datos.update(nombre=datos["nombre"] + " (copia)", activo=0, ultimo_envio=None,
                 tfs_ultima_sync=None, tfs_error=None)
    cur = con.execute(f"INSERT INTO proyectos({', '.join(datos)}) VALUES "
                      f"({', '.join('?' for _ in datos)})", list(datos.values()))
    nuevo = cur.lastrowid
    con.execute("INSERT INTO tareas(proyecto_id, orden, descripcion, estado, observaciones, origen, "
                "tfs_id, recurrente) SELECT ?, orden, descripcion, estado, observaciones, origen, "
                "tfs_id, recurrente FROM tareas WHERE proyecto_id=?", (nuevo, pid))
    con.execute("INSERT INTO casos(proyecto_id, orden, nombre, identificados, disenados, origen) "
                "SELECT ?, orden, nombre, identificados, disenados, origen FROM casos WHERE proyecto_id=?",
                (nuevo, pid))
    con.commit()
    con.close()
    flash("Proyecto duplicado (queda inactivo hasta que lo revises).", "ok")
    return redirect(url_for("proyecto_form", pid=nuevo))


@app.post("/proyectos/<int:pid>/activar")
def proyecto_activar(pid):
    con = conectar()
    con.execute("UPDATE proyectos SET activo = 1 - activo WHERE id=?", (pid,))
    con.commit()
    con.close()
    return redirect(request.referrer or url_for("mis_proyectos"))


@app.route("/proyectos/<int:pid>/vista-previa")
def vista_previa(pid):
    con = conectar()
    d = datos_correo(con, pid)
    cfg = leer_config(con)
    con.close()
    if not d:
        abort(404)
    return render_template("vista_previa.html", d=d, pid=pid, cfg=cfg,
                           proximo=proximo_envio(d["proyecto"]))


@app.route("/proyectos/<int:pid>/correo.html")
def correo_crudo(pid):
    con = conectar()
    d = datos_correo(con, pid)
    con.close()
    if not d:
        abort(404)
    return Response(d["html"], mimetype="text/html")


@app.route("/proyectos/<int:pid>/descargar.eml")
def descargar_eml(pid):
    con = conectar()
    d = datos_correo(con, pid, para_envio=True)
    con.close()
    if not d:
        abort(404)
    msg = armar_mensaje(d)
    msg["X-Unsent"] = "1"  # Outlook lo abre como borrador listo para enviar
    nombre = re.sub(r"[^\w\-]+", "_", d["proyecto"]["nombre"])
    return Response(eml_bytes(msg), mimetype="message/rfc822",
                    headers={"Content-Disposition": f'attachment; filename="Estatus_{nombre}.eml"'})


@app.post("/proyectos/<int:pid>/enviar")
def enviar_ahora(pid):
    modo = request.form.get("modo", "todos")
    solo_a = None
    if modo == "a_mi":
        con = conectar()
        fila = con.execute("SELECT u.correo FROM proyectos p JOIN usuarios u ON u.id=p.usuario_id "
                           "WHERE p.id=?", (pid,)).fetchone()
        con.close()
        solo_a = fila["correo"] if fila else None
    ok, texto = enviar_estatus(pid, origen="manual" if not solo_a else "prueba a mí", solo_a=solo_a)
    flash(texto, "ok" if ok else "error")
    return redirect(request.referrer or url_for("mis_proyectos"))


# ---- Historial y configuración ------------------------------------------
@app.route("/historial")
def historial():
    con = conectar()
    uid = remitente_actual(con)
    cond, args = sql_mis_proyectos(uid, con) if uid else ("", ())
    filas = con.execute("SELECT * FROM historial" + (f" WHERE proyecto_id IN (SELECT id FROM proyectos WHERE {cond})"
                                                     if uid else "") + " ORDER BY id DESC LIMIT 300", args).fetchall()
    con.close()
    return render_template("historial.html", filas=filas)


@app.route("/configuracion", methods=["GET", "POST"])
def configuracion():
    con = conectar()
    if request.method == "POST":
        f = request.form
        if f.get("_seccion") == "equipo":
            carpeta = f.get("equipo_carpeta", "").strip().strip('"')
            valores = {"equipo_carpeta": carpeta}
            if carpeta and not os.path.isdir(os.path.expandvars(os.path.expanduser(carpeta))):
                flash(f"Aviso: no encuentro la carpeta «{carpeta}» en este equipo. Revisa la ruta o que OneDrive la "
                      "tenga sincronizada.", "error")
        elif f.get("_seccion") == "copia_jefe":
            valores = {"copia_jefe": ", ".join(separar_correos(f.get("copia_jefe", "")))}
        elif f.get("_seccion") == "resumen":
            valores = {"resumen_activo": "1" if f.get("resumen_activo") else "0",
                       "resumen_para": f.get("resumen_para", "").strip(),
                       "resumen_dias": ",".join(sorted(set(f.getlist("resumen_dias")), key=int)) or "4",
                       "resumen_hora": f.get("resumen_hora", "19:00") or "19:00"}
        elif f.get("_seccion") == "remitente":
            uid = remitente_actual(con)
            if uid:
                con.execute("UPDATE usuarios SET nombre=?, correo=?, firma=? WHERE id=?",
                            (f.get("nombre", "").strip() or cuenta_actual()["nombre"], f.get("correo", "").strip(),
                             f.get("firma", ""), uid))
            valores = {}
        elif f.get("_seccion") == "tfs":
            valores = {
                "tfs_url": f.get("tfs_url", "").strip().rstrip("/"),
                "tfs_sync_minutos": f.get("tfs_sync_minutos", "60").strip() or "0",
            }
        else:
            valores = {
                "metodo_envio": "outlook",
                "outlook_modo": f.get("outlook_modo", "enviar"),
                "modo_prueba": "1" if f.get("modo_prueba") else "0",
            }
        for k, v in valores.items():
            con.execute("INSERT OR REPLACE INTO config(clave, valor) VALUES (?,?)", (k, v))
        con.commit()
        flash("Configuración guardada.", "ok")
    cfg = leer_config(con)
    usuarios = con.execute("SELECT * FROM usuarios ORDER BY nombre").fetchall()
    uid = remitente_actual(con)
    remitente = con.execute("SELECT * FROM usuarios WHERE id=?", (uid,)).fetchone() if uid else None
    con.close()
    prueba = os.path.join(ADJUNTOS, "prueba_dashboard.png")
    return render_template("configuracion.html", cfg=cfg, usuarios=usuarios, remitente=remitente,
                           prueba_dash=(datetime.fromtimestamp(os.path.getmtime(prueba)).strftime("%Y-%m-%d %H:%M")
                                        if os.path.exists(prueba) else None))


# ---- Agenda del equipo (v4.12) ----------------------------------------------------
RE_CORREO = re.compile(r"^[^@\s<>,;]+@[^@\s<>,;]+\.[^@\s<>,;]+$")


def _alta_agenda(con, nombre, correo, puesto=""):
    nombre, correo = (nombre or "").strip(), _correo_simple(correo)
    if not nombre or not RE_CORREO.match(correo):
        return None, "Escribe el nombre y un correo válido."
    fila = con.execute("SELECT * FROM agenda WHERE LOWER(correo)=?", (correo,)).fetchone()
    if fila:
        return dict(fila), None
    con.execute("INSERT INTO agenda(nombre, correo, puesto, creado) VALUES (?,?,?,?)",
                (nombre, correo, (puesto or "").strip(), datetime.now().strftime("%Y-%m-%d %H:%M")))
    return dict(con.execute("SELECT * FROM agenda WHERE LOWER(correo)=?", (correo,)).fetchone()), None


@app.route("/agenda", methods=["GET", "POST"])
def agenda():
    """Agenda del equipo: las personas que se pueden elegir como líder o integrantes de un proyecto."""
    con = conectar()
    if request.method == "POST":
        _, error = _alta_agenda(con, request.form.get("nombre"), request.form.get("correo"), request.form.get("puesto"))
        con.commit()
        flash(error or "Persona agregada a la agenda.", "error" if error else "ok")
        con.close()
        return redirect(url_for("agenda"))
    sincronizar_agenda(con, carpeta_equipo(leer_config(con)))
    con.commit()
    gente = agenda_lista(con)
    uso = {}
    for r in con.execute("SELECT i.correo, i.lider, p.nombre FROM integrantes i JOIN proyectos p ON p.id=i.proyecto_id "
                         "ORDER BY p.nombre"):
        uso.setdefault(_correo_simple(r["correo"]), []).append(r["nombre"] + (" (líder)" if r["lider"] else ""))
    con.close()
    return render_template("agenda.html", gente=gente, uso=uso)


@app.post("/agenda/agregar")
def agenda_agregar():
    datos = request.get_json(silent=True) or {}
    con = conectar()
    contacto, error = _alta_agenda(con, datos.get("nombre"), datos.get("correo"), datos.get("puesto"))
    con.commit()
    con.close()
    return jsonify(ok=not error, error=error, contacto=contacto)


@app.post("/agenda/<int:aid>/editar")
def agenda_editar(aid):
    nombre = request.form.get("nombre", "").strip()
    con = conectar()
    fila = con.execute("SELECT * FROM agenda WHERE id=?", (aid,)).fetchone()
    if not fila:
        con.close()
        abort(404)
    if nombre:
        con.execute("UPDATE agenda SET nombre=?, puesto=? WHERE id=?", (nombre, request.form.get("puesto", "").strip(), aid))
        con.execute("UPDATE integrantes SET nombre=? WHERE LOWER(correo)=?", (nombre, _correo_simple(fila["correo"])))
        con.commit()
        flash("Datos actualizados.", "ok")
    con.close()
    return redirect(url_for("agenda"))


@app.post("/agenda/<int:aid>/eliminar")
def agenda_eliminar(aid):
    con = conectar()
    fila = con.execute("SELECT * FROM agenda WHERE id=?", (aid,)).fetchone()
    if fila:
        usado = con.execute("SELECT COUNT(*) FROM integrantes WHERE LOWER(correo)=?",
                            (_correo_simple(fila["correo"]),)).fetchone()[0]
        if usado:
            flash(f"{fila['nombre']} está en {usado} proyecto(s); quítalo de esos proyectos antes de borrarlo.", "error")
        else:
            con.execute("DELETE FROM agenda WHERE id=?", (aid,))
            con.commit()
            flash(f"{fila['nombre']} se quitó de la agenda.", "ok")
    con.close()
    return redirect(url_for("agenda"))


DAILYS_DEMO = [
    {"asunto": "Daily Receta Colectiva - QA", "inicio": "10:00", "fin": "10:30", "dias": [0, 1, 2, 3, 4], "teams": True,
     "recurrente": True, "lugar": "Reunión de Microsoft Teams"},
    {"asunto": "Daily EDI Integración", "inicio": "11:00", "fin": "11:15", "dias": [0, 1, 2, 3, 4], "teams": True,
     "recurrente": True, "lugar": "Reunión de Microsoft Teams"},
    {"asunto": "Daily MOCE / PHEDS", "inicio": "09:30", "fin": "09:45", "dias": [0, 2, 4], "teams": True,
     "recurrente": True, "lugar": "Reunión de Microsoft Teams"},
    {"asunto": "Seguimiento semanal QA (Coordinación)", "inicio": "16:00", "fin": "17:00", "dias": [3], "teams": True,
     "recurrente": True, "lugar": "Reunión de Microsoft Teams"},
]
RE_DAILY = re.compile(r"daily|dailies|diari[ao]|stand ?up|scrum|seguimiento", re.I)


def ordenar_dailys(lista, proyecto):
    """Primero las reuniones que parecen daily y mencionan el proyecto; luego Teams; luego el resto."""
    claves = [t for t in re.split(r"[^\wáéíóúñ]+", (proyecto or "").lower()) if len(t) >= 3]
    def puntos(r):
        a = (r.get("asunto") or "").lower()
        return (-(2 if RE_DAILY.search(a) else 0) - (3 if any(k in a for k in claves) else 0)
                - (1 if r.get("teams") else 0) - (1 if r.get("recurrente") else 0), r.get("inicio") or "")
    for r in lista:
        r["horario"] = texto_horario(r["inicio"], r["fin"]) if r.get("inicio") and r.get("fin") else ""
        r["dias_texto"] = texto_dias_daily(",".join(str(d) for d in r.get("dias") or [])) if r.get("dias") else ""
        r["sugerida"] = bool(RE_DAILY.search(r.get("asunto") or "")) and any(k in (r.get("asunto") or "").lower()
                                                                            for k in claves)
    return sorted(lista, key=puntos)


@app.get("/outlook/dailys")
def outlook_dailys():
    """Reuniones de Teams/Outlook de los próximos 14 días para elegir el horario de la daily."""
    proyecto = request.args.get("proyecto", "")
    if DEMO:
        return jsonify(ok=True, demo=True, reuniones=ordenar_dailys([dict(r) for r in DAILYS_DEMO], proyecto))
    try:
        lista = outlook.reuniones(dias=14)
    except outlook.ErrorOutlook as e:
        return jsonify(ok=False, error=str(e))
    return jsonify(ok=True, reuniones=ordenar_dailys(lista, proyecto)[:40])


@app.post("/configuracion/probar-outlook")
def probar_outlook():
    """Comprueba la conexión del agente de envío con Outlook y la muestra como alerta."""
    try:
        lista = outlook.cuentas()
        con = conectar()
        correos = {u["correo"].lower(): u["nombre"] for u in con.execute("SELECT * FROM usuarios")}
        con.close()
        propias = {x.lower() for x in lista}
        conectados = [c for c in correos if c in propias]
        faltan = [n for c, n in correos.items() if c not in propias]
        if not lista:
            alerta("error", "Outlook sin cuentas",
                   "El agente de envío abrió Outlook, pero no encontró ninguna cuenta de correo configurada. "
                   "Abre Outlook, inicia sesión con tu correo institucional y vuelve a probar.")
        elif faltan:
            alerta("aviso", "Correo conectado con el agente (con aviso)",
                   f"El agente de envío está conectado con Outlook ({', '.join(lista)}). "
                   f"El correo de {', '.join(faltan)} no está como cuenta en este Outlook: sus estatus saldrán "
                   "desde la cuenta predeterminada.")
        else:
            alerta("ok", "Correo conectado con el agente",
                   "El agente de envío del sistema está conectado con Outlook y listo para enviar los estatus "
                   f"desde {', '.join(conectados or lista)}. La copia de cada envío queda en Elementos enviados. "
                   "No se envió ningún correo en esta prueba.")
    except outlook.ErrorOutlook as e:
        alerta("error", "El correo no está conectado",
               f"El agente de envío no pudo conectarse con Outlook: {e} Abre Outlook (clásico) con tu cuenta "
               "institucional y vuelve a probar.")
    return redirect(url_for("configuracion"))


def alerta(tipo, titulo, texto):
    """Mensaje que se muestra como ventana emergente (ok | aviso | error)."""
    flash(f"{titulo}\x1f{texto}", f"alerta-{tipo}")


@app.post("/configuracion/probar-tfs")
def probar_tfs():
    if DEMO:
        alerta("aviso", "Demostración", "En la demostración no se consulta TFS; los datos de TFS son de ejemplo.")
        return redirect(url_for("configuracion") + "#tfs")
    url = request.form.get("url", "").strip()
    con = conectar()
    cfg = leer_config(con)
    con.close()
    url = url or cfg.get("tfs_url") or ""
    if not url:
        flash("Escribe la URL de TFS que quieres probar.", "error")
        return redirect(url_for("configuracion") + "#tfs")
    try:
        estado, _ = tfs_windows.obtener(url, espera=45)
        if 200 <= estado < 400:
            flash(f"Acceso correcto: TFS aceptó tu usuario de Windows ({url}).", "ok")
            if "_dashboards" in url:
                try:
                    tfs_windows.capturar_dashboard(url, os.path.join(ADJUNTOS, "prueba_dashboard.png"))
                    flash("Imagen del dashboard tomada: así se anexará al correo (abajo).", "ok")
                except ErrorTFS as e:
                    flash(f"Acceso correcto, pero no se pudo tomar la imagen del dashboard: {e}", "error")
        else:
            flash(f"TFS: {tfs_windows.mensaje_estado(estado)}", "error")
    except ErrorTFS as e:
        flash(f"TFS: {e}", "error")
    return redirect(url_for("configuracion") + "#tfs")


# ==========================================================================
inicializar_db()
if DEMO:
    demo.preparar(sys.modules[__name__])

if __name__ == "__main__" and "--humo" in sys.argv:
    _informe = humo.ejecutar(sys.modules[__name__], incluir_outlook="--outlook" in sys.argv,
                             programador_activo=False)
    humo.guardar(sys.modules[__name__], _informe)
    print(humo.texto(_informe))
    sys.exit(1 if _informe["estado"] == "falla" else 0)

def cerrar_instancias_anteriores(puerto):
    """Windows: cierra otra copia del sistema que siga atendiendo el mismo puerto (p. ej. una ventana
    oculta de una versión anterior), para que no haya dos programadores enviando el mismo correo."""
    if os.name != "nt":
        return []
    script = r"""
$ErrorActionPreference = 'SilentlyContinue'
$yo = @(__YO__)
$ids = @(Get-NetTCPConnection -LocalPort __PUERTO__ -State Listen | Select-Object -ExpandProperty OwningProcess -Unique)
$cerrados = @()
foreach ($id in $ids) {
  if ($yo -contains $id) { continue }
  $p = Get-CimInstance Win32_Process -Filter "ProcessId=$id"
  if ($p -and $p.CommandLine -match 'app\.py' -and $p.CommandLine -notmatch '--humo') {
    Stop-Process -Id $id -Force
    $cerrados += $id
    $padre = Get-CimInstance Win32_Process -Filter ("ProcessId=" + $p.ParentProcessId)
    if ($padre -and -not ($yo -contains $padre.ProcessId) -and $padre.CommandLine -match 'app\.py') {
      Stop-Process -Id $padre.ProcessId -Force; $cerrados += $padre.ProcessId }
  }
}
'@@CERRADOS@@' + ($cerrados -join ',')
""".replace("__YO__", f"{os.getpid()},{os.getppid()}").replace("__PUERTO__", str(int(puerto)))
    try:
        cod = base64.b64encode(script.encode("utf-16-le")).decode("ascii")
        import subprocess
        r = subprocess.run(["powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", cod],
                           capture_output=True, timeout=40, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
        salida = r.stdout.decode("utf-8", "replace")
        ids = salida.split("@@CERRADOS@@", 1)[1].strip() if "@@CERRADOS@@" in salida else ""
        return [x for x in ids.split(",") if x.strip()]
    except Exception:  # noqa: BLE001 — nunca impedir el arranque
        return []


HOST_LOCAL = "127.0.0.1"  # RN-20: solo la PC del operativo; no se configura


def direccion_escucha():
    """RN-20: el servidor solo escucha en 127.0.0.1. ESTATUS_HOST se retiró en la 4.13 y se ignora."""
    pedida = os.environ.get("ESTATUS_HOST")
    if pedida and pedida != HOST_LOCAL:
        print(f"AVISO: ESTATUS_HOST={pedida} se ignora. El sistema solo escucha en {HOST_LOCAL} (RN-20).")
    return HOST_LOCAL


if __name__ == "__main__":
    host = direccion_escucha()
    puerto = int(os.environ.get("ESTATUS_PUERTO", str(PUERTO_DEMO) if DEMO else "5000"))
    _cerrados = cerrar_instancias_anteriores(puerto)
    if _cerrados:
        print(f"Se cerró una copia anterior del sistema que seguía abierta (proceso {', '.join(_cerrados)}).")
        time.sleep(1.5)
    threading.Thread(target=ciclo_programador, daemon=True).start()
    if not DEMO:
        threading.Thread(target=humo_al_arrancar, daemon=True).start()
    if os.environ.get("ESTATUS_NO_NAVEGADOR") != "1":
        threading.Timer(1.5, lambda: webbrowser.open(f"http://127.0.0.1:{puerto}/dashboard")).start()
    print(f"SICE v{VERSION}{' (DEMOSTRACIÓN)' if DEMO else ''} activo en "
          f"http://127.0.0.1:{puerto}  (Ctrl+C para detener)")
    print("Mantén esta ventana abierta para que los envíos automáticos se realicen.")
    app.run(host=host, port=puerto, debug=False, use_reloader=False)
