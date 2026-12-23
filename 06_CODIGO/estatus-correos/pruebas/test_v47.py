"""v4.7: limpiar el estatus y los datos de TFS de un proyecto, con respaldo para deshacer."""
import os, sys, tempfile, json
os.environ["ESTATUS_DB"] = os.path.join(tempfile.mkdtemp(), "e.db")
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import app as A
A.app.testing = True
A.ADJUNTOS = os.path.join(tempfile.mkdtemp(), "adj"); os.makedirs(A.ADJUNTOS)
c = A.cliente_interno("operativo")
c.post("/usuarios/nuevo", data={"nombre": "Usuario Uno", "correo": "r@x.mx"})
c.post("/proyectos/nuevo", data={"usuario_id": "1", "nombre": "Citas", "para": "pm@x.mx", "dias_envio": "0", "hora_envio": "23:59", "activo": "1",
                                 "tfs_enlace": "http://tfs/x", "tfs_dashboards": "Sprint | http://tfs/x/_dashboards"})
c.post("/proyectos/1/avance", data={"t_presente": "1", "c_presente": "1", "titulo": "Sprint 2", "t_desc": ["Diseño"], "t_estado": ["Concluido"],
       "t_obs": [""], "t_origen": ["manual"], "t_tfsid": [""], "t_rec": ["0"], "c_nombre": ["Login"], "c_ident": ["10"], "c_dis": ["5"],
       "c_origen": ["manual"], "a_nombre": ["Análisis", "Diseño", "Ejecución"], "a_avance": ["100", "50", "0"], "a_peso": ["10", "30", "60"],
       "a_fuente": ["manual", "manual", "ejecucion"], "e_nombre": ["HU1"], "e_total": ["10"], "e_exitosos": ["5"], "e_fallidos": ["1"],
       "e_pendientes": [""], "e_obs": [""], "nota": "Nota X"})
con = A.conectar()
con.execute("insert into tfs_items(proyecto_id,tipo,tfs_id,titulo,estado) values (1,'hallazgo',7,'Falla','Active')")
con.execute("insert into tareas(proyecto_id,orden,descripcion,estado,origen,tfs_id) values (1,9,'Tarea TFS','Active','tfs',55)")
con.execute("update proyectos set tfs_ultima_sync='2026-12-08 10:00', tfs_imagen='proyecto_1_tfs.png' where id=1"); con.commit(); con.close()
open(os.path.join(A.ADJUNTOS, "proyecto_1_tfs.png"), "wb").write(b"png1"); open(A.ruta_dashboard(1, 0), "wb").write(b"png2")
assert "Limpiar estatus" in c.get("/proyectos/1/avance").get_data(as_text=True)
assert "Eliminar datos de TFS" in c.get("/proyectos/1/importar").get_data(as_text=True)
def estado():
    con = A.conectar(); p = con.execute("select * from proyectos where id=1").fetchone()
    r = dict(av=p["avance_json"], nota=p["nota"], tareas=con.execute("select count(*) from tareas").fetchone()[0],
             casos=con.execute("select count(*) from casos").fetchone()[0], items=con.execute("select count(*) from tfs_items").fetchone()[0],
             img=p["tfs_imagen"], sync=p["tfs_ultima_sync"], enlace=p["tfs_enlace"], dash=p["tfs_dashboards"])
    con.close(); return r
antes = estado()
# limpiar estatus
h = c.post("/proyectos/1/limpiar/estatus", follow_redirects=True).get_data(as_text=True)
e = estado(); assert e["av"] is None and not e["nota"] and e["tareas"] == 0 and e["casos"] == 0 and e["items"] == 1 and e["enlace"] == "http://tfs/x"
assert "Deshacer" in h and "Se limpió el estatus" in h
con = A.conectar(); p = con.execute("select * from proyectos where id=1").fetchone(); con.close()
assert A.estatus_resumen(p)["capturado"] is False
rid = A.conectar().execute("select max(id) from respaldos").fetchone()[0]
c.post(f"/proyectos/1/deshacer/{rid}")
assert estado() == antes
# limpiar TFS (sin y con configuración)
h = c.post("/proyectos/1/limpiar/tfs", follow_redirects=True).get_data(as_text=True)
e = estado(); assert e["items"] == 0 and e["img"] is None and e["sync"] is None and e["tareas"] == 1 and e["av"] == antes["av"] and e["enlace"] == "http://tfs/x"
assert not os.path.exists(A.ruta_dashboard(1, 0)) and "Deshacer" in h
rid = A.conectar().execute("select max(id) from respaldos").fetchone()[0]
c.post(f"/proyectos/1/deshacer/{rid}")
assert estado() == antes and open(A.ruta_dashboard(1, 0), "rb").read() == b"png2"
c.post("/proyectos/1/limpiar/tfs", data={"config": "1"})
e = estado(); assert e["enlace"] is None and e["dash"] is None and e["items"] == 0
assert c.post("/proyectos/1/limpiar/otra").status_code == 404 and c.post("/proyectos/9/limpiar/tfs").status_code == 404
assert c.post("/proyectos/1/deshacer/999", follow_redirects=True).status_code == 200
print("V47 OK")
