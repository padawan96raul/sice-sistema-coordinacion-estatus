"""
Demostración del sistema con datos ficticios.

Se ejecuta en una instancia aparte (puerto 5001, carpeta demo/): base de datos, adjuntos,
correos generados y carpeta del equipo propios. Nunca envía correos (modo prueba forzado)
ni consulta TFS. Sirve para recorrer toda la funcionalidad con la guía y evaluar cada pantalla.
"""
import json
import os
import secrets
import random
import shutil
from datetime import datetime, timedelta

USUARIOS_DEMO = {
    "demo.jefe": ("Laura Martínez (demo)", "jefe", "laura.martinez.demo@ejemplo.mx"),
    "demo.operativo": ("Raúl Ávalos (demo)", "operativo", "usuario.ejemplo.demo@ejemplo.mx"),
}
CLAVE_DEMO = os.environ.get("ESTATUS_CLAVE_DEMO") or ("Demo" + str(secrets.randbelow(9000) + 1000))  # se genera al arrancar; se muestra en la pantalla de acceso de la demo
VERSION_DATOS = "4.12-imss"  # al cambiar, la demostración se vuelve a crear con los datos nuevos
INSTITUCION = "IMSS · Coordinación de Calidad de Software (QA) — demostración"

TFS = "http://tfs.ejemplo.local:8080/tfs/PM"

# Equipo de QA (datos ficticios). La primera persona es la cuenta «demo.operativo».
OPERATIVOS = [
    {"usuario": "demo.operativo", "nombre": "Raúl Ávalos (demo)", "correo": "usuario.ejemplo.demo@ejemplo.mx"},
    {"usuario": "demo.ana", "nombre": "Ana López (demo)", "correo": "ana.lopez.demo@ejemplo.mx"},
    {"usuario": "demo.mario", "nombre": "Mario Ruiz (demo)", "correo": "mario.ruiz.demo@ejemplo.mx", "dias_sin_publicar": 3},
    {"usuario": "demo.carmen", "nombre": "Carmen Vega (demo)", "correo": "carmen.vega.demo@ejemplo.mx"},
    {"usuario": "demo.jorge", "nombre": "Jorge Salas (demo)", "correo": "jorge.salas.demo@ejemplo.mx"},
]

# escenario: "ok" | "sin_cambios" (el último correo salió igual que el anterior)
#            "por_actualizar" (envío mañana y sin cambios) | "error" (último envío con error)
PROYECTOS = [
    {
        "operativo": 0, "equipo": [1], "nombre": "Receta Colectiva", "sprint": "Sprint 4", "analisis": 100, "identificados": 96,
        "destinatario": "Ing. Sofía Ramírez", "para": "sofia.ramirez.demo@ejemplo.mx", "dias": "3", "hora": "18:00",
        "escenario": "ok",
        "tareas": [("Asistencia a Dailys toda la semana", "Concluido", "{dias_daily}\nHorario de {horario}", 1),
                   ("Diseño de casos de prueba de surtido colectivo", "Concluido", "", 0),
                   ("Ejecución de pruebas funcionales Sprint 4", "En proceso", "Avance conforme a lo planeado", 0),
                   ("Validación de correcciones de hallazgos", "Pendiente", "En espera de despliegue en QA", 0)],
        "ejecucion": [("HU001 Solicitud de receta colectiva", 28, 24, 2, "Fallidos: CP007, CP012"),
                      ("HU002 Autorización por jefe de servicio", 22, 22, 0, ""),
                      ("HU003 Surtido en farmacia hospitalaria", 26, 15, 3, "Pendientes por ambiente"),
                      ("HU004 Reporte de consumo por servicio", 14, 6, 0, "")],
        "hallazgos": [("No permite capturar más de 20 claves en la receta", "Active", "Equipo Desarrollo 1", "1 - Crítica"),
                      ("El folio de la receta se duplica al reimprimir", "Active", "Equipo Desarrollo 2", "2 - Alta"),
                      ("Validación de existencias no considera lotes caducos", "New", "", "2 - Alta"),
                      ("Etiqueta «Servicio» truncada en el reporte", "Resolved", "Equipo Desarrollo 1", "3 - Media"),
                      ("Error al autorizar sin firma electrónica", "Closed", "Equipo Desarrollo 2", "1 - Crítica"),
                      ("Ortografía en mensaje de confirmación", "Closed", "Equipo Desarrollo 1", "4 - Baja")],
        "hus": [("HU001 Solicitud de receta colectiva", "Closed"), ("HU002 Autorización por jefe de servicio", "Closed"),
                ("HU003 Surtido en farmacia hospitalaria", "Active"), ("HU004 Reporte de consumo por servicio", "New")],
    },
    {
        "operativo": 0, "equipo": [3], "nombre": "EDI Integración", "sprint": "Ciclo 2", "analisis": 100, "identificados": 60,
        "destinatario": "Lic. Jorge Pérez", "para": "jorge.perez.demo@ejemplo.mx", "dias": "3", "hora": "17:30",
        "escenario": "ok",
        "tareas": [("Asistencia a Dailys toda la semana", "Concluido", "{dias_daily}\nHorario de {horario}", 1),
                   ("Pruebas de integración con proveedores (órdenes de reposición)", "En proceso", ""),
                   ("Pruebas de carga de archivos EDI 850/856", "Bloqueado", "Sin ambiente de proveedor disponible")],
        "ejecucion": [("Envío de orden de reposición (850)", 24, 20, 1, ""),
                      ("Aviso de embarque (856)", 18, 6, 1, "No se cuenta con ambiente del proveedor"),
                      ("Conciliación de recepción", 12, 12, 0, "")],
        "hallazgos": [("El archivo 856 rechaza claves con guion", "Active", "Equipo Integración", "2 - Alta"),
                      ("Bitácora no registra el reintento automático", "Active", "Equipo Integración", "3 - Media"),
                      ("Error de codificación en razón social con Ñ", "Closed", "Equipo Integración", "1 - Crítica")],
        "hus": [],
    },
    {
        "operativo": 1, "equipo": [0], "nombre": "MOCE", "sprint": "Sprint 7", "analisis": 100, "identificados": 70,
        "destinatario": "Mtra. Elena Ríos", "para": "elena.rios.demo@ejemplo.mx", "dias": "3", "hora": "18:00",
        "escenario": "sin_cambios",
        "tareas": [("Asistencia a Dailys toda la semana", "Concluido", "{dias_daily}\nHorario de {horario}", 1),
                   ("Diseño de casos de prueba del módulo de validación", "En proceso", ""),
                   ("Ejecución de regresión Sprint 7", "Pendiente", "Inicia al liberar el Sprint")],
        "ejecucion": [("Captura de solicitudes", 30, 21, 1, ""), ("Validación de solicitudes", 20, 4, 0, ""),
                      ("Reportes", 12, 0, 0, "Pendiente de liberación")],
        "hallazgos": [("Filtro por fecha no incluye el día final", "Active", "Equipo Desarrollo 3", "3 - Media"),
                      ("Exportación a Excel sin encabezados", "New", "", "3 - Media"),
                      ("Sesión expira durante la captura", "Active", "Equipo Desarrollo 3", "2 - Alta")],
        "hus": [("HU010 Captura de solicitudes", "Closed"), ("HU011 Validación", "Active"), ("HU012 Reportes", "New")],
    },
    {
        "operativo": 2, "equipo": [4], "nombre": "PHEDS", "sprint": "Ciclo 1", "analisis": 100, "identificados": 48,
        "destinatario": "Dr. Martín Solís", "para": "martin.solis.demo@ejemplo.mx", "dias": "+1", "hora": "18:00",
        "escenario": "por_actualizar",
        "tareas": [("Asistencia a Dailys toda la semana", "Concluido", "{dias_daily}\nHorario de {horario}", 1),
                   ("Ejecución de casos del Ciclo 1", "En proceso", ""),
                   ("Reporte de hallazgos en TFS", "En proceso", "")],
        "ejecucion": [("HU001 Registro de atención", 16, 12, 2, ""), ("HU002 Consulta de historial", 14, 10, 0, ""),
                      ("HU003 Indicadores", 10, 3, 0, "")],
        "hallazgos": [("No guarda la atención si falta el CURP", "Active", "Equipo Desarrollo 4", "1 - Crítica"),
                      ("El historial no ordena por fecha", "Resolved", "Equipo Desarrollo 4", "3 - Media")],
        "hus": [("HU001 Registro de atención", "Active"), ("HU002 Consulta de historial", "Active")],
    },
    {
        "operativo": 3, "equipo": [4], "nombre": "EDI", "sprint": "Sprint 3", "analisis": 90, "identificados": 40,
        "destinatario": "Ing. Paola Núñez", "para": "paola.nunez.demo@ejemplo.mx", "dias": "4", "hora": "12:00",
        "escenario": "error",
        "tareas": [("Asistencia a Dailys toda la semana", "Concluido", "{dias_daily}\nHorario de {horario}", 1),
                   ("Análisis de layout de facturas", "Concluido", ""),
                   ("Diseño de casos de prueba de facturación", "En proceso", "")],
        "ejecucion": [("Recepción de facturas (810)", 22, 8, 1, ""), ("Validación de layout", 12, 0, 0, "")],
        "hallazgos": [("El validador acepta RFC con longitud incorrecta", "New", "", "2 - Alta")],
        "hus": [],
    },
    {
        "operativo": 4, "equipo": [2], "nombre": "SIAP", "sprint": "Sprint 9", "analisis": 100, "identificados": 84,
        "destinatario": "Lic. Ricardo Ortega", "para": "ricardo.ortega.demo@ejemplo.mx", "dias": "4", "hora": "18:00",
        "escenario": "ok",
        "tareas": [("Asistencia a Dailys toda la semana", "Concluido", "{dias_daily}\nHorario de {horario}", 1),
                   ("Pruebas de cálculo de nómina quincenal", "Concluido", ""),
                   ("Pruebas de incidencias de personal", "En proceso", ""),
                   ("Pruebas de movimientos (altas y bajas)", "En proceso", "")],
        "ejecucion": [("Cálculo de nómina", 34, 33, 1, ""), ("Incidencias de personal", 26, 20, 2, ""),
                      ("Movimientos de personal", 24, 18, 0, "")],
        "hallazgos": [("Descuento por incidencia se aplica dos veces", "Active", "Equipo Nómina", "1 - Crítica"),
                      ("Constancia sin el número de plaza", "Closed", "Equipo Nómina", "3 - Media"),
                      ("Baja retroactiva no recalcula la quincena", "Active", "Equipo Nómina", "2 - Alta"),
                      ("Catálogo de puestos sin búsqueda", "Closed", "Equipo Nómina", "4 - Baja")],
        "hus": [("HU020 Cálculo de nómina", "Closed"), ("HU021 Incidencias", "Active"), ("HU022 Movimientos", "Active")],
    },
]


def preparado(A):
    con = A.conectar()
    try:
        fila = con.execute("SELECT valor FROM config WHERE clave='demo_version'").fetchone()
        return bool(fila and fila["valor"] == VERSION_DATOS)
    finally:
        con.close()


def preparar(A, reiniciar=False):
    """Crea los datos de demostración (una sola vez, o de nuevo si reiniciar=True)."""
    if not A.DEMO:
        raise RuntimeError("Los datos de demostración solo se crean en la instancia de demostración.")
    if preparado(A) and not reiniciar:
        return
    for sub in ("adjuntos", "salida", "equipo"):
        shutil.rmtree(os.path.join(A.DIR_DATOS, sub), ignore_errors=True)
    os.makedirs(A.ADJUNTOS, exist_ok=True)
    carpeta = os.path.join(A.DIR_DATOS, "equipo")
    os.makedirs(carpeta, exist_ok=True)
    rnd = random.Random(7)
    ahora = datetime.now()

    con = A.conectar()
    for t in ("historial", "estatus_semanal", "tfs_items", "casos", "tareas", "proyectos", "usuarios", "cuentas",
              "evaluaciones", "integrantes", "agenda"):
        try:
            con.execute(f"DELETE FROM {t}")
        except Exception:  # noqa: BLE001 — tabla inexistente en versiones previas
            pass
    try:  # los ids vuelven a empezar en 1 (el recorrido de la demostración usa el proyecto 1)
        con.execute("DELETE FROM sqlite_sequence")
    except Exception:  # noqa: BLE001
        pass
    A.crear_cuenta(con, "demo.jefe", USUARIOS_DEMO["demo.jefe"][0], USUARIOS_DEMO["demo.jefe"][2], "jefe", CLAVE_DEMO)
    for k, v in {"modo_prueba": "1", "equipo_carpeta": carpeta, "tfs_url": TFS, "tfs_sync_minutos": "0",
                 "outlook_modo": "enviar", "copia_jefe": USUARIOS_DEMO["demo.jefe"][2],
                 "resumen_activo": "1", "resumen_para": "", "resumen_dias": "4", "resumen_hora": "19:00"}.items():
        con.execute("INSERT OR REPLACE INTO config(clave, valor) VALUES (?,?)", (k, v))
    uids = []
    for o in OPERATIVOS:
        A.crear_cuenta(con, o["usuario"], o["nombre"], o["correo"], "operativo", CLAVE_DEMO)
        firma = f"{o['nombre'].replace(' (demo)', '')}\nAnalista de Pruebas QA\n{INSTITUCION}"
        cur = con.execute("INSERT INTO usuarios(nombre, correo, firma) VALUES (?,?,?)", (o["nombre"], o["correo"], firma))
        uids.append(cur.lastrowid)
        con.execute("UPDATE cuentas SET usuario_id=? WHERE usuario=?", (cur.lastrowid, o["usuario"]))
    manana = str((ahora + timedelta(days=1)).weekday())
    tfs_id = 4100
    for n, d in enumerate(PROYECTOS):
        clave_tfs = d["nombre"].split()[0]
        filas = [{"nombre": a, "total": b, "exitosos": c, "fallidos": e, "pendientes": "", "obs": o}
                 for a, b, c, e, o in d["ejecucion"]]
        avance = {
            "titulo": f"{d['nombre']} ({d['sprint']})",
            "ejecucion": {"mostrar": True, "modo_total": "promedio", "filas": filas,
                          "identificados": str(d["identificados"])},
            "resumen": {"mostrar": True, "titulo": A.TITULO_RESUMEN_DEFAULT,
                        "actividades": [
                            {"nombre": "Análisis de Prototipo/HU/CU/Requerimiento", "avance": d["analisis"], "peso": 10,
                             "fuente": "manual"},
                            {"nombre": "Diseño de casos de prueba", "avance": 0, "peso": 30, "fuente": "diseno"},
                            {"nombre": "Ejecución de pruebas", "avance": 0, "peso": 60, "fuente": "ejecucion"}]},
            "enlaces": {"mostrar": True, "recordatorio": A.RECORDATORIO_DEFAULT,
                        "lista": [{"texto": A.ENLACES_DEFAULT[0], "url": f"{TFS}/{clave_tfs}/_dashboards"},
                                  {"texto": A.ENLACE_SHAREPOINT_TEXTO,
                                   "url": f"https://sharepoint.ejemplo.mx/sites/QA/{clave_tfs}"}]},
            "diseno_auto_v48": True,
        }
        # el envío de «esta semana» ocurre hoy: el día de envío de la demostración es el día de hoy
        dias = manana if d["dias"] == "+1" else str(ahora.weekday())
        cur = con.execute(
            "INSERT INTO proyectos(usuario_id, nombre, destinatario_nombre, para, cc, asunto, saludo, intro, horario, "
            "dias_daily, titulo_cp, nota, cierre, dias_envio, hora_envio, activo, tfs_sync_antes, incluir_hallazgos, "
            "tfs_enlace, tfs_dashboards, sprint_actual, avance_json, tfs_ultima_sync, tfs_casos_agrupar, "
            "tfs_estados_disenado) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
            (uids[d["operativo"]], d["nombre"], d["destinatario"], d["para"], "", A.ASUNTO_DEFAULT, "auto",
             A.INTRO_DEFAULT, "10:00 AM - 10:30 AM", "0,1,2,3,4", A.TITULO_CP_DEFAULT,
             "Las pruebas de este ciclo se realizan en el ambiente de QA.", A.CIERRE_DEFAULT, dias, d["hora"],
             1, 1, 1, f"{TFS}/{clave_tfs}",
             f"Sprint actual | {TFS}/{clave_tfs}/_dashboards?activeDashboardId=demo",
             d["sprint"], json.dumps(avance, ensure_ascii=False), ahora.strftime("%Y-%m-%d %H:%M"), "area",
             A.ESTADOS_DISENADO_DEFAULT))
        pid = cur.lastrowid
        d["pid"] = pid
        lider = OPERATIVOS[d["operativo"]]
        con.execute("INSERT INTO integrantes(proyecto_id, nombre, correo, lider, copia) VALUES (?,?,?,1,0)",
                    (pid, lider["nombre"], lider["correo"]))
        for k in d.get("equipo", []):
            o = OPERATIVOS[k]
            con.execute("INSERT INTO integrantes(proyecto_id, nombre, correo, lider, copia) VALUES (?,?,?,0,1)",
                        (pid, o["nombre"], o["correo"]))
        for i, t in enumerate(d["tareas"]):
            desc, est, obs = t[:3]
            rec = t[3] if len(t) > 3 else 0
            con.execute("INSERT INTO tareas(proyecto_id, orden, descripcion, estado, observaciones, origen, recurrente) "
                        "VALUES (?,?,?,?,?,'manual',?)", (pid, i, desc, est, obs, rec))
        iteracion = f"{d['nombre']}\\Release 1\\{d['sprint']}"
        for titulo, estado, asignado, crit in d["hallazgos"]:
            tfs_id += 1
            creado = (ahora - timedelta(days=rnd.randint(2, 40))).strftime("%Y-%m-%d")
            con.execute("INSERT INTO tfs_items(proyecto_id, tipo, tfs_id, titulo, tipo_wi, estado, asignado, severidad, "
                        "area, etiquetas, creado, url, iteracion) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)",
                        (pid, "hallazgo", tfs_id, titulo, "Issue", estado, asignado, crit, d["nombre"], "Funcionalidad",
                         creado, f"{TFS}/_workitems/edit/{tfs_id}", iteracion))
        for titulo, estado in d["hus"]:
            tfs_id += 1
            con.execute("INSERT INTO tfs_items(proyecto_id, tipo, tfs_id, titulo, tipo_wi, estado, iteracion) "
                        "VALUES (?,?,?,?,?,?,?)", (pid, "hu", tfs_id, titulo, "Product Backlog Item", estado, iteracion))
        total_cp = sum(f[1] for f in d["ejecucion"])
        for w in range(6, 0, -1):
            lunes = A.lunes_de((ahora - timedelta(weeks=w)).date())
            dis = round(total_cp * (0.35 + 0.1 * (6 - w)))
            con.execute("INSERT INTO estatus_semanal(proyecto_id, semana, fecha, cp_identificados, cp_disenados, "
                        "avance_cp, hallazgos_abiertos, hallazgos_total, tareas_json, casos_json, nota) "
                        "VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                        (pid, lunes.isoformat(), lunes.isoformat() + " 18:00", d["identificados"], min(dis, total_cp),
                         A.porcentaje(min(dis, total_cp), d["identificados"]), max(1, 6 - w), len(d["hallazgos"]),
                         "[]", "[]", ""))
        ejemplo = os.path.join(A.BASE, "static", "ejemplos", f"dashboard_{A.equipo.slug(d['nombre'])}.png")
        if not os.path.exists(ejemplo):
            ejemplo = os.path.join(A.BASE, "static", "ejemplos", f"dashboard_{n % 3 + 1}.png")
        if os.path.exists(ejemplo):
            shutil.copy2(ejemplo, A.ruta_dashboard(pid, 0))
    A.sincronizar_agenda(con)
    con.execute("INSERT OR IGNORE INTO agenda(nombre, correo, puesto, creado) VALUES (?,?,?,?)",
                ("Ing. Sofía Ramírez (demo)", "sofia.ramirez.demo@ejemplo.mx", "Líder de proyecto (PM)",
                 ahora.strftime("%Y-%m-%d %H:%M")))
    con.execute("INSERT OR REPLACE INTO config(clave, valor) VALUES ('demo_preparado', ?)",
                (ahora.strftime("%Y-%m-%d %H:%M"),))
    con.execute("INSERT OR REPLACE INTO config(clave, valor) VALUES ('demo_version', ?)", (VERSION_DATOS,))
    con.commit()
    con.close()

    # Historial: 3 envíos por proyecto (hace 2 semanas, la semana pasada y esta semana). Entre envíos el
    # operativo actualiza la nota; en «sin_cambios» el último correo sale igual al anterior.
    for i, d in enumerate(PROYECTOS):
        for semanas_atras in (2, 1, 0):
            if d["escenario"] == "por_actualizar" and semanas_atras == 0:
                continue  # su envío es mañana y aún no lo actualiza
            if not (d["escenario"] == "sin_cambios" and semanas_atras == 0):
                con = A.conectar()
                corte = A.lunes_de((ahora - timedelta(weeks=semanas_atras)).date())
                con.execute("UPDATE proyectos SET nota=? WHERE id=?",
                            (f"Las pruebas de este ciclo se realizan en el ambiente de QA. Corte de la semana del "
                             f"{corte.day} de {A.MESES[corte.month - 1]}.", d["pid"]))
                con.commit()
                con.close()
            momento = ahora - timedelta(weeks=semanas_atras, hours=i + 1)
            A.enviar_estatus(d["pid"], origen="programado" if semanas_atras else "manual", momento=momento)
    con = A.conectar()
    con.execute("UPDATE historial SET estado='enviado', detalle='Demostración: correo generado, no se envió.'")
    ultimo_err = next(d["pid"] for d in PROYECTOS if d["escenario"] == "error")
    con.execute("UPDATE historial SET estado='error', detalle='Demostración: Outlook no respondió (ejemplo).' "
                "WHERE id=(SELECT MAX(id) FROM historial WHERE proyecto_id=?)", (ultimo_err,))
    con.commit()
    con.close()
    err = next(d for d in PROYECTOS if d["escenario"] == "error")
    for o in OPERATIVOS:
        dest = os.path.join(carpeta, o["correo"].split("@")[0], "correos")
        if os.path.isdir(dest):
            nuevos = sorted(f for f in os.listdir(dest) if "__modo_prueba" in f)
            for f in nuevos:
                os.replace(os.path.join(dest, f), os.path.join(dest, f.replace("__modo_prueba", "__enviado")))
            # el envío con error no deja copia del correo (como en el sistema real)
            del_err = [f for f in sorted(os.listdir(dest)) if f"__{A.equipo.slug(err['nombre'])}__" in f]
            if del_err and OPERATIVOS[err["operativo"]] is o:
                os.remove(os.path.join(dest, del_err[-1]))
    A.publicar_equipo("demo", forzar=True)
    # Un operativo lleva varios días sin publicar (para ver el aviso «sin publicar» del jefe)
    for o in OPERATIVOS:
        if o.get("dias_sin_publicar"):
            ruta = os.path.join(carpeta, o["correo"].split("@")[0], "estado.json")
            if os.path.exists(ruta):
                with open(ruta, encoding="utf-8") as fh:
                    e = json.load(fh)
                e["generado"] = (ahora - timedelta(days=o["dias_sin_publicar"], hours=1)).strftime("%Y-%m-%d %H:%M")
                with open(ruta, "w", encoding="utf-8") as fh:
                    json.dump(e, fh, ensure_ascii=False, indent=1)
