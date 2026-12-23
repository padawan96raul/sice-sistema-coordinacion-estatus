"""v4.12: equipo del proyecto (líder que envía + integrantes en copia) tomado de una agenda."""
import os, sys, tempfile, re, json, html
import secrets as _secrets
_SAL = str(_secrets.randbelow(9000) + 1000)  # contraseñas de prueba generadas al correr; no hay claves fijas
os.environ["ESTATUS_DB"] = os.path.join(tempfile.mkdtemp(), "e.db")
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import app as A
A.app.testing = True
A.ADJUNTOS = os.path.join(tempfile.mkdtemp(), "adj"); A.SALIDA = os.path.join(tempfile.mkdtemp(), "sal")


def tok(c, u="/login"):
    return re.search(r'csrf-token" content="([^"]+)', c.get(u).get_data(as_text=True)).group(1)


def entrar(usuario, clave):
    c = A.app.test_client(); c.post("/login", data={"_csrf": tok(c), "usuario": usuario, "clave": clave}); return c


con = A.conectar()
A.crear_cuenta(con, "jefa", "Laura Jefa", "laura@ejemplo.mx", "jefe", ("Jefa"+_SAL+"x"))
A.crear_cuenta(con, "ana", "Ana López", "ana@ejemplo.mx", "operativo", ("Ana"+_SAL+"xx"))
A.crear_cuenta(con, "luis", "Luis Pérez", "luis@ejemplo.mx", "operativo", ("Luis"+_SAL+"x"))
carpeta = tempfile.mkdtemp()
con.execute("insert or replace into config(clave,valor) values ('equipo_carpeta',?)", (carpeta,))
con.execute("insert or replace into config(clave,valor) values ('copia_jefe','laura@ejemplo.mx')")
con.commit(); con.close()
ana, luis, jefa = entrar("ana", ("Ana"+_SAL+"xx")), entrar("luis", ("Luis"+_SAL+"x")), entrar("jefa", ("Jefa"+_SAL+"x"))
ana.get("/mis-proyectos"); luis.get("/mis-proyectos")  # crea sus remitentes

# La agenda se llena sola con las cuentas operativas; se agrega una persona nueva desde el formulario
h = ana.get("/proyectos/nuevo").get_data(as_text=True)
assert 'name="lider"' in h and "ana@ejemplo.mx (yo)" in h and 'value="luis@ejemplo.mx"' in h and "Agregar a la agenda" in h
t = tok(ana, "/proyectos/nuevo")
r = ana.post("/agenda/agregar", json={"nombre": "Carmen Vega", "correo": "Carmen.Vega@EJEMPLO.mx"}, headers={"X-CSRF-Token": t}).get_json()
assert r["ok"] and r["contacto"]["correo"] == "carmen.vega@ejemplo.mx"
assert not ana.post("/agenda/agregar", json={"nombre": "", "correo": "x"}, headers={"X-CSRF-Token": t}).get_json()["ok"]

# Proyecto con Ana de líder y Luis + Carmen de integrantes
r = ana.post("/proyectos/nuevo", data={"_csrf": t, "nombre": "Receta Colectiva", "para": "pm@ejemplo.mx", "cc": "extra@ejemplo.mx",
                                       "dias_envio": "3", "hora_envio": "18:00", "activo": "1", "equipo_presente": "1",
                                       "lider": "ana@ejemplo.mx", "integrante": ["luis@ejemplo.mx", "carmen.vega@ejemplo.mx", "ana@ejemplo.mx"]})
assert r.location.endswith("/proyectos/1/avance"), r.location
con = A.conectar()
ints = A.integrantes_de(con, 1)
assert [(i["correo"], i["lider"]) for i in ints][0] == ("ana@ejemplo.mx", 1) and len(ints) == 3, ints
p = con.execute("select * from proyectos where id=1").fetchone()
with A.app.test_request_context(): d = A.datos_correo(con, 1)
con.close()
cc = ", ".join(d["cc"]).lower()
assert "luis@ejemplo.mx" in cc and "carmen.vega@ejemplo.mx" in cc and "extra@ejemplo.mx" in cc and "laura@ejemplo.mx" in cc
assert "ana@ejemplo.mx" not in cc  # el líder envía, no va en copia
assert d["usuario"]["correo"] == "ana@ejemplo.mx"
h = html.unescape(ana.get("/proyectos/1/vista-previa").get_data(as_text=True))
assert "Luis Pérez <luis@ejemplo.mx>" in h and "Carmen Vega <carmen.vega@ejemplo.mx>" in h

# El formulario de edición conserva la selección
h = ana.get("/proyectos/1/editar").get_data(as_text=True)
assert re.search(r'<option value="ana@ejemplo.mx" selected>', h)
assert re.search(r'value="luis@ejemplo.mx" checked', h) and re.search(r'value="carmen.vega@ejemplo.mx" checked', h)

# Luis (integrante) ve el proyecto en sus proyectos y puede actualizar su estatus
h = luis.get("/mis-proyectos").get_data(as_text=True)
assert "Receta Colectiva" in h and "Integrante" in h and "Ana López (líder)" in h
assert luis.get("/proyectos/1/avance").status_code == 200
assert "Líder" in ana.get("/mis-proyectos").get_data(as_text=True)

# Ana da de alta un proyecto cuyo líder es Luis: el correo sale a nombre de Luis y Ana queda como integrante
t = tok(ana, "/proyectos/nuevo")
ana.post("/proyectos/nuevo", data={"_csrf": t, "nombre": "SIAP", "para": "pm2@ejemplo.mx", "dias_envio": "4", "hora_envio": "18:00",
                                   "activo": "1", "equipo_presente": "1", "lider": "luis@ejemplo.mx", "integrante": []})
con = A.conectar()
p2 = con.execute("select * from proyectos where nombre='SIAP'").fetchone()
u = con.execute("select * from usuarios where id=?", (p2["usuario_id"],)).fetchone()
assert u["correo"] == "luis@ejemplo.mx"
assert {(i["correo"], i["lider"]) for i in A.integrantes_de(con, p2["id"])} == {("luis@ejemplo.mx", 1), ("ana@ejemplo.mx", 0)}
con.close()
assert "SIAP" in ana.get("/mis-proyectos").get_data(as_text=True)
assert ana.get(f"/proyectos/{p2['id']}/avance").status_code == 200

# Un operativo ajeno no entra
con = A.conectar(); A.crear_cuenta(con, "pedro", "Pedro Ruiz", "pedro@ejemplo.mx", "operativo", ("Pedro"+_SAL+"x")); con.commit(); con.close()
pedro = entrar("pedro", ("Pedro"+_SAL+"x")); pedro.get("/mis-proyectos")
assert pedro.get("/proyectos/1/avance").status_code == 403 and "Receta Colectiva" not in pedro.get("/mis-proyectos").get_data(as_text=True)

# Agenda: lista, uso por proyecto y no se puede borrar a quien está en un proyecto
h = ana.get("/agenda").get_data(as_text=True)
assert "Carmen Vega" in h and "Receta Colectiva" in h and "Receta Colectiva (líder)" in h
con = A.conectar(); aid = con.execute("select id from agenda where correo='carmen.vega@ejemplo.mx'").fetchone()[0]; con.close()
ana.post(f"/agenda/{aid}/eliminar", data={"_csrf": tok(ana, "/agenda")})
con = A.conectar(); assert con.execute("select count(*) from agenda where id=?", (aid,)).fetchone()[0] == 1; con.close()
ana.post(f"/agenda/{aid}/editar", data={"_csrf": tok(ana, "/agenda"), "nombre": "Carmen Vega Ruiz", "puesto": ""})
con = A.conectar(); assert con.execute("select nombre from integrantes where correo='carmen.vega@ejemplo.mx'").fetchone()[0] == "Carmen Vega Ruiz"; con.close()
ana.post("/agenda", data={"_csrf": tok(ana, "/agenda"), "nombre": "Jorge Salas", "correo": "jorge@ejemplo.mx"})
con = A.conectar(); jid = con.execute("select id from agenda where correo='jorge@ejemplo.mx'").fetchone()[0]; con.close()
ana.post(f"/agenda/{jid}/eliminar", data={"_csrf": tok(ana, "/agenda")})
con = A.conectar(); assert not con.execute("select 1 from agenda where id=?", (jid,)).fetchone(); con.close()

# El jefe ve el equipo del proyecto
ok, txt = A.publicar_equipo("prueba", forzar=True); assert ok, txt
est = json.load(open(os.path.join(carpeta, "ana", "estado.json"), encoding="utf-8"))
assert [x["nombre"] for x in est["proyectos"][0]["equipo"]][0] == "Ana López"
h = jefa.get("/equipo/operativo/ana/proyecto/1").get_data(as_text=True)
assert "Equipo:" in h and "Luis Pérez" in h and "Ana López (líder)" in h
assert jefa.get("/agenda").status_code == 200
print("test_v412 OK")
