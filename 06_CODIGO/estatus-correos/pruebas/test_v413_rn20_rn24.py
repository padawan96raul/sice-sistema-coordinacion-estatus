"""v4.13: las dos reglas que quedaban sin prueba en la matriz (docs/qa/matriz-cobertura-v4.13.md).

RN-20: el servidor solo escucha en 127.0.0.1, aunque alguien defina ESTATUS_HOST.
RN-24: el sistema usa el tema IMSS (tema-imss.css) cargado al final y el tema no agrega textos.
Datos ficticios; no envía nada.
"""
import os, re, socket, subprocess, sys, tempfile, time, urllib.request

AQUI = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
os.environ["ESTATUS_DB"] = os.path.join(tempfile.mkdtemp(), "e.db")
sys.path.insert(0, AQUI)
import app as A  # noqa: E402

A.app.testing = True

# --- RN-20 (1): direccion_escucha() devuelve 127.0.0.1 con o sin ESTATUS_HOST
for valor in (None, "0.0.0.0", "192.168.1.10", "127.0.0.1"):
    if valor is None:
        os.environ.pop("ESTATUS_HOST", None)
    else:
        os.environ["ESTATUS_HOST"] = valor
    assert A.direccion_escucha() == "127.0.0.1", valor
os.environ.pop("ESTATUS_HOST", None)

# --- RN-20 (2): en el código, el único app.run usa esa dirección y nadie más lee ESTATUS_HOST
fuente = open(os.path.join(AQUI, "app.py"), encoding="utf-8").read()
assert fuente.count("app.run(") == 1, "debe haber un solo app.run"
assert "app.run(host=host," in fuente and "host = direccion_escucha()" in fuente
assert fuente.count('os.environ.get("ESTATUS_HOST")') == 1  # solo dentro de direccion_escucha, para avisar


# --- RN-20 (3): arrancado de verdad con ESTATUS_HOST=0.0.0.0, no responde en la IP de la red
def puerto_libre():
    s = socket.socket(); s.bind(("127.0.0.1", 0)); p = s.getsockname()[1]; s.close(); return p


def ip_de_la_red():
    """IP no local de esta PC, sin mandar tráfico (UDP no conecta). None si no hay red."""
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("10.255.255.255", 1)); ip = s.getsockname()[0]
    except OSError:
        ip = None
    finally:
        s.close()
    return None if not ip or ip.startswith("127.") else ip


def responde(host, puerto):
    try:
        with socket.create_connection((host, puerto), timeout=1):
            return True
    except OSError:
        return False


puerto = puerto_libre()
entorno = dict(os.environ, ESTATUS_HOST="0.0.0.0", ESTATUS_PUERTO=str(puerto), ESTATUS_NO_NAVEGADOR="1",
               ESTATUS_DB=os.path.join(tempfile.mkdtemp(), "srv.db"), PYTHONIOENCODING="utf-8")
entorno.pop("ESTATUS_DEMO", None)
srv = subprocess.Popen([sys.executable, "app.py"], cwd=AQUI, env=entorno,
                       stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
try:
    for _ in range(60):
        if responde("127.0.0.1", puerto):
            break
        time.sleep(0.25)
    assert responde("127.0.0.1", puerto), "el servidor no arrancó en 127.0.0.1"
    urllib.request.urlopen(f"http://127.0.0.1:{puerto}/login", timeout=5).read()
    red = ip_de_la_red()
    if red:
        assert not responde(red, puerto), f"RN-20: el servidor responde en {red}"
    else:
        print("RN-20: esta PC no tiene IP de red; se comprobó solo 127.0.0.1")
finally:
    srv.terminate()
    salida = srv.communicate(timeout=10)[0].decode("utf-8", "replace")
assert "ESTATUS_HOST=0.0.0.0 se ignora" in salida, salida[-500:]

# --- RN-24 (1): toda pantalla hereda de base.html (los correos no: llevan estilos en línea, RN-23)
plantillas = os.path.join(AQUI, "templates")
for nombre in sorted(os.listdir(plantillas)):
    if not nombre.endswith(".html") or nombre.startswith("_") or nombre in ("base.html", "correo.html",
                                                                             "correo_equipo.html"):
        continue
    texto = open(os.path.join(plantillas, nombre), encoding="utf-8").read()
    assert re.search(r"\{%\s*extends\s+['\"]base\.html['\"]", texto), f"RN-24: {nombre} no usa base.html"

# --- RN-24 (2): en la página servida, tema-imss.css es la última hoja de estilo
html = A.app.test_client().get("/login", follow_redirects=True).get_data(as_text=True)  # base nueva: va a /primera-cuenta
hojas = re.findall(r'<link[^>]+rel="stylesheet"[^>]+href="([^"]+)"', html)
assert hojas and "tema-imss.css" in hojas[-1], hojas

# --- RN-24 (3): el tema no cambia textos; solo se permiten estos content
tema = open(os.path.join(AQUI, "static", "css", "tema-imss.css"), encoding="utf-8").read()
permitidos = {'""', '"IMSS"', 'var(--app,"QA")', "attr(data-tip)"}
# (?<![-\w]) evita justify-content y align-content
usados = {c.strip() for c in re.findall(r"(?<![-\w])content:([^;}]+)", tema)}
assert usados <= permitidos, f"RN-24: el tema agrega textos: {usados - permitidos}"

print("RN-20 y RN-24: OK")
