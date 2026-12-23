"""v4.0: pantallas por rol, estatus con análisis/diseño, copia al jefe, explorador del jefe, dashboards y resumen automático."""
import os, sys, tempfile, re, json
import secrets as _secrets
_SAL = str(_secrets.randbelow(9000) + 1000)  # contraseñas de prueba generadas al correr; no hay claves fijas
os.environ["ESTATUS_DB"] = os.path.join(tempfile.mkdtemp(), "e.db")
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import app as A, outlook
A.app.testing = True
A.ADJUNTOS = os.path.join(tempfile.mkdtemp(), "adj"); A.SALIDA = os.path.join(tempfile.mkdtemp(), "sal")
A.time.sleep = lambda s: None
def tok(c, u="/login"):
    return re.search(r'csrf-token" content="([^"]+)', c.get(u).get_data(as_text=True)).group(1)
def entrar(usuario, clave):
    c = A.app.test_client(); c.post("/login", data={"_csrf": tok(c), "usuario": usuario, "clave": clave}); return c
con = A.conectar()
A.crear_cuenta(con, "jefa", "Laura Jefa", "laura@ejemplo.mx", "jefe", ("Jefa"+_SAL+"x"))
A.crear_cuenta(con, "ana", "Ana Operativa", "ana@ejemplo.mx", "operativo", ("Ana"+_SAL+"xx"))
A.crear_cuenta(con, "luis", "Luis Operativo", "luis@ejemplo.mx", "operativo", ("Luis"+_SAL+"x"))
con.commit(); con.close()
ana, luis, jefa = entrar("ana", ("Ana"+_SAL+"xx")), entrar("luis", ("Luis"+_SAL+"x")), entrar("jefa", ("Jefa"+_SAL+"x"))
# --- operativo: menú propio y remitente creado solo
h = ana.get("/mis-proyectos").get_data(as_text=True)
assert "Mis proyectos" in h and "Aún no tienes proyectos" in h and ">Equipo<" not in h and ">Cuentas<" not in h and ">Frases<" not in h
con = A.conectar(); r = con.execute("select usuario_id from cuentas where usuario='ana'").fetchone()[0]
u = con.execute("select * from usuarios where id=?", (r,)).fetchone(); con.close()
assert u["correo"] == "ana@ejemplo.mx"
t = tok(ana, "/proyectos/nuevo")
r = ana.post("/proyectos/nuevo", data={"_csrf": t, "nombre": "Citas", "para": "pm@ejemplo.mx", "dias_envio": "0",
                                       "hora_envio": "23:59", "activo": "1", "incluir_hallazgos": "1"})
assert r.location.endswith("/proyectos/1/avance")
h = ana.get("/proyectos/1/avance").get_data(as_text=True)
assert "Avance del estatus" in h and "in-analisis" in h and "Actividades de la semana" in h and "tabs-proy" in h
r = ana.post("/proyectos/1/avance", data={"_csrf": t, "t_presente": "1", "c_presente": "1", "titulo": "Agendar (Sprint 2)",
    "t_desc": ["Diseño de CP"], "t_estado": ["Concluido"], "t_obs": [""], "t_origen": ["manual"], "t_tfsid": [""], "t_rec": ["0"],
    "c_nombre": ["Agenda"], "c_ident": ["20"], "c_dis": ["15"], "c_origen": ["manual"],
    "a_nombre": ["Análisis de HU", "Diseño de casos de prueba", "Ejecución de pruebas"], "a_avance": ["100", "75", "0"],
    "a_peso": ["10", "30", "60"], "a_fuente": ["manual", "manual", "ejecucion"], "a_mostrar": "1", "e_mostrar": "1",
    "e_nombre": ["Agenda"], "e_total": ["10"], "e_exitosos": ["8"], "e_fallidos": ["0"], "e_pendientes": [""], "e_obs": [""],
    "nota": "Nota de la semana"})
assert r.status_code == 302
con = A.conectar(); p = con.execute("select * from proyectos where id=1").fetchone()
e = A.estatus_resumen(p, A.metricas(con, 1)); con.close()
assert (e["analisis"], e["diseno"], e["ejecucion"], e["total"]) == (100, 75, 80, 80.5), e
h = ana.get("/mis-proyectos").get_data(as_text=True); assert "Citas" in h and "75%" in h and "80.5%" in h
# Ajustes no borra tareas ni nota
t = tok(ana, "/proyectos/1/editar")
ana.post("/proyectos/1/editar", data={"_csrf": t, "nombre": "Citas", "para": "pm@ejemplo.mx", "dias_envio": "0", "hora_envio": "23:59", "activo": "1"})
con = A.conectar(); assert con.execute("select count(*) from tareas").fetchone()[0] == 1 and con.execute("select nota from proyectos").fetchone()[0] == "Nota de la semana"; con.close()
# el correo lleva análisis/diseño y copia al jefe
t = tok(ana, "/configuracion")
ana.post("/configuracion", data={"_csrf": t, "_seccion": "copia_jefe", "copia_jefe": "Laura <laura@ejemplo.mx>"})
with A.app.test_request_context():
    con = A.conectar(); d = A.datos_correo(con, 1); con.close(); d["html"] = __import__("html").unescape(d["html"])
assert any("laura@ejemplo.mx" in x for x in d["cc"]) and "Análisis de HU" in d["html"] and "80.50" in d["html"]
# --- aislamiento entre operativos y entre roles
assert luis.get("/proyectos/1/avance").status_code == 403 and luis.post("/proyectos/1/enviar", data={"_csrf": tok(luis, "/mis-proyectos")}).status_code == 403
assert "Citas" not in luis.get("/mis-proyectos").get_data(as_text=True)
assert ana.get("/equipo").status_code == 403 and ana.get("/equipo/dashboard").status_code == 403
assert jefa.get("/mis-proyectos").location.endswith("/equipo") and jefa.get("/proyectos/1/avance").location.endswith("/equipo")
h = jefa.get("/equipo").get_data(as_text=True)
assert ">Equipo<" in h and ">Dashboard<" in h and ">Correos<" in h and "Mis proyectos" not in h and "Conecta la carpeta" in h
# --- publicación y vistas del jefe
carpeta = tempfile.mkdtemp()
con = A.conectar(); con.execute("insert or replace into config(clave,valor) values ('equipo_carpeta',?)", (carpeta,))
con.execute("insert into tfs_items(proyecto_id,tipo,tfs_id,titulo,estado,asignado,severidad,area,creado) values (1,'hallazgo',7,'Falla X','Active','Pedro','1 - Crítica','Agenda','2026-11-10')")
con.execute("insert into tfs_items(proyecto_id,tipo,tfs_id,titulo,estado,asignado,severidad,area,creado) values (1,'hallazgo',8,'Falla Y','Closed','Pedro','2 - Alta','Agenda','2026-12-01')")
con.execute("insert into tfs_items(proyecto_id,tipo,tfs_id,titulo,estado) values (1,'hu',9,'HU-1','Closed')")
con.commit(); con.close()
ok, txt = A.enviar_estatus(1); assert ok, txt
ok, txt = A.publicar_equipo("prueba", forzar=True); assert ok, txt
est = json.load(open(os.path.join(carpeta, "ana", "estado.json"), encoding="utf-8"))
pp = est["proyectos"][0]
assert pp["estatus"]["diseno"] == 75 and pp["tareas"][0]["descripcion"] == "Diseño de CP" and len(pp["items"]) == 2 and pp["hus"][0]["titulo"] == "HU-1"
h = jefa.get("/equipo").get_data(as_text=True)
assert "Ana Operativa" in h and "Citas" in h and "80.5%" in h and 'data-clave="ana"' in h
h = jefa.get("/equipo?op=ana").get_data(as_text=True); assert 'data-sel="ana"' in h
h = jefa.get("/equipo/operativo/ana/proyecto/1").get_data(as_text=True)
assert "Diseño de CP" in h and "75%" in h and "Dashboard del proyecto (TFS)" in h and "Falla X" in h
h = jefa.get("/equipo/dashboard?p=ana:1").get_data(as_text=True)
assert "Hallazgos por criticidad" in h and "Hallazgos por módulo" in h and "Historias de usuario" in h and "Falla X" in h and "Falla Y" not in h
h = jefa.get("/equipo/dashboard").get_data(as_text=True); assert "Avance por operativo" in h and "Ana Operativa" in h and "Falla X" in h
h = jefa.get("/equipo/correos").get_data(as_text=True); assert "mailto:ana@ejemplo.mx" in h and "Resumen automático" in h
# --- resumen automático del jefe
h = jefa.get("/equipo/resumen").get_data(as_text=True); assert "Resumen de avance del equipo" in h and "Citas" in h and "80.5%" in h
r = jefa.post("/equipo/resumen/enviar", data={"_csrf": tok(jefa, "/equipo/correos")}, follow_redirects=True).get_data(as_text=True)
assert "alerta-ok" in r and "modo prueba" in r and any(f.endswith("_resumen_equipo.html") for f in os.listdir(A.SALIDA))
enviados = []
outlook.enviar = lambda **k: enviados.append(k) or {"cuenta": "laura@ejemplo.mx", "detalle": "ok"}
con = A.conectar()
for k, v in {"modo_prueba": "0", "resumen_activo": "1", "resumen_dias": "0,1,2,3,4,5,6", "resumen_hora": "00:00", "resumen_ultimo": ""}.items():
    con.execute("insert or replace into config(clave,valor) values (?,?)", (k, v))
con.commit(); con.close()
assert A.revisar_resumen_jefe() is True and enviados[0]["para"] == "laura@ejemplo.mx" and "Citas" in enviados[0]["html"]
assert A.revisar_resumen_jefe() is False and len(enviados) == 1  # una vez al día
# configuración por rol
assert "Resumen automático del equipo" in jefa.get("/configuracion").get_data(as_text=True)
h = ana.get("/configuracion").get_data(as_text=True); assert "Copia a mi jefe de área" in h and "Mis datos de envío" in h and "Resumen automático" not in h
print("V40 OK")
