"""v3.1: criticidad, alerta de Probar Outlook, sin campo de estados cerrados, guía con evaluación y demostración."""
import os, sys, tempfile, subprocess, json, re, shutil
os.environ["ESTATUS_DB"] = os.path.join(tempfile.mkdtemp(), "e.db")
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import app as A, outlook
A.app.testing = True
c = A.cliente_interno("jefe")
# configuración sin el campo de estados cerrados y sin borrarlos al guardar
h = c.get("/configuracion").get_data(as_text=True)
assert "hallazgo cerrado" not in h and "¿Para qué sirve?" in h
c.post("/configuracion", data={"_seccion": "tfs", "tfs_url": "http://tfs/x", "tfs_sync_minutos": "30"})
con = A.conectar(); cfg = A.leer_config(con); con.close()
assert "Closed" in cfg["tfs_estados_cerrados"] and cfg["tfs_url"] == "http://tfs/x"
# Probar Outlook -> alerta emergente
A.cliente_interno("operativo").post("/usuarios/nuevo", data={"nombre": "Usuario Uno", "correo": "usuario1@ejemplo.mx"})
outlook.cuentas = lambda: ["usuario1@ejemplo.mx"]
h = c.post("/configuracion/probar-outlook", follow_redirects=True).get_data(as_text=True)
assert 'class="alerta-modal alerta-ok"' in h and "Correo conectado con el agente" in h and "usuario1@ejemplo.mx" in h
outlook.cuentas = lambda: ["otra@ejemplo.mx"]
h = c.post("/configuracion/probar-outlook", follow_redirects=True).get_data(as_text=True)
assert "alerta-aviso" in h and "cuenta predeterminada" in h
def falla(): raise outlook.ErrorOutlook("Outlook no responde.")
outlook.cuentas = falla
h = c.post("/configuracion/probar-outlook", follow_redirects=True).get_data(as_text=True)
assert "alerta-error" in h and "no está conectado" in h
# criticidad
assert "Severidad" not in A.cliente_interno().get("/dashboard").get_data(as_text=True)
assert "Criticidad" in c.get("/equipo/dashboard").get_data(as_text=True)
# guía y evaluación
pasos = c.get("/guia/pasos.json").get_json()
assert pasos["pasos"][0]["ruta"] == "/equipo" and pasos["pasos"][-1]["pantalla"] == "fin"
assert [k for k, _ in pasos["opiniones"]] == ["util", "mejorar", "descartar"]
assert c.post("/guia/opinion", json={"pantalla": "dashboard", "opinion": "x"}).status_code == 400
assert c.post("/guia/opinion", json={"pantalla": "dashboard", "opinion": "mejorar", "comentario": "Filtro por fecha"}).get_json()["ok"]
h = c.get("/guia").get_data(as_text=True); assert "Filtro por fecha" in h and "Abrir demostración" in h
csv = c.get("/guia/evaluacion.csv").get_data(as_text=True); assert "Mejorar" in csv and "Filtro por fecha" in csv
o = A.app.test_client()  # sin sesión
assert o.post("/guia/opinion", json={"opinion": "util"}).status_code in (302, 400)
assert c.post("/demostracion/reiniciar").status_code == 404 and c.post("/demostracion/cerrar").status_code == 404

# --- instancia de demostración (proceso aparte, copia del sistema)
tmp = tempfile.mkdtemp(); dst = os.path.join(tmp, "sis")
shutil.copytree(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), dst, ignore=shutil.ignore_patterns("demo", "estatus*.db", "adjuntos", "salida", "__pycache__"))
codigo = r'''
import app as A, re, os, json
assert A.DEMO and A.DB_PATH.endswith(os.path.join("demo", "demo.db")) and A.app.config["SESSION_COOKIE_NAME"] == "estatus_demo"
con = A.conectar(); cfg = A.leer_config(con); n = con.execute("select count(*) from proyectos").fetchone()[0]; con.close()
assert cfg["modo_prueba"] == "1" and n == 6
assert A.revisar_envios() == [] and A.revisar_sincronizaciones() == []
ok, t = A.actualizar_datos(1, forzar=True); assert ok and "no se consulta TFS" in t
import outlook
def nunca(*a, **k): raise SystemExit("la demostración intentó enviar por Outlook")
outlook.enviar = nunca
con = A.conectar(); con.execute("insert or replace into config(clave,valor) values ('modo_prueba','0')"); con.commit(); con.close()
ok, t = A.enviar_estatus(1); assert ok and "modo prueba" in t, t
c = A.app.test_client(); h = c.get("/login").get_data(as_text=True); assert "demo.jefe" in h and "DEMOSTRACIÓN" in h
tok = re.search(r'csrf-token" content="([^"]+)', h).group(1)
r = c.post("/login", data={"_csrf": tok, "usuario": "demo.operativo", "clave": A.demo.CLAVE_DEMO}); assert "/guia" in r.location
assert c.get("/equipo").status_code == 403
for p in c.get("/guia/pasos.json").get_json()["pasos"]:
    assert c.get(p["ruta"]).status_code == 200, p["ruta"]
c2 = A.app.test_client(); h = c2.get("/login").get_data(as_text=True); tok = re.search(r'csrf-token" content="([^"]+)', h).group(1)
c2.post("/login", data={"_csrf": tok, "usuario": "demo.jefe", "clave": A.demo.CLAVE_DEMO})
h = c2.get("/equipo").get_data(as_text=True)
for nom in ("Ana López (demo)", "Mario Ruiz (demo)", "Raúl Ávalos (demo)", "Carmen Vega (demo)", "Jorge Salas (demo)",
            "Receta Colectiva", "EDI Integración", "MOCE", "PHEDS", "SIAP", "Estatus sin actualizar",
            "Correos enviados sin actualizar el avance", "Se enviarán sin cambios si no se actualizan"):
    assert nom in h, nom
h = c2.get("/equipo/operativo/usuario.ejemplo.demo/proyecto/1").get_data(as_text=True)
assert "{dias_daily}" not in h and "{horario}" not in h and "De lunes a viernes" in h and "Horario de 10:00 AM - 10:30 AM" in h
h = c2.get("/equipo/dashboard").get_data(as_text=True)
prom = int(re.search(r'Avance promedio</div><div class="val">(\d+)%', h).group(1)); assert 60 <= prom <= 90, prom
assert "sin publicar" in c2.get("/equipo").get_data(as_text=True).lower()
pasos = c2.get("/guia/pasos.json").get_json()["pasos"]; assert pasos[0]["ruta"] == "/equipo" and len(pasos) > 8
for p in pasos:
    assert c2.get(p["ruta"]).status_code == 200, p["ruta"]
assert len(os.listdir(os.path.join(A.DIR_DATOS, "equipo", "usuario.ejemplo.demo", "correos"))) >= 6
assert len([d for d in os.listdir(os.path.join(A.DIR_DATOS, "equipo")) if os.path.isdir(os.path.join(A.DIR_DATOS, "equipo", d))]) == 5
tok = re.search(r'csrf-token" content="([^"]+)', c2.get("/guia").get_data(as_text=True)).group(1)
r = c2.post("/demostracion/reiniciar", data={"_csrf": tok}); assert r.status_code == 302
# recorrido de los dos perfiles
c3 = A.app.test_client()
r = c3.get("/demostracion/perfil/operativo?siguiente=/mis-proyectos"); assert r.location.endswith("/mis-proyectos")
pas = c3.get("/guia/pasos.json?recorrido=interaccion").get_json(); assert pas["rol"] == "operativo" and len(pas["pasos"]) == 10
tok = re.search(r'csrf-token" content="([^"]+)', c3.get("/mis-proyectos").get_data(as_text=True)).group(1)
assert c3.post("/demostracion/accion/actualizar_estatus", headers={"X-CSRF-Token": tok}).get_json()["ok"]
assert c3.post("/demostracion/accion/enviar_correo", headers={"X-CSRF-Token": tok}).get_json()["ok"]
c3.get("/demostracion/perfil/jefe")
h = c3.get("/equipo").get_data(as_text=True)
con = A.conectar(); e1 = A.estatus_resumen(con.execute("select * from proyectos where id=1").fetchone()); con.close()
assert e1["diseno"] == 100 and ("%g%%" % e1["total"]) in h, ("el jefe no ve el nuevo avance", e1)
tok = re.search(r'csrf-token" content="([^"]+)', h).group(1)
assert c3.post("/demostracion/accion/resumen_jefe", headers={"X-CSRF-Token": tok}).get_json()["ok"]
for p_ in pas["pasos"]:
    c3.get("/demostracion/perfil/" + p_["rol"]); assert c3.get(p_["ruta"]).status_code == 200, p_["ruta"]
print("DEMO OK")
'''
r = subprocess.run([sys.executable, "-c", codigo], cwd=dst, env=dict(os.environ, ESTATUS_DEMO="1", ESTATUS_DB=""), capture_output=True, text=True, timeout=240)
assert "DEMO OK" in r.stdout, r.stdout[-1500:] + r.stderr[-3000:]
print("V31 OK")
