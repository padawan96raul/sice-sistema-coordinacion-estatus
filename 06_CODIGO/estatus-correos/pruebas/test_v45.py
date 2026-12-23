"""v4.5: crear cuenta desde el inicio de sesión eligiendo operativo o jefe de área."""
import os, sys, tempfile, re
import secrets as _secrets
_SAL = str(_secrets.randbelow(9000) + 1000)  # contraseñas de prueba generadas al correr; no hay claves fijas
os.environ["ESTATUS_DB"] = os.path.join(tempfile.mkdtemp(), "e.db")
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import app as A
A.app.testing = True
A.time.sleep = lambda s: None
def tok(c, u):
    return re.search(r'csrf-token" content="([^"]+)', c.get(u).get_data(as_text=True)).group(1)
c = A.app.test_client()
assert "/primera-cuenta" in c.get("/registro").location  # sin cuentas: primera cuenta
con = A.conectar(); A.crear_cuenta(con, "jefa", "Laura", "laura@x.mx", "jefe", ("Jefa"+_SAL+"x")); con.commit(); con.close()
h = c.get("/login").get_data(as_text=True); assert "Crear cuenta" in h and "/registro" in h
h = c.get("/registro").get_data(as_text=True); assert 'value="operativo"' in h and 'value="jefe"' in h
t = tok(c, "/registro")
r = c.post("/registro", data={"_csrf": t, "rol": "operativo", "nombre": "Raúl Ávalos", "correo": "usuario1@x.mx", "usuario": "usuario.ejemplo", "clave": ("Clave"+_SAL+"x"), "clave2": ("Clave"+_SAL+"x")})
assert r.location.endswith("/mis-proyectos"), r.location
h = c.get("/mis-proyectos", follow_redirects=True).get_data(as_text=True); assert "Raúl Ávalos" in h and "Operativo" in h
# errores de captura
d = A.app.test_client(); t = tok(d, "/registro")
h = d.post("/registro", data={"_csrf": t, "rol": "operativo", "nombre": "X", "correo": "x@x.mx", "usuario": "usuario.ejemplo", "clave": ("Otra"+_SAL+"x"), "clave2": ("Otra"+_SAL+"x")}).get_data(as_text=True)
assert "Ya existe la cuenta" in h
h = d.post("/registro", data={"_csrf": t, "rol": "operativo", "nombre": "X", "correo": "no-es-correo", "usuario": "nuevo", "clave": ("Otra"+_SAL+"x"), "clave2": ("Otra"+_SAL+"x")}).get_data(as_text=True)
assert "correo no es válido" in h
h = d.post("/registro", data={"_csrf": t, "rol": "operativo", "nombre": "X", "correo": "n@x.mx", "usuario": "nuevo", "clave": ("Otra"+_SAL+"x"), "clave2": "distinta1"}).get_data(as_text=True)
assert "no coinciden" in h
assert d.post("/registro", data={"rol": "operativo"}).status_code == 302 and not A.conectar().execute("select 1 from cuentas where usuario='nuevo'").fetchone()
# jefe: ya hay jefa -> pendiente hasta aprobación
r = d.post("/registro", data={"_csrf": t, "rol": "jefe", "nombre": "Pedro Jefe", "correo": "pedro@x.mx", "usuario": "pedro", "clave": ("Pedro"+_SAL+""), "clave2": ("Pedro"+_SAL+"")}, follow_redirects=True)
assert "pendiente de aprobación" in r.get_data(as_text=True)
e = A.app.test_client(); t2 = tok(e, "/login")
h = e.post("/login", data={"_csrf": t2, "usuario": "pedro", "clave": ("Pedro"+_SAL+"")}).get_data(as_text=True); assert "pendiente de aprobación" in h
j = A.app.test_client(); t3 = tok(j, "/login"); j.post("/login", data={"_csrf": t3, "usuario": "jefa", "clave": ("Jefa"+_SAL+"x")})
h = j.get("/cuentas").get_data(as_text=True); assert "Pendiente de aprobación" in h and ">Aprobar<" in h
pid = A.conectar().execute("select id from cuentas where usuario='pedro'").fetchone()[0]
j.post(f"/cuentas/{pid}/accion", data={"_csrf": tok(j, "/cuentas"), "accion": "activar"})
r = e.post("/login", data={"_csrf": tok(e, "/login"), "usuario": "pedro", "clave": ("Pedro"+_SAL+"")}); assert r.location.endswith("/equipo")
print("V45 OK")
