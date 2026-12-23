"""Carga una COPIA de estatus.db (v4.13) en la base PostgreSQL de SICE.

Sigue docs/migracion/mapeo-carga-4.13.md. Es una PROPUESTA para el plan de migracion: no se ha corrido
contra ningun ambiente institucional.

Uso (simulacion: hace todo y al final deshace; no copia archivos):
    python cargar_4_13.py --sqlite copia.db --esquema <esquema> --ambiente DS --huerfanos omitir

Para escribir de verdad se agrega --ejecutar (y --adjuntos y --nfs-ruta si hay archivos).

Conexion: solo por las variables estandar de libpq (PGHOST, PGPORT, PGDATABASE, PGUSER y la contrasena en
PGPASSWORD o en ~/.pgpass). El programa no tiene valores por omision: si falta una, se detiene y la nombra
(regla comun 3). Corre con el usuario owner del ambiente, porque app no tiene permisos para cargar todo.

Una transaccion por copia: si algo falla, no queda nada a medias en la base.

Login institucional (aprobado 18/12/2026): no se cargan hash de contrasenas ni tokens de restablecimiento.
--mapa-cuentas es un CSV "usuario_4_13,usuario_red" que vincula cada cuenta con su usuario del Directorio
Activo. La cuenta que no esta en el mapa se carga con su usuario de la 4.13 e ind_pendiente = true.
"""
import argparse
import csv
import hashlib
import json
import os
import re
import shutil
import sqlite3
import sys
import unicodedata
from collections import Counter, defaultdict
from datetime import datetime
from email.utils import getaddresses
from zoneinfo import ZoneInfo

ZONA = ZoneInfo("America/Mexico_City")
QUIEN = "MIGRACION"
VARIABLES_PG = ("PGHOST", "PGDATABASE", "PGUSER")

ESTADO_TAREA = {"Concluido": "concluido", "En proceso": "en_proceso", "Pendiente": "pendiente",
                "Bloqueado": "bloqueado", "Cancelado": "cancelado"}
SALUDO = {"auto": "auto", "Buenos días": "buenos_dias", "Buenas tardes": "buenas_tardes",
          "Buenas noches": "buenas_noches"}
DISPARO = {"manual": "manual", "programado": "programado", "prueba a mí": "prueba_propia"}
ESTADO_ENVIO = {"enviado": "enviado", "borrador": "borrador", "modo prueba": "modo_prueba", "error": "error"}
ESTADOS_DISENADO_DEFAULT = "Ready, Closed, Listo, Cerrado, Diseñado, Design Complete"
# De config no se cargan: secretos, rutas de la PC y marcas de la demo o de la carpeta del equipo (R-07).
CONFIG_EXCLUIDA = {"clave_sesion", "equipo_carpeta", "equipo_ultima_pub", "demo_preparado", "demo_version"}
CUENTA_MIGRACION = "migracion"
PROYECTO_ELIMINADO = "Proyectos eliminados (migración)"


class Reporte:
    def __init__(self):
        self.leidas = Counter()
        self.cargadas = Counter()
        self.omitidas = defaultdict(Counter)
        self.avisos = []

    def omitir(self, tabla, motivo):
        self.omitidas[tabla][motivo] += 1

    def imprimir(self, ejecutado):
        print("\n== Reporte de carga ==")
        print("Modo:", "EJECUTADO (commit)" if ejecutado else "SIMULACION (rollback, sin copiar archivos)")
        print(f"{'tabla 4.13':<20} {'leidas':>7} {'cargadas':>9}  omitidas")
        for t in sorted(set(self.leidas) | set(self.cargadas) | set(self.omitidas)):
            om = ", ".join(f"{m}: {n}" for m, n in self.omitidas[t].items()) or "-"
            print(f"{t:<20} {self.leidas[t]:>7} {self.cargadas[t]:>9}  {om}")
        for a in self.avisos:
            print("AVISO:", a)


def fallar(msg):
    print("ERROR:", msg, file=sys.stderr)
    sys.exit(2)


def ts(valor):
    """Texto de fecha de la 4.13 (hora local de Mexico) -> datetime con zona, o None."""
    if not valor:
        return None
    for fmt in ("%Y-%m-%d %H:%M:%S", "%Y-%m-%d %H:%M", "%Y-%m-%dT%H:%M:%S", "%Y-%m-%d"):
        try:
            return datetime.strptime(valor[:19], fmt).replace(tzinfo=ZONA)
        except ValueError:
            continue
    return None


def fecha(valor):
    d = ts(valor)
    return d.date() if d else None


def json_o_none(valor, reporte, donde):
    if valor in (None, ""):
        return None
    try:
        return json.dumps(json.loads(valor), ensure_ascii=False)
    except ValueError:
        reporte.avisos.append(f"{donde}: no es JSON valido; se carga nulo")
        return None


def dashboards_json(texto):
    """'titulo | url' por linea -> arreglo JSON (mapeo, H-13)."""
    filas = []
    for linea in (texto or "").splitlines():
        if not linea.strip():
            continue
        titulo, _, url = linea.partition("|")
        filas.append({"titulo": titulo.strip(), "url": url.strip()})
    return json.dumps(filas, ensure_ascii=False) if filas else None


def correos(texto):
    """Igual que separar_correos() de la 4.13: (nombre, correo en minusculas), sin repetidos."""
    vistos, salida = set(), []
    for nombre, correo in getaddresses([(texto or "").replace(";", ",").replace("\n", ",")]):
        correo = correo.strip().lower()
        if correo and correo not in vistos:
            vistos.add(correo)
            salida.append((nombre.strip() or None, correo))
    return salida


def conjunto(texto):
    return {x.strip().lower() for x in (texto or "").split(",") if x.strip()}


def nombre_seguro(nombre):
    base = unicodedata.normalize("NFKD", os.path.basename(nombre)).encode("ascii", "ignore").decode()
    return re.sub(r"[^A-Za-z0-9._-]+", "_", base).strip("._") or "archivo"


def sha256(ruta):
    h = hashlib.sha256()
    with open(ruta, "rb") as f:
        for bloque in iter(lambda: f.read(1 << 16), b""):
            h.update(bloque)
    return h.hexdigest()


def leer_mapa(ruta):
    """CSV usuario_4_13,usuario_red (con o sin encabezado) -> dict en minusculas."""
    if not ruta:
        return {}
    mapa = {}
    with open(ruta, newline="", encoding="utf-8") as f:
        for fila in csv.reader(f):
            if len(fila) < 2 or not fila[0].strip() or fila[0].strip().lower() == "usuario_4_13":
                continue
            red = fila[1].strip().lower()
            if not re.fullmatch(r"[a-z0-9._-]{1,50}", red):
                fallar(f"usuario de red invalido en el mapa: {red!r}")
            mapa[fila[0].strip().lower()] = red
    return mapa


class Carga:
    def __init__(self, pg, lite, a, reporte):
        self.pg, self.lite, self.a, self.r = pg, lite, a, reporte
        self.e = a.esquema
        self.cat = {}
        self.cuenta_de_usuario = {}   # usuarios.id -> sicet_cuenta.id
        self.cuenta_de_login = {}     # cuentas.usuario (minusculas) -> sicet_cuenta.id
        self.cuenta_vieja = {}        # cuentas.id -> sicet_cuenta.id
        self.proyecto = {}            # proyectos.id -> sicet_proyecto.id
        self.respaldo = {}            # respaldos.id -> sicet_respaldo.id
        self.mapa = leer_mapa(a.mapa_cuentas)
        self.archivos = []            # (origen, destino absoluto, sha) a copiar
        self._cuenta_migracion = None
        self._proyecto_eliminado = None

    # --- utilidades ---------------------------------------------------------------------------------
    def q(self, sql, *args):
        with self.pg.cursor() as c:
            c.execute(sql.replace("{e}", self.e), args)
            return c.fetchone() if c.description else None

    def alta(self, tabla, datos):
        cols = list(datos) + ["cve_usuario_alta"]
        marcas = ", ".join(["%s"] * len(cols))
        return self.q(f"INSERT INTO {{e}}.{tabla} ({', '.join(cols)}) VALUES ({marcas}) RETURNING id_{tabla.split('_', 1)[1]}",
                      *datos.values(), QUIEN)[0]

    def id_cat(self, mn, cve):
        clave = (mn, cve)
        if clave not in self.cat:
            fila = self.q(f"SELECT id_{mn} FROM {{e}}.sicec_{mn} WHERE cve_{mn} = %s AND stp_baja IS NULL", cve)
            if not fila:
                fallar(f"falta la cve '{cve}' en sicec_{mn}: corra antes V2__sice_semillas_catalogos.sql")
            self.cat[clave] = fila[0]
        return self.cat[clave]

    def filas(self, tabla):
        if not self.lite.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", (tabla,)).fetchone():
            return []
        filas = self.lite.execute(f"SELECT * FROM {tabla} ORDER BY id" if tabla != "config"
                                  else "SELECT * FROM config").fetchall()
        self.r.leidas[tabla] += len(filas)
        return filas

    def migrar_huerfano(self):
        return self.a.huerfanos == "cuenta-migracion"

    def cuenta_migracion(self):
        if self._cuenta_migracion is None:
            fila = self.q("SELECT id_cuenta FROM {e}.sicet_cuenta WHERE cve_cuenta = %s AND stp_baja IS NULL",
                          CUENTA_MIGRACION)
            self._cuenta_migracion = fila[0] if fila else self.alta("sicet_cuenta", {
                "cve_cuenta": CUENTA_MIGRACION, "nom_cuenta": "Datos sin dueño (migración)",
                "id_rol": self.id_cat("rol", "operativo"), "ind_pendiente": True})
        return self._cuenta_migracion

    def proyecto_eliminado(self):
        if self._proyecto_eliminado is None:
            self._proyecto_eliminado = self.alta("sicet_proyecto", {
                "id_cuenta": self.cuenta_migracion(), "nom_proyecto": PROYECTO_ELIMINADO,
                "id_saludo": self.id_cat("saludo", "auto"),
                "id_agrupacion_caso": self.id_cat("agrupacion_caso", "area"), "ind_pausado": True})
        return self._proyecto_eliminado

    def padre_proyecto(self, tabla, pid):
        if pid in self.proyecto:
            return self.proyecto[pid]
        if self.migrar_huerfano():
            self.r.avisos.append(f"{tabla}: fila de proyecto inexistente ({pid}) asignada a '{PROYECTO_ELIMINADO}'")
            return self.proyecto_eliminado()
        self.r.omitir(tabla, "proyecto inexistente (H-10)")
        return None

    def archivo(self, pid_nuevo, tipo, origen, id_respaldo=None):
        if not os.path.isfile(origen):
            self.r.avisos.append(f"archivo no encontrado, no se carga: {origen}")
            return
        nombre = nombre_seguro(origen)
        relativa = f"SICE/{self.a.ambiente}/{tipo}/v1_{pid_nuevo}_{nombre}"
        destino = os.path.realpath(os.path.join(self.a.nfs_ruta or ".", relativa))
        base = os.path.realpath(self.a.nfs_ruta or ".")
        if not destino.startswith(base + os.sep):
            fallar(f"ruta fuera de la carpeta base del NFS: {relativa}")
        huella = sha256(origen)
        ext = os.path.splitext(nombre)[1].lower()
        mime = {".png": "image/png", ".jpg": "image/jpeg", ".jpeg": "image/jpeg", ".xlsx":
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", ".csv": "text/csv"}.get(
            ext, "application/octet-stream")
        self.alta("sicet_archivo", {"id_proyecto": pid_nuevo, "id_tipo_archivo": self.id_cat("tipo_archivo", tipo),
                                   "id_respaldo": id_respaldo, "nom_original": os.path.basename(origen)[:255],
                                   "ref_ruta_relativa": relativa, "ref_mime": mime,
                                   "num_bytes": os.path.getsize(origen), "cve_sha256": huella})
        self.archivos.append((origen, destino, huella))
        self.r.cargadas["archivos"] += 1

    # --- tablas -------------------------------------------------------------------------------------
    def config(self):
        for f in self.filas("config"):
            if f["clave"] in CONFIG_EXCLUIDA:
                self.r.omitir("config", "secreto, ruta local o marca de demo (R-07)")
                continue
            fila = self.q("INSERT INTO {e}.sicep_parametro (cve_parametro, ref_valor, cve_usuario_alta) "
                          "VALUES (%s, %s, %s) ON CONFLICT (cve_parametro) DO NOTHING RETURNING 1",
                          f["clave"], (f["valor"] or "")[:1000], QUIEN)
            if fila:
                self.r.cargadas["config"] += 1
            else:
                self.r.omitir("config", "ya existia (se conserva el primero)")

    def cuentas(self):
        usuarios = {u["id"]: u for u in self.filas("usuarios")}
        rol_operativo = self.id_cat("rol", "operativo")
        for c in self.filas("cuentas"):
            viejo = (c["usuario"] or "").strip().lower()
            cve = self.mapa.get(viejo, viejo)
            sin_vincular = viejo not in self.mapa
            u = usuarios.get(c["usuario_id"])
            existente = self.q("SELECT id_cuenta FROM {e}.sicet_cuenta WHERE cve_cuenta = %s AND stp_baja IS NULL", cve)
            if existente:
                nuevo = existente[0]
                self.r.omitir("cuentas", "ya cargada desde otra PC (se une)")
            else:
                correo = (c["correo"] or (u["correo"] if u else "") or "").strip().lower() or None
                nuevo = self.alta("sicet_cuenta", {
                    "cve_cuenta": cve, "nom_cuenta": c["nombre"],
                    "ref_correo": correo,
                    "id_rol": self.id_cat("rol", c["rol"]) if c["rol"] in ("operativo", "jefe") else rol_operativo,
                    "stp_ultimo_acceso": ts(c["ultimo_acceso"]),
                    "ind_pendiente": bool(c["pendiente"]) or sin_vincular,
                    "des_firma": u["firma"] if u else None})
                if sin_vincular:
                    self.r.avisos.append(f"cuenta '{viejo}' sin usuario de red en --mapa-cuentas: queda pendiente")
                if not c["activo"]:
                    self.q("UPDATE {e}.sicet_cuenta SET stp_baja = CURRENT_TIMESTAMP, cve_usuario_baja = %s "
                           "WHERE id_cuenta = %s", QUIEN, nuevo)
                self.r.cargadas["cuentas"] += 1
            self.cuenta_vieja[c["id"]] = nuevo
            self.cuenta_de_login[viejo] = nuevo
            if c["usuario_id"] is not None:
                self.cuenta_de_usuario[c["usuario_id"]] = nuevo
        for uid in usuarios:
            if uid in self.cuenta_de_usuario:
                self.r.cargadas["usuarios"] += 1
            elif self.migrar_huerfano():
                self.cuenta_de_usuario[uid] = self.cuenta_migracion()
                self.r.avisos.append(f"usuario {uid} sin cuenta: sus proyectos van a la cuenta '{CUENTA_MIGRACION}'")
                self.r.cargadas["usuarios"] += 1
            else:
                self.r.omitir("usuarios", "sin cuenta (H-10); sus proyectos tambien se omiten")

    def proyectos(self):
        for p in self.filas("proyectos"):
            cuenta = self.cuenta_de_usuario.get(p["usuario_id"])
            if cuenta is None:
                self.r.omitir("proyectos", "usuario sin cuenta (H-10)")
                continue
            hora = p["hora_envio"] or ""
            if not re.fullmatch(r"([01][0-9]|2[0-3]):[0-5][0-9]", hora):
                self.r.avisos.append(f"proyecto {p['id']}: hora_envio '{hora}' invalida; se carga 18:00")
                hora = "18:00"
            saludo = SALUDO.get(p["saludo"] or "auto")
            if saludo is None:
                self.r.avisos.append(f"proyecto {p['id']}: saludo '{p['saludo']}' fuera de catalogo; se carga auto")
                saludo = "auto"
            nuevo = self.alta("sicet_proyecto", {
                "id_cuenta": cuenta, "nom_proyecto": p["nombre"], "nom_destinatario": p["destinatario_nombre"],
                "des_asunto": p["asunto"], "id_saludo": self.id_cat("saludo", saludo), "des_intro": p["intro"],
                "des_horario": p["horario"], "des_titulo_cp": p["titulo_cp"], "des_nota": p["nota"],
                "des_cierre": p["cierre"], "ref_hora_envio": hora, "ind_pausado": not bool(p["activo"]),
                "fec_ultimo_envio": fecha(p["ultimo_envio"]), "cve_huella_envio": p["huella_envio"],
                "nom_proyecto_tfs": p["tfs_proyecto"], "ref_consulta_hallazgos": p["tfs_q_hallazgos"],
                "ref_consulta_tareas": p["tfs_q_tareas"], "ref_consulta_casos": p["tfs_q_casos"],
                "id_agrupacion_caso": self.id_cat("agrupacion_caso", p["tfs_casos_agrupar"] or "area"),
                "ind_sync_antes": bool(p["tfs_sync_antes"]), "ind_incluir_hallazgos": bool(p["incluir_hallazgos"]),
                "ind_limpiar_concluidas": bool(p["limpiar_concluidas"]), "stp_ultima_sync": ts(p["tfs_ultima_sync"]),
                "des_error_sync": p["tfs_error"], "ref_carpeta_importacion": None,
                "ref_patron_hallazgo": p["import_pat_hallazgo"], "ref_patron_tarea": p["import_pat_tarea"],
                "ref_patron_caso": p["import_pat_caso"], "ref_patron_hu": p["import_pat_hu"],
                "ref_importaciones": json_o_none(p["tfs_importaciones"], self.r, f"proyecto {p['id']} importaciones"),
                "ref_avance": json_o_none(p["avance_json"], self.r, f"proyecto {p['id']} avance"),
                "ref_enlace_tfs": p["tfs_enlace"], "ref_dashboards": dashboards_json(p["tfs_dashboards"]),
                "ref_consulta_url": p["tfs_consulta_url"], "stp_dashboards": ts(p["tfs_dash_fecha"]),
                "nom_sprint_actual": p["sprint_actual"]})
            self.proyecto[p["id"]] = nuevo
            self.r.cargadas["proyectos"] += 1
            if p["import_carpeta"]:
                self.r.omitir("proyectos.import_carpeta", "ruta local de la PC (no existe en el pod)")
            for tipo, campo in (("semanal", "dias_envio"), ("daily", "dias_daily")):
                for d in sorted({x.strip() for x in (p[campo] or "").split(",") if x.strip()}):
                    if re.fullmatch(r"[0-6]", d):
                        self.alta("sicet_dia_envio", {"id_proyecto": nuevo,
                                                     "id_tipo_envio": self.id_cat("tipo_envio", tipo),
                                                     "id_dia_semana": self.id_cat("dia_semana", d)})
                        self.r.cargadas["dias de envio"] += 1
            for tipo, campo in (("para", "para"), ("cc", "cc")):
                for orden, (nombre, correo) in enumerate(correos(p[campo]), 1):
                    self.alta("sicet_destinatario", {"id_proyecto": nuevo,
                                                    "id_tipo_destinatario": self.id_cat("tipo_destinatario", tipo),
                                                    "nom_destinatario": nombre, "ref_correo": correo,
                                                    "num_orden": orden})
                    self.r.cargadas["destinatarios"] += 1
            estados = conjunto(p["tfs_estados_disenado"])
            if estados and estados != conjunto(ESTADOS_DISENADO_DEFAULT):
                for e in sorted(estados):
                    self.alta("sicet_estado_disenado", {"id_proyecto": nuevo, "nom_estado_tfs": e[:100]})
                    self.r.cargadas["estados disenado"] += 1
            if self.a.adjuntos:
                if p["tfs_imagen"]:
                    self.archivo(nuevo, "imagen_tfs", os.path.join(self.a.adjuntos, p["tfs_imagen"]))
                for n in range(1, 21):
                    ruta = os.path.join(self.a.adjuntos, f"proyecto_{p['id']}_dashboard_{n}.png")
                    if os.path.isfile(ruta):
                        self.archivo(nuevo, "dashboard", ruta)

    def tareas(self):
        for t in self.filas("tareas"):
            pid = self.padre_proyecto("tareas", t["proyecto_id"])
            if pid is None:
                continue
            estado = ESTADO_TAREA.get(t["estado"])
            if estado is None:
                self.r.avisos.append(f"tarea {t['id']}: estado '{t['estado']}' -> pendiente [POR CONFIRMAR]")
                estado = "pendiente"
            self.alta("sicet_tarea", {"id_proyecto": pid, "num_orden": t["orden"], "des_tarea": t["descripcion"],
                                     "id_estado_tarea": self.id_cat("estado_tarea", estado),
                                     "des_observacion": t["observaciones"],
                                     "id_origen_registro": self.id_cat("origen_registro",
                                                                       "tfs" if t["origen"] == "tfs" else "manual"),
                                     "num_item_tfs": t["tfs_id"], "ind_recurrente": bool(t["recurrente"])})
            self.r.cargadas["tareas"] += 1

    def casos(self):
        for c in self.filas("casos"):
            pid = self.padre_proyecto("casos", c["proyecto_id"])
            if pid is None:
                continue
            self.alta("sicet_avance_caso_area", {
                "id_proyecto": pid, "num_orden": c["orden"], "nom_area": c["nombre"],
                "num_identificados": c["identificados"] or 0, "num_disenados": c["disenados"] or 0,
                "id_origen_registro": self.id_cat("origen_registro", "tfs" if c["origen"] == "tfs" else "manual")})
            self.r.cargadas["casos"] += 1

    def historial(self):
        for h in self.filas("historial"):
            if h["proyecto_id"] is None:
                if (h["proyecto_nombre"] or "") != "Resumen del equipo":
                    self.r.omitir("historial", "sin proyecto y no es el resumen del equipo (H-19)")
                    continue
                pid = None
            else:
                pid = self.padre_proyecto("historial", h["proyecto_id"])
                if pid is None:
                    continue
            disparo, estado = DISPARO.get(h["origen"]), ESTADO_ENVIO.get(h["estado"])
            if disparo is None or estado is None:
                self.r.omitir("historial", f"valor sin catalogo ({h['origen']}/{h['estado']})")
                continue
            momento = ts(h["fecha"])
            if momento is None:
                self.r.omitir("historial", "fecha ilegible")
                continue
            self.alta("sicet_envio", {"id_proyecto": pid, "nom_proyecto": h["proyecto_nombre"] or "(sin nombre)",
                                     "id_disparo_envio": self.id_cat("disparo_envio", disparo),
                                     "ref_destinatarios": (h["destinatarios"] or "")[:4100] or None,
                                     "des_asunto": h["asunto"], "id_estado_envio": self.id_cat("estado_envio", estado),
                                     "des_detalle": (h["detalle"] or "")[:4000] or None,
                                     "ind_sin_cambios": bool(h["sin_cambios"]), "stp_envio": momento})
            self.r.cargadas["historial"] += 1

    def tfs_items(self):
        vistos = set()
        for i in self.filas("tfs_items"):
            pid = self.padre_proyecto("tfs_items", i["proyecto_id"])
            if pid is None:
                continue
            if i["tipo"] not in ("hu", "hallazgo", "tarea", "caso") or i["tfs_id"] is None:
                self.r.omitir("tfs_items", "tipo o numero de TFS invalido")
                continue
            if (pid, i["tipo"], i["tfs_id"]) in vistos:
                self.r.omitir("tfs_items", "repetido en la misma copia")
                continue
            vistos.add((pid, i["tipo"], i["tfs_id"]))
            self.alta("sicet_item_tfs", {
                "id_proyecto": pid, "id_tipo_item_tfs": self.id_cat("tipo_item_tfs", i["tipo"]),
                "num_item_tfs": i["tfs_id"], "des_titulo": i["titulo"], "tip_work_item_tfs": i["tipo_wi"],
                "nom_estado_tfs": i["estado"], "nom_asignado": i["asignado"], "nom_severidad": i["severidad"],
                "nom_prioridad": i["prioridad"], "nom_area": i["area"], "des_etiquetas": i["etiquetas"],
                "stp_creado_tfs": ts(i["creado"]), "stp_modificado_tfs": ts(i["modificado"]),
                "ref_url": i["url"], "nom_iteracion": i["iteracion"]})
            self.r.cargadas["tfs_items"] += 1

    def estatus_semanal(self):
        for s in self.filas("estatus_semanal"):
            pid = self.padre_proyecto("estatus_semanal", s["proyecto_id"])
            if pid is None:
                continue
            lunes, momento = fecha(s["semana"]), ts(s["fecha"])
            if lunes is None or lunes.isoweekday() != 1 or momento is None:
                self.r.omitir("estatus_semanal", "semana que no es lunes o fecha ilegible")
                continue
            self.alta("sicet_estatus_semanal", {
                "id_proyecto": pid, "fec_semana": lunes, "stp_estatus": momento,
                "num_cp_identificados": s["cp_identificados"], "num_cp_disenados": s["cp_disenados"],
                "por_avance_cp": s["avance_cp"], "num_hallazgos_abiertos": s["hallazgos_abiertos"],
                "num_hallazgos_total": s["hallazgos_total"],
                "ref_tareas": json_o_none(s["tareas_json"], self.r, f"estatus_semanal {s['id']} tareas"),
                "ref_casos": json_o_none(s["casos_json"], self.r, f"estatus_semanal {s['id']} casos"),
                "des_nota": s["nota"]})
            self.r.cargadas["estatus_semanal"] += 1

    def respaldos(self):
        for r in self.filas("respaldos"):
            pid = self.padre_proyecto("respaldos", r["proyecto_id"])
            if pid is None:
                continue
            if r["tipo"] not in ("estatus", "tfs"):
                self.r.omitir("respaldos", f"tipo sin catalogo ({r['tipo']})")
                continue
            datos = json_o_none(r["datos"], self.r, f"respaldo {r['id']}") or "{}"
            nuevo = self.alta("sicet_respaldo", {"id_proyecto": pid,
                                                "id_tipo_respaldo": self.id_cat("tipo_respaldo", r["tipo"]),
                                                "ref_datos": datos})
            self.respaldo[r["id"]] = nuevo
            self.r.cargadas["respaldos"] += 1
            carpeta = os.path.join(self.a.adjuntos or "", "respaldos", str(r["id"]))
            if self.a.adjuntos and os.path.isdir(carpeta):
                for nombre in sorted(os.listdir(carpeta)):
                    self.archivo(pid, "respaldo_tfs", os.path.join(carpeta, nombre), id_respaldo=nuevo)

    def evaluaciones(self):
        for v in self.filas("evaluaciones"):
            cuenta = self.cuenta_de_login.get((v["cuenta"] or "").strip().lower())
            if cuenta is None:
                if not self.migrar_huerfano():
                    self.r.omitir("evaluaciones", "cuenta inexistente (H-10)")
                    continue
                cuenta = self.cuenta_migracion()
            if v["opinion"] not in ("util", "mejorar", "descartar"):
                self.r.omitir("evaluaciones", "opinion sin catalogo")
                continue
            self.alta("sicet_evaluacion", {"id_cuenta": cuenta, "cve_pantalla": (v["pantalla"] or "")[:60],
                                          "id_opinion": self.id_cat("opinion", v["opinion"]),
                                          "des_comentario": (v["comentario"] or "")[:1000] or None})
            self.r.cargadas["evaluaciones"] += 1

    def frases(self):
        for f in self.filas("frases"):
            if f["tipo"] not in ("tarea", "observacion", "nota") or not (f["texto"] or "").strip():
                self.r.omitir("frases", "tipo sin catalogo o texto vacio")
                continue
            fila = self.q("INSERT INTO {e}.sicet_frase (id_tipo_frase, des_frase, num_orden, cve_usuario_alta) "
                          "VALUES (%s, %s, %s, %s) ON CONFLICT (id_tipo_frase, des_frase) WHERE stp_baja IS NULL "
                          "DO NOTHING RETURNING 1",
                          self.id_cat("tipo_frase", f["tipo"]), f["texto"].strip()[:1000], f["orden"], QUIEN)
            if fila:
                self.r.cargadas["frases"] += 1
            else:
                self.r.omitir("frases", "ya existia (otra PC)")

    def agenda(self):
        for g in self.filas("agenda"):
            correo = (g["correo"] or "").strip().lower()
            fila = self.q("INSERT INTO {e}.sicet_contacto (nom_contacto, ref_correo, nom_puesto, cve_usuario_alta) "
                          "VALUES (%s, %s, %s, %s) ON CONFLICT (ref_correo) WHERE stp_baja IS NULL DO NOTHING "
                          "RETURNING 1", g["nombre"], correo, g["puesto"], QUIEN)
            if fila:
                self.r.cargadas["agenda"] += 1
            else:
                self.r.omitir("agenda", "correo ya existia (otra PC)")

    def integrantes(self):
        for i in self.filas("integrantes"):
            pid = self.padre_proyecto("integrantes", i["proyecto_id"])
            if pid is None:
                continue
            self.alta("sicet_integrante", {"id_proyecto": pid, "nom_integrante": i["nombre"],
                                          "ref_correo": (i["correo"] or "").strip().lower(),
                                          "ind_lider": bool(i["lider"]), "ind_copia": bool(i["copia"])})
            self.r.cargadas["integrantes"] += 1

    def restablecimientos(self):
        for _ in self.filas("restablecimientos"):
            self.r.omitir("restablecimientos", "no aplica: login institucional, sin contrasenas propias")
        if self.r.leidas["cuentas"]:
            self.r.omitir("cuentas.hash", "no se carga: login institucional")

    def todo(self):
        for paso in (self.config, self.cuentas, self.proyectos, self.tareas, self.casos, self.historial,
                     self.tfs_items, self.estatus_semanal, self.respaldos, self.evaluaciones, self.frases,
                     self.agenda, self.integrantes, self.restablecimientos):
            paso()

    def copiar_archivos(self):
        for origen, destino, huella in self.archivos:
            os.makedirs(os.path.dirname(destino), exist_ok=True)
            temporal = destino + ".parcial"
            shutil.copy2(origen, temporal)
            if sha256(temporal) != huella:
                fallar(f"la copia de {origen} no coincide con su SHA-256; se detiene antes del commit")
            os.replace(temporal, destino)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--sqlite", required=True, help="COPIA de estatus.db (se abre en solo lectura)")
    ap.add_argument("--esquema", required=True, help="esquema de SICE asignado por el DBA")
    ap.add_argument("--ambiente", required=True, choices=["DS", "QA", "PR"])
    ap.add_argument("--huerfanos", required=True, choices=["omitir", "cuenta-migracion"],
                    help="H-10: lo decide una persona; no hay valor por omision")
    ap.add_argument("--adjuntos", help="carpeta adjuntos de esa PC (copia)")
    ap.add_argument("--nfs-ruta", help="carpeta base del NFS (NFS_RUTA); obligatoria si hay --adjuntos y --ejecutar")
    ap.add_argument("--mapa-cuentas", help="CSV usuario_4_13,usuario_red del Directorio Activo")
    ap.add_argument("--ejecutar", action="store_true", help="sin esto es simulacion: rollback y no copia archivos")
    a = ap.parse_args(argv)

    faltan = [v for v in VARIABLES_PG if not os.environ.get(v)]
    if faltan:
        fallar("faltan las variables de conexion " + ", ".join(faltan) +
               " (la contrasena va en PGPASSWORD o en ~/.pgpass; nunca en este programa)")
    if not re.fullmatch(r"[a-z_][a-z0-9_]{0,62}", a.esquema):
        fallar("esquema invalido")
    if a.ejecutar and a.adjuntos and not a.nfs_ruta:
        fallar("con --adjuntos y --ejecutar hace falta --nfs-ruta")
    if not os.path.isfile(a.sqlite):
        fallar(f"no existe {a.sqlite}")

    import psycopg  # solo hace falta al conectar

    lite = sqlite3.connect(f"file:{a.sqlite}?mode=ro", uri=True)
    lite.row_factory = sqlite3.Row
    reporte = Reporte()
    with psycopg.connect() as pg:  # una transaccion; con error hace rollback solo
        carga = Carga(pg, lite, a, reporte)
        carga.todo()
        if a.ejecutar:
            carga.copiar_archivos()
            pg.commit()
        else:
            pg.rollback()
    reporte.imprimir(a.ejecutar)
    return 0


if __name__ == "__main__":
    sys.exit(main())
