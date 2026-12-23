"""v4.10: horario de dailys con lista, días de la daily, búsqueda en calendario de Outlook/Teams, jueves por omisión."""
import os, sys, tempfile, html
os.environ["ESTATUS_DB"] = os.path.join(tempfile.mkdtemp(), "e.db")
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import app as A, outlook
A.app.testing = True
c = A.cliente_interno("operativo")
c.post("/usuarios/nuevo", data={"nombre": "Usuario Uno", "correo": "r@x.mx"})
# formulario nuevo: jueves marcado por omisión, daily L-V 10:00-10:30
h = c.get("/proyectos/nuevo").get_data(as_text=True)
assert 'name="dias_envio" value="3" checked' in h and 'name="dias_envio" value="4" >' in h.replace("  ", " ")
assert 'id="daily-ini"' in h and 'Buscar en Teams' in h and h.count('name="dias_daily"') == 5
base = {"usuario_id": "1", "nombre": "SIREP", "para": "pm@x.mx", "hora_envio": "18:00", "activo": "1"}
c.post("/proyectos/nuevo", data=dict(base, dias_envio=["3"], horario="11:00 AM - 11:30 AM", dias_daily_presente="1", dias_daily=["0", "2", "4"]))
con = A.conectar(); p = con.execute("select * from proyectos where id=1").fetchone(); con.close()
assert p["horario"] == "11:00 AM - 11:30 AM" and p["dias_daily"] == "0,2,4" and p["dias_envio"] == "3"
# el formulario de edición preselecciona la lista
h = c.get("/proyectos/1/editar").get_data(as_text=True)
assert '<option value="11:00" selected>11:00 AM</option>' in h and '<option value="11:30" selected>11:30 AM</option>' in h
assert 'name="dias_daily" value="2" checked' in h and 'name="dias_daily" value="1" >' in h.replace("  ", " ")
# formato anterior escrito a mano se reconoce; uno no reconocible queda como texto libre
for txt, ok in [("11:00 AM- 11:30 AM", True), ("10:00 a 10:30", True), ("Por definir", False)]:
    c.post("/proyectos/1/editar", data=dict(base, dias_envio=["3"], horario=txt))
    h = c.get("/proyectos/1/editar").get_data(as_text=True)
    i = h.index('id="horario"'); assert ('hidden>' in h[i:i + 160]) == ok and html.escape(txt) in h[i:i + 80], txt
# guardar sin el campo de días de daily (otras pantallas) conserva lo que había
con = A.conectar(); assert con.execute("select dias_daily from proyectos where id=1").fetchone()[0] == "0,2,4"; con.close()
# marcador en el correo
c.post("/proyectos/1/editar", data=dict(base, dias_envio=["3"], horario="11:00 AM - 11:30 AM", dias_daily_presente="1",
                                        dias_daily=["0", "1", "2", "3", "4"], t_presente="1",
                                        t_desc="Asistencia a Dailys toda la semana", t_estado="Concluido",
                                        t_obs="{dias_daily}\nHorario de {horario}", t_origen="manual", t_tfsid="", t_rec="1"))
correo = html.unescape(c.get("/proyectos/1/correo.html").get_data(as_text=True))
assert "De lunes a viernes" in correo and "Horario de 11:00 AM - 11:30 AM" in correo, correo[-3000:]
assert A.TAREAS_EJEMPLO[0][2].startswith("{dias_daily}")
# búsqueda en calendario: sin Windows avisa; con reuniones simuladas ordena la daily del proyecto primero
r = c.get("/outlook/dailys?proyecto=SIREP").get_json()
assert r["ok"] is False and "Windows" in r["error"]
falsas = [{"asunto": "Comité mensual", "inicio": "09:00", "fin": "10:00", "dias": [0], "recurrente": False, "teams": True},
          {"asunto": "Daily Agenda", "inicio": "10:00", "fin": "10:15", "dias": [0, 1, 2, 3, 4], "recurrente": True, "teams": True},
          {"asunto": "Daily SIREP QA", "inicio": "11:00", "fin": "11:30", "dias": [0, 1, 2, 3, 4], "recurrente": True, "teams": True}]
outlook.reuniones = lambda dias=14: [dict(x) for x in falsas]
r = c.get("/outlook/dailys?proyecto=SIREP").get_json()
assert r["ok"] and [x["asunto"] for x in r["reuniones"]][:2] == ["Daily SIREP QA", "Daily Agenda"]
x = r["reuniones"][0]; assert x["sugerida"] and x["horario"] == "11:00 AM - 11:30 AM" and x["dias_texto"] == "De lunes a viernes"
assert not r["reuniones"][1]["sugerida"]
print("test_v410 OK")
