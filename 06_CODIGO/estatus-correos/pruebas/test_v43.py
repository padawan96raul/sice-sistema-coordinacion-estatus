"""v4.3: formato de Excel de ejecución de casos de prueba con criterios de aceptación (descarga y carga)."""
import os, sys, tempfile, io, re
import secrets as _secrets
_SAL = str(_secrets.randbelow(9000) + 1000)  # contraseñas de prueba generadas al correr; no hay claves fijas
os.environ["ESTATUS_DB"] = os.path.join(tempfile.mkdtemp(), "e.db")
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import app as A, openpyxl
A.app.testing = True
c = A.cliente_interno("operativo")
c.post("/usuarios/nuevo", data={"nombre": "Usuario Uno", "correo": "r@x.mx"})
c.post("/proyectos/nuevo", data={"usuario_id": "1", "nombre": "Citas", "para": "pm@x.mx", "dias_envio": "0", "hora_envio": "23:59", "activo": "1"})
h = c.get("/proyectos/1/avance").get_data(as_text=True)
assert "Descargar formato Excel" in h and "Cargar Excel lleno" in h and 'id="form-excel"' in h
r = c.get("/proyectos/1/avance/formato.xlsx")
assert r.status_code == 200 and r.mimetype.endswith("sheet") and "Formato_ejecucion_CP_Citas.xlsx" in r.headers["Content-Disposition"]
wb = openpyxl.load_workbook(io.BytesIO(r.data))
assert wb.sheetnames == ["Criterios de aceptación", "Resumen por HU", "Casos de prueba"]
ws = wb["Resumen por HU"]
assert ws["A3"].value.startswith("HU / CU") and ws["F4"].value.startswith("=IF(") and len(ws.data_validations.dataValidation) == 7
assert "Exitoso,Fallido,Pendiente,No aplica" in wb["Casos de prueba"].data_validations.dataValidation[2].formula1
def subir(wb):
    b = io.BytesIO(); wb.save(b)
    return c.post("/proyectos/1/avance/excel", data={"archivo": (io.BytesIO(b.getvalue()), "lleno.xlsx")},
                  content_type="multipart/form-data", follow_redirects=True).get_data(as_text=True)
ws["A4"], ws["B4"], ws["C4"], ws["D4"], ws["G4"] = "Agendar cita", 40, 30, 4, "Issues"
ws["A5"], ws["B5"], ws["C5"], ws["D5"], ws["E5"] = "Reagendar", 22, 15, 2, 5
h = subir(wb); assert "alerta-ok" in h and "Total: 62 CP, 51 ejecutados" in h
con = A.conectar(); p = con.execute("select * from proyectos where id=1").fetchone(); con.close()
calc = A.calcular_avance(p)
assert [f["nombre"] for f in calc["ejecucion"]["filas"]] == ["Agendar cita", "Reagendar"] and calc["ejecucion"]["filas"][0]["pct"] == 85
# rechazo: nada se guarda
ws["C5"] = 30; ws["A6"], ws["B6"], ws["C6"], ws["D6"] = "Agendar cita", "x", 1, 0
h = subir(wb); assert "alerta-error" in h and "no cumple los criterios" in h and "fila 5" in h and "fila 6" in h
con = A.conectar(); p2 = con.execute("select * from proyectos where id=1").fetchone(); con.close()
assert p2["avance_json"] == p["avance_json"]
# hoja de casos de prueba: se calcula el resumen por HU
wb = openpyxl.load_workbook(io.BytesIO(r.data)); d = wb["Casos de prueba"]
for i, (cid, hu, res) in enumerate([("CP-1", "Login", "Exitoso"), ("CP-2", "Login", "Fallido"), ("CP-3", "Login", "Pendiente"), ("CP-4", "Alta", "Exitoso")]):
    for col, v in zip("ABCDE", [cid, hu, "Caso " + cid, "Debe funcionar", res]): d[f"{col}{4 + i}"] = v
h = subir(wb); assert "alerta-ok" in h and "4 casos de prueba" in h
con = A.conectar(); p3 = con.execute("select * from proyectos where id=1").fetchone(); con.close()
f = {x["nombre"]: x for x in A.calcular_avance(p3)["ejecucion"]["filas"]}
assert f["Login"]["total"] == 3 and f["Login"]["fallidos"] == 1 and f["Login"]["obs"] == "Fallidos: CP-2" and f["Alta"]["pct"] == 100
# sin archivo / archivo inválido
h = c.post("/proyectos/1/avance/excel", data={}, follow_redirects=True).get_data(as_text=True); assert "No se cargó nada" in h
h = c.post("/proyectos/1/avance/excel", data={"archivo": (io.BytesIO(b"no es excel"), "x.xlsx")}, content_type="multipart/form-data", follow_redirects=True).get_data(as_text=True)
assert "alerta-error" in h
# otro operativo no puede descargar ni cargar el de este proyecto
con = A.conectar(); A.crear_cuenta(con, "otro", "Otro", "otro@x.mx", "operativo", ("Otro"+_SAL+"x")); A.crear_cuenta(con, "usuario1", "Usuario Uno", "r@x.mx", "operativo", ("Clave"+_SAL+"x")); con.commit(); con.close()
o = A.app.test_client(); t = re.search(r'csrf-token" content="([^"]+)', o.get("/login").get_data(as_text=True)).group(1)
o.post("/login", data={"_csrf": t, "usuario": "otro", "clave": ("Otro"+_SAL+"x")})
assert o.get("/proyectos/1/avance/formato.xlsx").status_code == 403
# el correo de prueba (.eml) sale sin «quoted-printable», con CRLF y los acentos intactos
import email, email.policy, html as H
r = c.get("/proyectos/1/descargar.eml"); raw = r.data
assert b"quoted-printable" not in raw and not re.search(rb"(?<!\r)\n", raw) and max(len(l) for l in raw.split(b"\r\n")) <= 998
m = email.message_from_bytes(raw, policy=email.policy.default)
h = [x for x in m.walk() if x.get_content_type() == "text/html"][0].get_content()
assert all(ord(ch) < 128 for ch in h) and "Ejecución de casos" not in h
assert "Funcionalidad" in H.unescape(h) and "% Ejecución" in H.unescape(h)
print("V43 OK")
