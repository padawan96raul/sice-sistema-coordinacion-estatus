"""v4.8: carga del formato institucional SGMP_PC_DA_DisEjePbaQA (Diseño y Ejecución de Pruebas)."""
import os, sys, tempfile, io
os.environ["ESTATUS_DB"] = os.path.join(tempfile.mkdtemp(), "e.db")
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import app as A, openpyxl, formato_excel as F
A.app.testing = True
c = A.cliente_interno("operativo")
c.post("/usuarios/nuevo", data={"nombre": "Usuario Uno", "correo": "r@x.mx"})
c.post("/proyectos/nuevo", data={"usuario_id": "1", "nombre": "SIREP", "para": "pm@x.mx", "dias_envio": "0", "hora_envio": "23:59", "activo": "1"})


def libro(casos, ciclo="Ciclo 1", hoja="Diseño y Ejecución de Pruebas"):
    """casos: lista de (celda_caso, [(paso, estatus, obs), ...])"""
    wb = openpyxl.Workbook(); ws = wb.active; ws.title = hoja
    ws["B4"], ws["H4"] = "ID proyecto", "Sprint/ciclo/fase de prueba"
    ws["B5"], ws["H5"] = "SIREP", ciclo
    for col, t in zip("BCEGHIKMNO", ["Caso de prueba", "Pre condiciones", "Parámetros y valores de entrada", "Rol que ejecuta",
                                       "ID paso", "Paso", "Resultado esperado", "Tipo de flujo", "Estatus", "Observaciones"]):
        ws[f"{col}8"] = t
    r = 9
    for celda, pasos in casos:
        ini = r
        ws[f"B{r}"] = celda
        for k, (paso, est, obs) in enumerate(pasos, 1):
            ws[f"H{r}"], ws[f"I{r}"], ws[f"N{r}"], ws[f"O{r}"] = k, paso, est, obs
            r += 1
        if r - 1 > ini:
            ws.merge_cells(f"B{ini}:B{r - 1}")
    d = wb.create_sheet("Datos"); d["B2"], d["D2"] = "Tipo de flujo", "Estatus"
    return wb


def subir(wb):
    b = io.BytesIO(); wb.save(b)
    return c.post("/proyectos/1/avance/excel", data={"archivo": (io.BytesIO(b.getvalue()), "SGMP_PC_DA_DisEjePbaQA.xlsx")},
                  content_type="multipart/form-data", follow_redirects=True).get_data(as_text=True)


def filas():
    con = A.conectar(); p = con.execute("select * from proyectos where id=1").fetchone(); con.close()
    return p, {x["nombre"]: x for x in A.calcular_avance(p)["ejecucion"]["filas"]}


wb = libro([
    ("CP001-Verificar login", [("Entrar", "Exitoso", "HU001"), ("Validar", "", "")]),
    ("CP002 – Verificar alta", [("Paso", "Exitoso.", "HU 2")]),
    ("CP003-Fallo por paso", [("a", "Exitoso", "HU002"), ("b", "Fallido ", "")]),
    ("CP004-Pendiente", [("a", "[Selecciona]", "HU002")]),
    ("CP005-No aplica", [("a", "No aplica", "HU002")]),
    ("CP006-Sin HU", [("a", "pendiente", "Catálogo")]),
    ("CP007-Bis", [("a", "EXITOSO", "HU010 BIS COMPLEMENTO")]),
    ("CP008-", []),                       # espacio reservado: se omite
])
h = subir(wb)
assert "alerta-ok" in h and "7 casos de prueba del formato SGMP" in h and "1 ID sin descripción ni estatus cuentan como identificados" in h, h[:3000]
p, f = filas()
assert list(f) == ["HU001", "HU002", "HU010 BIS", "Sin HU"], list(f)
assert (f["HU001"]["total"], f["HU001"]["exitosos"]) == (1, 1)
g = f["HU002"]
assert (g["total"], g["exitosos"], g["fallidos"], g["pendientes"]) == (3, 1, 1, 1), g
assert "Fallidos: CP003" in g["obs"] and "Pendientes: CP004" in g["obs"] and "No aplica: 1" in g["obs"]
assert f["Sin HU"]["pendientes"] == 1 and "CP006" in f["Sin HU"]["obs"]

# rechazo: estatus no válido y caso sin ID; no se guarda nada
antes = p["avance_json"]
wb = libro([("CP001-Ok", [("a", "Exitoso", "HU001")]), ("CP002-Malo", [("a", "Terminado", "HU001")]),
            ("Caso sin id", [("a", "Exitoso", "HU001")])])
h = subir(wb)
assert "alerta-error" in h and "no cumple los criterios" in h and "Terminado" in h and "debe empezar con el ID" in h
assert filas()[0]["avance_json"] == antes

# ID repetido en la misma hoja
wb = libro([("CP001-A", [("a", "Exitoso", "HU001")]), ("CP001-B", [("a", "Exitoso", "HU001")])])
h = subir(wb); assert "alerta-error" in h and "repetido" in h

# dos hojas (ciclos) se suman
wb = libro([("CP001-A", [("a", "Exitoso", "HU001")])], ciclo="Ciclo 1", hoja="Ciclo1")
ws = wb.copy_worksheet(wb["Ciclo1"]); ws.title = "Ciclo2"; ws["H5"] = "Ciclo 2"; ws["B9"] = "CP002-B"; ws["N9"] = "Fallido"
h = subir(wb); assert "alerta-ok" in h and "(Ciclo 1, Ciclo 2)" in h
f = filas()[1]; assert (f["HU001"]["total"], f["HU001"]["fallidos"]) == (2, 1)

# ejemplo ficticio del formato SGMP incluido en el paquete, si está disponible
ej = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "..", "02_FORMATOS_JSON", "ejemplos", "sgmp_diseno_ejecucion.ejemplo.xlsx")
if os.path.exists(ej):
    fs, origen = F.leer(open(ej, "rb").read(), ej)
    assert sum(x["total"] for x in fs) == 3 and "Ciclo 1" in origen

# el formato descargable documenta el formato SGMP
r = c.get("/proyectos/1/avance/formato.xlsx")
wb = openpyxl.load_workbook(io.BytesIO(r.data))
txt = " ".join(str(v) for row in wb["Criterios de aceptación"].iter_rows(values_only=True) for v in row if v)
assert "SGMP" in txt and "No aplica" in txt
assert "SGMP_PC_DA_DisEjePbaQA" in c.get("/proyectos/1/avance").get_data(as_text=True)

# ---- Diseño calculado con la sección 3 ----
import json
def guardar(ident, filas_ej, extra=None):
    data = {"titulo": "S1", "e_mostrar": "1", "modo_total": "promedio", "e_identificados": ident,
            "e_nombre": [x[0] for x in filas_ej], "e_total": [x[1] for x in filas_ej], "e_exitosos": [x[2] for x in filas_ej],
            "e_fallidos": ["0"] * len(filas_ej), "e_pendientes": [""] * len(filas_ej), "e_obs": [""] * len(filas_ej),
            "a_mostrar": "1", "a_nombre": [a["nombre"] for a in A.ACTIVIDADES_DEFAULT], "a_avance": ["100", "0", "0"],
            "a_peso": ["10", "30", "60"], "a_fuente": [a["fuente"] for a in A.ACTIVIDADES_DEFAULT]}
    data.update(extra or {})
    c.post("/proyectos/1/avance", data=data)
    con = A.conectar(); p = con.execute("select * from proyectos where id=1").fetchone(); con.close()
    return A.estatus_resumen(p), p
assert [a["fuente"] for a in A.ACTIVIDADES_DEFAULT] == ["manual", "diseno", "ejecucion"]
con = A.conectar(); con.execute("insert into casos(proyecto_id, orden, nombre, identificados, disenados) values (1,1,'TFS',5,5)"); con.commit(); con.close()
e, p = guardar("50", [("HU1", "40", "40")]); assert e["diseno"] == 80 and e["ejecucion"] == 100, e
assert json.loads(p["avance_json"])["ejecucion"]["identificados"] == "50"
e, _ = guardar("", [("HU1", "40", "20")]); assert e["diseno"] == 100 and e["ejecucion"] == 50, e
e, _ = guardar("10", [("HU1", "40", "20")]); assert e["diseno"] == 100  # menos identificados que Total CP: 100 %
con = A.conectar(); assert con.execute("select count(*) from casos where proyecto_id=1").fetchone()[0] == 1; con.close()  # la tabla de casos no se toca
h = c.get("/proyectos/1/avance").get_data(as_text=True)
assert "Calcular con la ejecución (sección 3)" in h and 'name="e_identificados"' in h and "Casos de prueba diseñados" not in h and "sección 4" not in h
# proyecto anterior con Diseño manual: pasa a automático una sola vez
d = json.loads(p["avance_json"]); d.pop("diseno_auto_v48", None); d["resumen"]["actividades"][1]["fuente"] = "manual"
con = A.conectar(); con.execute("update proyectos set avance_json=? where id=1", (json.dumps(d),)); con.commit()
p = con.execute("select * from proyectos where id=1").fetchone(); con.close()
assert A.leer_avance(p)["resumen"]["actividades"][1]["fuente"] == "diseno"
e, _ = guardar("", [("HU1", "40", "20")], {"a_fuente": ["manual", "manual", "ejecucion"], "a_avance": ["100", "70", "0"]})
assert e["diseno"] == 70  # si el usuario lo desmarca se respeta
# Excel SGMP: los ID reservados cuentan como identificados
if os.path.exists(ej):
    guardar("", [("HU1", "40", "20")])
    h = c.post("/proyectos/1/avance/excel", data={"archivo": (open(ej, "rb"), "SGMP.xlsx")}, content_type="multipart/form-data",
               follow_redirects=True).get_data(as_text=True)
    assert "Diseño: 3 de 4 CP identificados (75%)" in h, h[:2000]
    con = A.conectar(); p = con.execute("select * from proyectos where id=1").fetchone(); con.close()
    assert A.estatus_resumen(p)["diseno"] == 75

# ---- Enlace de SharePoint ----
h = c.get("/proyectos/1/avance").get_data(as_text=True)
assert "consultar el enlace de SharePoint" in h and "Pega aquí el enlace de SharePoint" in h
base_l = {"l_presente": "1", "l_mostrar": "1", "l_texto": A.ENLACES_DEFAULT, "recordatorio": ""}
guardar("", [("HU1", "40", "20")], dict(base_l, l_url=["http://tfs/x", "", ""]))
import html as H
correo = H.unescape(c.get("/proyectos/1/correo.html").get_data(as_text=True))
assert "http://tfs/x" in correo and "SharePoint" not in correo
guardar("", [("HU1", "40", "20")], dict(base_l, l_url=["http://tfs/x", "", "https://imss.sharepoint.com/sites/QA/SIREP"]))
correo = H.unescape(c.get("/proyectos/1/correo.html").get_data(as_text=True))
assert "consultar el enlace de SharePoint" in correo and "https://imss.sharepoint.com/sites/QA/SIREP" in correo
h = c.get("/proyectos/1/avance").get_data(as_text=True); assert h.count("consultar el enlace de SharePoint") == 1
print("test_v48 OK")
