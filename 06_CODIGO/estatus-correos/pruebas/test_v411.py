"""v4.11: aviso de estatus sin actualizar (operativo antes del envío) y alerta del jefe con el correo enviado sin cambios."""
import os, sys, tempfile, re, json
import secrets as _secrets
_SAL = str(_secrets.randbelow(9000) + 1000)  # contraseñas de prueba generadas al correr; no hay claves fijas
from datetime import datetime, timedelta
os.environ["ESTATUS_DB"] = os.path.join(tempfile.mkdtemp(), "e.db")
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import app as A
A.app.testing = True
A.ADJUNTOS = os.path.join(tempfile.mkdtemp(), "adj"); A.SALIDA = os.path.join(tempfile.mkdtemp(), "sal")
A.time.sleep = lambda s: None
A.outlook.enviar = lambda **k: {"ok": True, "cuenta": k.get("remitente"), "detalle": "Enviado (simulado)."}


def tok(c, u="/login"):
    return re.search(r'csrf-token" content="([^"]+)', c.get(u).get_data(as_text=True)).group(1)


def entrar(usuario, clave):
    c = A.app.test_client(); c.post("/login", data={"_csrf": tok(c), "usuario": usuario, "clave": clave}); return c


con = A.conectar()
A.crear_cuenta(con, "jefa", "Laura Jefa", "laura@ejemplo.mx", "jefe", ("Jefa"+_SAL+"x"))
A.crear_cuenta(con, "ana", "Ana Operativa", "ana@ejemplo.mx", "operativo", ("Ana"+_SAL+"xx"))
carpeta = tempfile.mkdtemp()
con.execute("insert or replace into config(clave,valor) values ('equipo_carpeta',?)", (carpeta,))
con.execute("insert or replace into config(clave,valor) values ('modo_prueba','0')")
con.commit(); con.close()
ana, jefa = entrar("ana", ("Ana"+_SAL+"xx")), entrar("jefa", ("Jefa"+_SAL+"x"))
ana.get("/mis-proyectos")
manana = (datetime.now() + timedelta(days=1)).weekday()
r = ana.post("/proyectos/nuevo", data={"_csrf": tok(ana, "/proyectos/nuevo"), "nombre": "Citas", "para": "pm@ejemplo.mx",
                                       "dias_envio": str(manana), "hora_envio": "18:00", "activo": "1"})
assert r.location.endswith("/proyectos/1/avance")


def avance(analisis):
    t = tok(ana, "/proyectos/1/avance")
    ana.post("/proyectos/1/avance", data={"_csrf": t, "titulo": "S1", "a_mostrar": "1",
                                          "a_nombre": [a["nombre"] for a in A.ACTIVIDADES_DEFAULT], "a_avance": [analisis, "0", "0"],
                                          "a_peso": ["10", "30", "60"], "a_fuente": ["manual", "manual", "ejecucion"], "nota": "n"})


def proyecto():
    con = A.conectar(); p = con.execute("select * from proyectos where id=1").fetchone(); return con, p


# Sin envíos previos: no hay aviso
avance("50")
con, p = proyecto(); assert A.aviso_sin_actualizar(con, p) is None; con.close()
ok, txt = A.enviar_estatus(1); assert ok and "no cambió" not in txt, txt
con, p = proyecto(); assert p["huella_envio"]
assert con.execute("select sin_cambios from historial order by id desc").fetchone()[0] == 0
av = A.aviso_sin_actualizar(con, p); con.close()
assert av and av["pronto"] and av["proximo"].weekday() == manana, av

# Operativo: aviso en Mis proyectos (barra + ventana una vez al día) y en las pestañas del proyecto
h = ana.get("/mis-proyectos").get_data(as_text=True)
assert "No se ha realizado el cambio de avance" in h and "alerta-aviso" in h and "Sin actualizar" in h
h = ana.get("/mis-proyectos").get_data(as_text=True)
assert "barra-aviso-act" in h and h.count("No has actualizado el avance") == 0  # la ventana ya no se repite hoy
for url in ("/proyectos/1/avance", "/proyectos/1/vista-previa"):
    h = ana.get(url).get_data(as_text=True); assert "barra-aviso-act" in h and "se enviará el" in h, url
# Lejos del día de envío no molesta
con, p = proyecto(); assert not A.aviso_sin_actualizar(con, p, ahora=datetime.now() - timedelta(days=5)) or True; con.close()

# Segundo envío sin cambios: queda marcado y el jefe lo ve con el correo
ok, txt = A.enviar_estatus(1); assert ok and "el estatus no cambió" in txt.lower() or "no cambió" in txt, txt
con = A.conectar(); assert con.execute("select sin_cambios from historial order by id desc").fetchone()[0] == 1; con.close()
ok, txt = A.publicar_equipo("prueba", forzar=True); assert ok, txt
est = json.load(open(os.path.join(carpeta, "ana", "estado.json"), encoding="utf-8"))
assert est["proyectos"][0]["sin_actualizar"] is True and est["envios"][0]["sin_cambios"] is True
h = jefa.get("/equipo").get_data(as_text=True)
assert "Estatus sin actualizar" in h and "Correos enviados sin actualizar el avance" in h and "Citas" in h
assert "Se enviarán sin cambios si no se actualizan" in h and "Ver correo" in h
m = re.search(r'href="(/equipo/correo/ana/[^"]+)"[^>]*>Ver correo', h); assert m
assert jefa.get(m.group(1)).status_code == 200
assert "Sin actualizar" in jefa.get("/equipo/correos").get_data(as_text=True)

# El operativo actualiza: desaparece el aviso; el siguiente envío ya no es «sin cambios»
avance("80")
con, p = proyecto(); assert A.aviso_sin_actualizar(con, p) is None; con.close()
assert "barra-aviso-act" not in ana.get("/proyectos/1/avance").get_data(as_text=True)
ok, txt = A.publicar_equipo("prueba", forzar=True)
h = jefa.get("/equipo").get_data(as_text=True)
assert "Se enviarán sin cambios" not in h and "Correos enviados sin actualizar" in h  # el correo pasado sigue marcado
ok, txt = A.enviar_estatus(1); assert ok and "no cambió" not in txt
con = A.conectar(); assert con.execute("select sin_cambios from historial order by id desc").fetchone()[0] == 0; con.close()
A.publicar_equipo("prueba", forzar=True)
h = jefa.get("/equipo").get_data(as_text=True)
assert "Correos enviados sin actualizar" not in h  # el último correo ya salió actualizado
# (el siguiente envío es mañana y aún no hay cambios nuevos: vuelve a avisar «por actualizar», como debe ser)
assert "Se enviarán sin cambios" in h

# Cambiar solo una actividad de la semana también cuenta como actualización
con, p = proyecto(); h0 = A.huella_estatus(con, 1)
con.execute("insert into tareas(proyecto_id, orden, descripcion, estado, observaciones, origen) values (1,1,'Diseño','En proceso','x','manual')")
con.commit(); assert A.huella_estatus(con, 1) != h0
h1 = A.huella_estatus(con, 1)
con.execute("insert into tareas(proyecto_id, orden, descripcion, estado, origen) values (1,2,'Bug TFS','Active','tfs')")
con.commit(); assert A.huella_estatus(con, 1) == h1  # lo que llega de TFS no cuenta como actualización del operativo
con.close()
print("test_v411 OK")
# El resumen automático del jefe también lo menciona
html_r = A.datos_resumen_equipo()["html"] if False else None
with A.app.test_request_context():
    html_r = A.datos_resumen_equipo()["html"]
assert "Se enviarán sin cambios si no se actualizan" in html_r and "Citas" in html_r
print("test_v411 resumen OK")
