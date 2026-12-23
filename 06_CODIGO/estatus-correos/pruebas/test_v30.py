"""v3.0: inicio de sesión con roles, publicación a la carpeta del equipo y vistas del jefe de área."""
import os, sys, tempfile, json, re
import secrets as _secrets
_SAL = str(_secrets.randbelow(9000) + 1000)  # contraseñas de prueba generadas al correr; no hay claves fijas
os.environ["ESTATUS_DB"] = os.path.join(tempfile.mkdtemp(), "e.db")
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import app as A, equipo
A.ADJUNTOS = os.path.join(tempfile.mkdtemp(), "adjuntos"); os.makedirs(A.ADJUNTOS)
A.SALIDA = os.path.join(tempfile.mkdtemp(), "salida") if hasattr(A, "SALIDA") else None
A.app.testing = True
A.equipo.time = None if False else None
import time as _t
A.time.sleep = lambda s: None  # sin esperas en las pruebas

def token(c, url):
    h = c.get(url).get_data(as_text=True)
    return re.search(r'name="csrf-token" content="([^"]+)"', h).group(1)

# --- 1. Sin cuentas: todo lleva a crear la primera
c = A.app.test_client()
r = c.get("/dashboard"); assert r.status_code == 302 and "/primera-cuenta" in r.location
r = c.get("/login"); assert "/primera-cuenta" in r.location
assert A.app.secret_key and A.app.secret_key != "cambia-esta-clave-secreta" and len(A.app.secret_key) >= 32
# sin token CSRF se rechaza
r = c.post("/primera-cuenta", data={"usuario": "jefa", "nombre": "Jefa", "rol": "jefe", "clave": ("Jefa"+_SAL+"x"), "clave2": ("Jefa"+_SAL+"x")})
assert r.status_code == 302 and not A.hay_cuentas()
t = token(c, "/primera-cuenta")
r = c.post("/primera-cuenta", data={"_csrf": t, "usuario": "jefa", "nombre": "Jefa", "rol": "jefe", "clave": "corta", "clave2": "corta"})
assert "al menos 8" in r.get_data(as_text=True) and not A.hay_cuentas()
r = c.post("/primera-cuenta", data={"_csrf": t, "usuario": "Laura.Mtz", "nombre": "Laura Martínez", "correo": "laura@ejemplo.mx",
                                    "rol": "jefe", "clave": ("Jefa"+_SAL+"x"), "clave2": ("Jefa"+_SAL+"x")})
assert r.status_code == 302 and r.location.endswith("/equipo"), r.location
con = A.conectar(); fila = con.execute("SELECT * FROM cuentas").fetchone(); con.close()
assert fila["usuario"] == "laura.mtz" and fila["hash"].startswith(("scrypt:", "pbkdf2:")) and ("Jefa"+_SAL+"x") not in fila["hash"]
assert c.get("/primera-cuenta").status_code == 302  # ya no se puede volver a usar
h = c.get("/equipo").get_data(as_text=True)
assert "Laura Martínez" in h and "Jefe de área" in h and "Conecta la carpeta del equipo" in h and ">Cuentas<" in h

# --- 2. Jefa crea un operativo; CSRF obligatorio en todo POST
t = token(c, "/cuentas")
assert c.post("/cuentas", data={"usuario": "x", "nombre": "x", "rol": "operativo", "clave": ("Temporal"+_SAL+"")}).status_code == 400
r = c.post("/cuentas", data={"_csrf": t, "usuario": "usuario.ejemplo", "nombre": "Raúl Ávalos", "correo": "usuario.ejemplo@ejemplo.mx",
                             "rol": "operativo", "clave": ("Temporal"+_SAL+"")}, follow_redirects=True)
assert "creada" in r.get_data(as_text=True)
r = c.post("/cuentas", data={"_csrf": t, "usuario": "usuario.ejemplo", "nombre": "Otro", "rol": "operativo", "clave": ("Temporal"+_SAL+"")})
assert "Ya existe" in r.get_data(as_text=True)
# no se puede quitar el último jefe
jid = fila["id"]
r = c.post(f"/cuentas/{jid}/accion", data={"_csrf": t, "accion": "rol", "rol": "operativo"}, follow_redirects=True)
assert "al menos una cuenta de jefe" in r.get_data(as_text=True)
r = c.post(f"/cuentas/{jid}/accion", data={"_csrf": t, "accion": "desactivar"}, follow_redirects=True)
assert "No puedes desactivar tu propia cuenta" in r.get_data(as_text=True)
c.post("/logout", data={"_csrf": t})
assert c.get("/equipo").status_code == 302

# --- 3. Operativo: contraseña temporal obligatoria de cambiar, sin acceso a vistas del jefe
o = A.app.test_client()
t = token(o, "/login")
r = o.post("/login", data={"_csrf": t, "usuario": "usuario.ejemplo", "clave": ("Temporal"+_SAL+"")})
assert r.status_code == 302 and r.location.endswith("/mis-proyectos")
r = o.get("/dashboard"); assert r.status_code == 302 and "/mi-cuenta" in r.location
t = token(o, "/mi-cuenta")
r = o.post("/mi-cuenta", data={"_csrf": t, "actual": ("Temporal"+_SAL+""), "nueva": "soloLetras", "nueva2": "soloLetras"})
assert "letras y números" in r.get_data(as_text=True)
r = o.post("/mi-cuenta", data={"_csrf": t, "actual": ("Temporal"+_SAL+""), "nueva": ("Clave"+_SAL+"qa"), "nueva2": ("Clave"+_SAL+"qa")})
assert r.status_code == 302
t = token(o, "/dashboard")
assert o.get("/dashboard").status_code == 200
assert o.get("/equipo").status_code == 403 and o.get("/cuentas").status_code == 403 and o.get("/equipo/incidencias").status_code == 403
assert o.post("/cuentas", data={"_csrf": t, "usuario": "hack", "nombre": "h", "rol": "jefe", "clave": "Hack12345"}).status_code == 403
h = o.get("/dashboard").get_data(as_text=True)
assert "Raúl Ávalos" in h and "Operativo" in h and "Correos del equipo" not in h and ">Cuentas<" not in h

# --- 4. Bloqueo por intentos y redirección segura
b = A.app.test_client(); t = token(b, "/login")
for _ in range(5):
    r = b.post("/login", data={"_csrf": t, "usuario": "usuario.ejemplo", "clave": "mala"})
    assert "incorrectos" in r.get_data(as_text=True)
r = b.post("/login", data={"_csrf": t, "usuario": "usuario.ejemplo", "clave": ("Clave"+_SAL+"qa")})
assert "bloqueada" in r.get_data(as_text=True)
con = A.conectar(); con.execute("UPDATE cuentas SET bloqueado_hasta=NULL WHERE usuario='usuario.ejemplo'"); con.commit(); con.close()
r = b.post("/login?siguiente=//sitio-malo.com/x", data={"_csrf": t, "usuario": "usuario.ejemplo", "clave": ("Clave"+_SAL+"qa")})
assert r.location.endswith("/mis-proyectos"), r.location
r = b.post("/login?siguiente=/equipo", data={"_csrf": token(b, "/login"), "usuario": "usuario.ejemplo", "clave": ("Clave"+_SAL+"qa")})
assert r.location.endswith("/mis-proyectos")  # un operativo no va a /equipo aunque lo pida
# el cambio de contraseña cierra las otras sesiones
con = A.conectar(); con.execute("UPDATE cuentas SET hash=? WHERE usuario='usuario.ejemplo'", (A.generate_password_hash(("Otra"+_SAL+"qa")),)); con.commit(); con.close()
assert o.get("/dashboard").status_code == 302

# --- 5. Datos del operativo y publicación a la carpeta del equipo
i = A.cliente_interno("operativo")
i.post("/usuarios/nuevo", data={"nombre": "Raúl Ávalos", "correo": "usuario.ejemplo@ejemplo.mx"})
con = A.conectar(); uid = con.execute("SELECT id FROM usuarios").fetchone()[0]; con.close()
i.post("/proyectos/nuevo", data={"usuario_id": uid, "nombre": "SIREP", "para": "pm@ejemplo.mx", "destinatario_nombre": "Ing. PM",
                                 "dias_envio": "0", "hora_envio": "23:59", "activo": "1", "incluir_hallazgos": "1", "t_desc": ["Diseño de CP"],
                                 "t_estado": ["En proceso"], "c_nombre": ["Login"], "c_ident": ["10"], "c_dis": ["7"]})
i.post("/proyectos/nuevo", data={"usuario_id": uid, "nombre": "Agenda Citas", "para": "pm2@ejemplo.mx", "dias_envio": "1",
                                 "hora_envio": "23:59", "activo": "1", "sprint_actual": "Ciclo 3"})
con = A.conectar()
pid = con.execute("SELECT id FROM proyectos WHERE nombre='SIREP'").fetchone()[0]
pid2 = con.execute("SELECT id FROM proyectos WHERE nombre='Agenda Citas'").fetchone()[0]
for n, est, asg, sev in [(101, "Active", "Ana Uno", "1 - Critical"), (102, "Closed", "Luis Dos", "2 - High"), (103, "New", "", "3 - Medium")]:
    con.execute("INSERT INTO tfs_items(proyecto_id,tipo,tfs_id,titulo,estado,asignado,severidad,iteracion,creado) VALUES (?,?,?,?,?,?,?,?,?)",
                (pid, "hallazgo", n, f"Hallazgo {n}", est, asg, sev, "SIREP\\Release 1\\Sprint 4", "2026-11-20"))
con.commit()
assert equipo.sprint_de(con, con.execute("SELECT * FROM proyectos WHERE id=?", (pid,)).fetchone(), {"titulo": ""}) == "Sprint 4"
assert equipo.sprint_de(con, con.execute("SELECT * FROM proyectos WHERE id=?", (pid2,)).fetchone(), {"titulo": ""}) == "Ciclo 3"
p = dict(con.execute("SELECT * FROM proyectos WHERE id=?", (pid2,)).fetchone()); p["sprint_actual"] = ""
assert equipo.sprint_de(con, p, {"titulo": "Agendar cita (Sprint 2)"}) == "Sprint 2"
con.close()

carpeta = tempfile.mkdtemp(prefix="equipo QA ")
ok, txt = A.publicar_equipo("prueba"); assert not ok and "Sin carpeta" in txt
t = token(i, "/configuracion")
i.post("/configuracion", data={"_seccion": "equipo", "equipo_carpeta": f'"{carpeta}"'})
assert A.carpeta_equipo() == carpeta
ok, txt = A.publicar_equipo("prueba"); assert ok, txt
ruta = os.path.join(carpeta, "usuario.ejemplo", "estado.json"); assert os.path.exists(ruta)
e = json.load(open(ruta, encoding="utf-8"))
assert e["operativo"]["nombre"] == "Raúl Ávalos" and len(e["proyectos"]) == 2
ps = {x["nombre"]: x for x in e["proyectos"]}
assert ps["SIREP"]["sprint"] == "Sprint 4" and ps["SIREP"]["incidencias"]["abiertas"] == 2 and ps["SIREP"]["avance"]["cp_pct"] == 70
assert ps["SIREP"]["incidencias"]["por_responsable"]["Sin asignar"]["abiertos"] == 1
assert not [f for f in os.listdir(os.path.dirname(ruta)) if f.endswith(".tmp")]
ok, txt = A.publicar_equipo("prueba"); assert ok and "Sin cambios" in txt
# envío (modo prueba) -> copia del correo autocontenida
ok, txt = A.enviar_estatus(pid, origen="manual"); assert ok, txt
cdir = os.path.join(carpeta, "usuario.ejemplo", "correos"); arch = os.listdir(cdir)
assert len(arch) == 1 and "__sirep__modo_prueba" in arch[0], arch
html = open(os.path.join(cdir, arch[0]), encoding="utf-8").read()
assert "cid:" not in html and "data:image/png;base64," in html and "SIREP" in html
for _ in range(17):
    equipo.guardar_correo(carpeta, "usuario.ejemplo@ejemplo.mx", "SIREP", A.datetime.now() + A.timedelta(seconds=_ + 1), "<p>x</p>", [], "enviado")
assert len([f for f in os.listdir(cdir) if "__sirep__" in f]) == equipo.MAX_CORREOS_POR_PROYECTO
ok, txt = A.publicar_equipo("prueba", forzar=True); assert ok

# Segundo operativo (otro equipo de cómputo) publicado a la misma carpeta, desactualizado
otro = json.loads(json.dumps(e)); otro["operativo"] = {"nombre": "Ana López", "correo": "ana.lopez@ejemplo.mx"}
otro["generado"] = "2026-11-01 09:00"; otro["proyectos"] = [x for x in otro["proyectos"] if x["nombre"] == "SIREP"]; otro["proyectos"][0]["nombre"] = "Expediente"
os.makedirs(os.path.join(carpeta, "ana.lopez")); json.dump(otro, open(os.path.join(carpeta, "ana.lopez", "estado.json"), "w"))
os.makedirs(os.path.join(carpeta, "basura")); open(os.path.join(carpeta, "basura", "estado.json"), "w").write("{no json")

# --- 6. Vistas del jefe
j = A.app.test_client(); t = token(j, "/login")
j.post("/login", data={"_csrf": t, "usuario": "laura.mtz", "clave": ("Jefa"+_SAL+"x")})
con = A.conectar(); con.execute("INSERT OR REPLACE INTO config(clave,valor) VALUES ('equipo_carpeta',?)", (carpeta,)); con.commit(); con.close()
h = j.get("/equipo").get_data(as_text=True)
assert "Raúl Ávalos" in h and "Ana López" in h and "Sprint 4" in h and "Ciclo 3" in h and "Sin publicar" in h and "Al día" in h
assert "SIREP" in h and "Agenda Citas" in h and 'data-clave="usuario.ejemplo"' in h
assert j.get("/equipo/operativo/usuario.ejemplo").location.endswith("/equipo?op=usuario.ejemplo")
h = j.get(f"/equipo/operativo/usuario.ejemplo/proyecto/{pid}").get_data(as_text=True)
assert "Hallazgo 101" in h and "Hallazgo 102" not in h and "Actividades de la semana" in h and "Sprint 4" in h and "Responder" in h
h = j.get(f"/equipo/dashboard?p=usuario.ejemplo:{pid}").get_data(as_text=True)
assert "Hallazgos por responsable" in h and "Hallazgos por criticidad" in h and "Hallazgo 101" in h and "Hallazgo 102" not in h
assert j.get("/equipo/operativo/nadie/proyecto/1").status_code == 404 and j.get("/equipo/operativo/usuario.ejemplo/proyecto/999").status_code == 404
h = j.get("/equipo/dashboard").get_data(as_text=True)
assert h.count("Hallazgo 101") == 2 and "Avance por sprint o ciclo" in h and "Avance por operativo" in h  # Raúl y Ana
h = j.get("/equipo/dashboard?severidad=1 - Critical&operativo=Raúl Ávalos").get_data(as_text=True)
assert "Incidencias abiertas (1)" in h
assert "/equipo/dashboard" in j.get("/equipo/incidencias").location
h = j.get("/equipo/correos").get_data(as_text=True); assert "Raúl Ávalos" in h and "Responder" in h and "mailto:usuario.ejemplo@ejemplo.mx" in h
archivo = sorted(os.listdir(cdir))[0]
r = j.get(f"/equipo/correo/usuario.ejemplo/{archivo}")
assert r.status_code == 200 and "sandbox" in r.headers["Content-Security-Policy"]
for malo in ["/equipo/correo/..%2F..%2Fetc/passwd.html", "/equipo/correo/usuario.ejemplo/..%2Festado.json",
             "/equipo/correo/usuario.ejemplo/estado.json", "/equipo/img/usuario.ejemplo/..%2F..%2Fx.png"]:
    assert j.get(malo).status_code == 404, malo
try:
    equipo.ruta_segura(carpeta, "..", "x"); raise SystemExit("debió fallar")
except ValueError:
    pass
# el jefe tiene sus propias pantallas: las del operativo lo regresan a «Equipo»
assert j.get("/dashboard").status_code == 302 and j.get("/configuracion").status_code == 200
h = j.get("/configuracion").get_data(as_text=True); assert "el jefe de área vea a todo el equipo" in h and "clave_sesion" not in h and "tfs_estados_cerrados" not in h
# el programador incluye la publicación periódica
A.ULTIMA_PUBLICACION.clear(); A.revisar_publicacion(); assert A.ULTIMA_PUBLICACION.get("ok")
print("V30 OK")
