"""v4.6: restablecer contraseña por correo (enlace de un solo uso) con correo de confirmación."""
import os, sys, tempfile, re, html as H
import secrets as _secrets
_SAL = str(_secrets.randbelow(9000) + 1000)  # contraseñas de prueba generadas al correr; no hay claves fijas
os.environ["ESTATUS_DB"] = os.path.join(tempfile.mkdtemp(), "e.db")
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import app as A, outlook
A.app.testing = True; A.time.sleep = lambda s: None
enviados = []
outlook.enviar = lambda **k: enviados.append(k) or {"ok": True, "cuenta": "x", "detalle": "ok"}
def tok(c, u):
    return re.search(r'csrf-token" content="([^"]+)', c.get(u).get_data(as_text=True)).group(1)
con = A.conectar(); A.crear_cuenta(con, "usuario1", "Raúl Ávalos", "usuario1@ejemplo.mx", "operativo", ("Clave"+_SAL+"x")); con.commit(); con.close()
c = A.app.test_client()
h = c.get("/login").get_data(as_text=True); assert "¿Olvidaste tu contraseña?" in h and "/recuperar" in h
# usuario que no existe: mismo mensaje, sin correo
r = c.post("/recuperar", data={"_csrf": tok(c, "/recuperar"), "dato": "nadie"}, follow_redirects=True).get_data(as_text=True)
assert "Revisa tu correo" in r and not enviados
# por correo
r = c.post("/recuperar", data={"_csrf": tok(c, "/recuperar"), "dato": "USUARIO1@ejemplo.mx"}, follow_redirects=True).get_data(as_text=True)
assert "Revisa tu correo" in r and len(enviados) == 1 and enviados[0]["para"] == "usuario1@ejemplo.mx" and enviados[0]["modo"] == "enviar"
cuerpo = enviados[0]["html"]; assert all(ord(ch) < 128 for ch in cuerpo)
enlace = re.search(r'href="(http[^"]+/restablecer/[^"]+)"', cuerpo).group(1); ruta = "/" + enlace.split("/", 3)[3]
con = A.conectar(); assert ruta.split("/")[-1] not in str([tuple(x) for x in con.execute("select * from restablecimientos")]); con.close()  # se guarda solo el hash
# segunda solicitud inmediata: no se manda otro correo
c.post("/recuperar", data={"_csrf": tok(c, "/recuperar"), "dato": "usuario1"}); assert len(enviados) == 1
h = c.get(ruta).get_data(as_text=True); assert "Nueva contraseña" in h and "usuario1" in h
t = tok(c, ruta)
h = c.post(ruta, data={"_csrf": t, "nueva": "corta", "nueva2": "corta"}).get_data(as_text=True); assert "al menos 8" in h
r = c.post(ruta, data={"_csrf": t, "nueva": ("Nueva"+_SAL+"x"), "nueva2": ("Nueva"+_SAL+"x")}, follow_redirects=True).get_data(as_text=True)
assert "Contraseña actualizada" in r and len(enviados) == 2 and "se cambi" in H.unescape(enviados[1]["html"])
# el enlace ya no sirve, y la contraseña nueva sí
assert "Enlace no válido" in c.get(ruta, follow_redirects=True).get_data(as_text=True)
r = c.post("/login", data={"_csrf": tok(c, "/login"), "usuario": "usuario1", "clave": ("Nueva"+_SAL+"x")}); assert r.location.endswith("/mis-proyectos")
# enlace vencido
d = A.app.test_client()
con = A.conectar(); con.execute("update restablecimientos set creado='2000-01-01 00:00:00'"); con.commit(); con.close()
d.post("/recuperar", data={"_csrf": tok(d, "/recuperar"), "dato": "usuario1"})
ruta2 = "/" + re.search(r'href="(http[^"]+/restablecer/[^"]+)"', enviados[-1]["html"]).group(1).split("/", 3)[3]
con = A.conectar(); con.execute("update restablecimientos set expira='2000-01-01 00:00:00' where usado=0"); con.commit(); con.close()
assert "Enlace no válido" in d.get(ruta2, follow_redirects=True).get_data(as_text=True)
assert "Enlace no válido" in d.get("/restablecer/inventado", follow_redirects=True).get_data(as_text=True)
# Outlook no disponible: aviso claro
def falla(**k): raise outlook.ErrorOutlook("sin Outlook")
outlook.enviar = falla
con = A.conectar(); con.execute("update restablecimientos set creado='2000-01-01 00:00:00'"); con.commit(); con.close()
r = d.post("/recuperar", data={"_csrf": tok(d, "/recuperar"), "dato": "usuario1"}, follow_redirects=True).get_data(as_text=True)
assert "No se pudo enviar el correo" in r
print("V46 OK")
