"""v4.13: reglas de negocio que no tenían prueba propia (matriz docs/qa/matriz-cobertura-v4.13.md).

RN-02 a RN-05 (cálculo de la ejecución), RN-11 y RN-12 (cuándo toca enviar), RN-21 (credenciales fuera
de la base) y RN-23 (el correo solo lleva estilos en línea). Datos ficticios; no envía nada.
"""
import json, os, sqlite3, sys, tempfile
from datetime import datetime

os.environ["ESTATUS_DB"] = os.path.join(tempfile.mkdtemp(), "e.db")
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import app as A  # noqa: E402

A.app.testing = True
A.ADJUNTOS = os.path.join(tempfile.mkdtemp(), "adj"); A.SALIDA = os.path.join(tempfile.mkdtemp(), "sal")


def avance(filas, modo="promedio", identificados=""):
    p = {"avance_json": json.dumps({"ejecucion": {"mostrar": True, "modo_total": modo, "filas": filas,
                                                  "identificados": identificados}})}
    return A.calcular_avance(p)["ejecucion"]


# --- RN-02: % por fila = min(100, round((E + F) × 100 / Total))
e = avance([{"nombre": "HU001", "total": 3, "exitosos": 1, "fallidos": 1}])
assert e["filas"][0]["pct"] == 67, e["filas"][0]                      # 2/3 = 66.7 → 67
e = avance([{"nombre": "HU002", "total": 2, "exitosos": 3, "fallidos": 1}])
assert e["filas"][0]["pct"] == 100                                     # nunca pasa de 100
e = avance([{"nombre": "HU003", "total": 0, "exitosos": 0, "fallidos": 0}])
assert e["filas"][0]["pct"] == 0                                       # sin total no divide entre cero

# --- RN-03: Pendientes vacíos = max(0, Total − E − F); capturados se respetan
e = avance([{"nombre": "HU004", "total": 10, "exitosos": 4, "fallidos": 1, "pendientes": ""}])
assert e["filas"][0]["pendientes"] == 5
e = avance([{"nombre": "HU005", "total": 3, "exitosos": 3, "fallidos": 2, "pendientes": ""}])
assert e["filas"][0]["pendientes"] == 0                                # nunca negativo
e = avance([{"nombre": "HU006", "total": 10, "exitosos": 4, "fallidos": 1, "pendientes": "2"}])
assert e["filas"][0]["pendientes"] == 2

# --- RN-04: total «promedio» de filas con total, o «cp» = Σ(E+F)/ΣTotal
filas = [{"nombre": "A", "total": 10, "exitosos": 10, "fallidos": 0},   # 100 %
         {"nombre": "B", "total": 30, "exitosos": 6, "fallidos": 0},    # 20 %
         {"nombre": "C", "total": 0, "exitosos": 0, "fallidos": 0}]     # no cuenta en el promedio
assert avance(filas)["tot"]["pct"] == 60                               # (100 + 20) / 2
assert avance(filas, modo="cp")["tot"]["pct"] == 40                    # 16 / 40

# --- RN-05: % Diseño = min(100, TotalCP × 100 / max(identificados, TotalCP)), 2 decimales
t = avance([{"nombre": "A", "total": 20, "exitosos": 0, "fallidos": 0}], identificados="30")["tot"]
assert (t["identificados"], t["diseno"]) == (30, 66.67), t
t = avance([{"nombre": "A", "total": 40, "exitosos": 0, "fallidos": 0}], identificados="30")["tot"]
assert (t["identificados"], t["diseno"]) == (40, 100.0), t             # identificados nunca menor al total

# --- RN-11 y RN-12: una vez por día programado, desde la hora; si pasa el día, ya no
p = {"activo": 1, "dias_envio": "3", "hora_envio": "18:00", "ultimo_envio": None}   # jueves 18:00
jue_antes, jue_hora, jue_noche = datetime(2026, 12, 17, 17, 59), datetime(2026, 12, 17, 18, 0), datetime(2026, 12, 17, 22, 30)
vie = datetime(2026, 12, 18, 9, 0)
assert jue_antes.weekday() == 3
assert not A.toca_enviar(p, jue_antes)
assert A.toca_enviar(p, jue_hora)
assert A.toca_enviar(p, jue_noche)                                     # PC encendida tarde el mismo día: envía
assert not A.toca_enviar(p, vie)                                       # pasó el día: no envía
assert not A.toca_enviar(dict(p, ultimo_envio="2026-12-17"), jue_noche)  # ya se envió hoy
assert not A.toca_enviar(dict(p, activo=0), jue_hora)                  # pausado

# --- RN-21: una base anterior a la 4.13 pierde las columnas de credenciales al migrar
vieja = os.path.join(tempfile.mkdtemp(), "vieja.db")
c = sqlite3.connect(vieja)
c.execute("CREATE TABLE usuarios (id INTEGER PRIMARY KEY AUTOINCREMENT, nombre TEXT NOT NULL, correo TEXT NOT NULL,"
          " smtp_usuario TEXT, smtp_password TEXT, firma TEXT, tfs_pat TEXT)")
c.execute("INSERT INTO usuarios(nombre, correo, smtp_password, tfs_pat) VALUES ('Prueba (demo)', 'p@ejemplo.mx', 'x', 'y')")
c.commit(); c.close()
actual = A.DB_PATH
A.DB_PATH = vieja
try:
    A.inicializar_db()
finally:
    A.DB_PATH = actual
c = sqlite3.connect(vieja)
cols = [r[1] for r in c.execute("PRAGMA table_info(usuarios)")]
assert not {"smtp_usuario", "smtp_password", "tfs_pat"} & set(cols), cols
assert c.execute("SELECT nombre FROM usuarios").fetchone()[0] == "Prueba (demo)"   # los datos se conservan
assert not c.execute("SELECT 1 FROM config WHERE clave LIKE 'smtp%'").fetchone()
c.close()
assert any(f.startswith("vieja.respaldo-") for f in os.listdir(os.path.dirname(vieja)))  # respaldo antes de migrar

# --- RN-23: el correo no depende de hojas de estilo (Outlook las ignora)
con = A.conectar()
A.crear_cuenta(con, "ana", "Ana (demo)", "ana@ejemplo.mx", "operativo", "Ana" + str(os.getpid()) + "x9")
uid = con.execute("INSERT INTO usuarios(nombre, correo, firma) VALUES ('Ana (demo)', 'ana@ejemplo.mx', 'Ana')").lastrowid
con.execute("INSERT INTO proyectos(usuario_id, nombre, para) VALUES (?, 'Proyecto (demo)', 'pm@ejemplo.mx')", (uid,))
con.commit()
with A.app.test_request_context():
    d = A.datos_correo(con, 1)
con.close()
h = d["html"].lower()
assert "<link" not in h and "<style" not in h and "style=" in h, "el correo debe llevar solo estilos en línea"

print("test_v413_reglas: OK")
