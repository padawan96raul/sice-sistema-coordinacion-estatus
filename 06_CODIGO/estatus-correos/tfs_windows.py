"""
Acceso a TFS con el usuario de Windows de este equipo (sin token).

TFS en la red institucional usa autenticación integrada de Windows: si puedes abrir
TFS en el navegador, el sistema también puede, usando tus mismas credenciales.

- obtener(url): descarga una página/API con tus credenciales (PowerShell -UseDefaultCredentials).
- ClienteTFSWindows: el cliente de consultas de tfs.py, pero autenticado con tu usuario.
- partes_url(url): saca colección, proyecto y GUID de consulta de una URL de TFS.
- capturar_dashboard(url, png): abre el dashboard en Edge/Chrome invisible y guarda una imagen.
"""
import base64
import json
import os
import re
import subprocess
import tempfile
import urllib.parse

from tfs import GUID, ClienteTFS, ErrorTFS

GUID_EN_TEXTO = re.compile(r"[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

NAVEGADORES = [
    r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
    r"C:\Program Files\Microsoft\Edge\Application\msedge.exe",
    r"C:\Program Files\Google\Chrome\Application\chrome.exe",
    r"C:\Program Files (x86)\Google\Chrome\Application\chrome.exe",
]

_SCRIPT_OBTENER = r"""
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$d = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('__DATOS__')) | ConvertFrom-Json
try { [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12 -bor [Net.SecurityProtocolType]::Tls11 -bor [Net.SecurityProtocolType]::Tls } catch {}
$p = @{ Uri = [string]$d.url; Method = [string]$d.metodo; UseDefaultCredentials = $true; UseBasicParsing = $true; TimeoutSec = [int]$d.espera }
$p.Headers = @{ Accept = 'application/json' }
if ($d.cuerpo) { $p.Body = [Text.Encoding]::UTF8.GetBytes([string]$d.cuerpo); $p.ContentType = 'application/json' }
try {
  $r = Invoke-WebRequest @p
  $b = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes([string]$r.Content))
  '@@TFS@@' + (@{ estado = [int]$r.StatusCode; cuerpo = $b } | ConvertTo-Json -Compress)
} catch {
  $codigo = 0
  try { $codigo = [int]$_.Exception.Response.StatusCode } catch {}
  '@@TFS@@' + (@{ estado = $codigo; error = $_.Exception.Message } | ConvertTo-Json -Compress)
}
"""


def _powershell(script, timeout):
    if os.name != "nt":
        raise ErrorTFS("La conexión con TFS usando tu usuario de Windows solo funciona en Windows.")
    cod = base64.b64encode(script.encode("utf-16-le")).decode("ascii")
    try:
        r = subprocess.run(["powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", cod],
                           capture_output=True, timeout=timeout,
                           creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    except FileNotFoundError:
        raise ErrorTFS("No se encontró PowerShell en este equipo.") from None
    except subprocess.TimeoutExpired:
        raise ErrorTFS("TFS tardó demasiado en responder.") from None
    return r.stdout.decode("utf-8", "replace"), r.stderr.decode("utf-8", "replace")


def obtener(url, metodo="GET", cuerpo=None, espera=60):
    """Devuelve (estado_http, texto) usando las credenciales de Windows del usuario."""
    datos = base64.b64encode(json.dumps({"url": url, "metodo": metodo, "espera": espera,
                                          "cuerpo": json.dumps(cuerpo) if cuerpo is not None else ""}
                                         ).encode("utf-8")).decode("ascii")
    salida, err = _powershell(_SCRIPT_OBTENER.replace("__DATOS__", datos), espera + 20)
    if "@@TFS@@" not in salida:
        raise ErrorTFS("No se pudo conectar con TFS. " + (err.strip().splitlines() or [""])[-1][:200])
    res = json.loads(salida.split("@@TFS@@", 1)[1].strip().splitlines()[0])
    if res.get("error") and not res.get("estado"):
        raise ErrorTFS(f"No se pudo conectar con TFS: {res['error'][:200]}")
    texto = base64.b64decode(res["cuerpo"]).decode("utf-8", "replace") if res.get("cuerpo") else ""
    return int(res.get("estado") or 0), texto


def mensaje_estado(estado):
    if estado in (401, 403):
        return ("TFS no aceptó tu usuario de Windows (sin permiso). Verifica que puedas abrir esa página "
                "en tu navegador sin escribir contraseña.")
    if estado == 404:
        return "TFS no encontró esa dirección (404). Revisa la URL."
    return f"TFS respondió con el código {estado}."


class ClienteTFSWindows(ClienteTFS):
    """Mismas consultas que ClienteTFS, autenticadas con el usuario de Windows."""

    def __init__(self, url, api="1.0", timeout=60):
        super().__init__(url, "", api=api, timeout=timeout)

    def _req(self, metodo, ruta, cuerpo=None):
        url = ruta if ruta.startswith("http") else self.url + ruta
        estado, texto = obtener(url, metodo, cuerpo, espera=self.timeout)
        if estado >= 400 or estado == 0:
            raise ErrorTFS(mensaje_estado(estado))
        if texto.lstrip().startswith("<"):
            raise ErrorTFS("TFS devolvió una página web en lugar de datos. Revisa la URL de la consulta.")
        try:
            return json.loads(texto)
        except ValueError:
            raise ErrorTFS("Respuesta de TFS no válida.") from None


def partes_url(url):
    """http://servidor:8080/tfs/Coleccion/Proyecto/_queries/query/<guid>/ ->
    ('http://servidor:8080/tfs/Coleccion', 'Proyecto', '<guid>')."""
    u = urllib.parse.urlparse((url or "").strip())
    if not u.scheme or not u.netloc:
        raise ErrorTFS("La dirección de TFS debe empezar con http:// o https://")
    segs = [urllib.parse.unquote(s) for s in u.path.split("/") if s]
    i = 1 if segs and segs[0].lower() == "tfs" else 0
    if len(segs) < i + 2 or segs[i + 1].startswith("_"):
        raise ErrorTFS("No encuentro la colección y el proyecto en la dirección de TFS "
                       "(se espera …/tfs/Colección/Proyecto/…).")
    coleccion = f"{u.scheme}://{u.netloc}/" + "/".join(segs[:i + 1])
    proyecto = segs[i + 1]
    guid = ""
    for parte in segs[i + 2:] + [v for vs in urllib.parse.parse_qs(u.query).values() for v in vs]:
        m = GUID_EN_TEXTO.search(parte)
        if m:
            guid = m.group(0)
            break
    return coleccion, proyecto, guid


def consultar_url(url_consulta, api="1.0"):
    """Lee los work items de una consulta guardada de TFS a partir de su URL."""
    coleccion, proyecto, guid = partes_url(url_consulta)
    if not guid or not GUID.match(guid):
        raise ErrorTFS("La URL de la consulta no trae el identificador de la consulta. Abre la consulta "
                       "guardada en TFS y copia la dirección (…/_queries/query/xxxxxxxx-…).")
    return ClienteTFSWindows(coleccion, api=api).consultar(proyecto, guid), coleccion, proyecto


def buscar_navegador():
    for ruta in NAVEGADORES:
        if os.path.exists(ruta):
            return ruta
    return None


# ---------------------------------------------------------------------------
# Captura con el protocolo DevTools: espera a que TFS termine de cargar las gráficas
# ---------------------------------------------------------------------------
import socket
import struct
import time
import urllib.request


class _WS:
    """Cliente WebSocket mínimo (solo lo necesario para DevTools)."""

    def __init__(self, url, timeout=30):
        u = urllib.parse.urlparse(url)
        self.s = socket.create_connection((u.hostname, u.port), timeout=timeout)
        clave = base64.b64encode(os.urandom(16)).decode()
        self.s.sendall((f"GET {u.path} HTTP/1.1\r\nHost: {u.hostname}:{u.port}\r\nUpgrade: websocket\r\n"
                        f"Connection: Upgrade\r\nSec-WebSocket-Key: {clave}\r\nSec-WebSocket-Version: 13\r\n\r\n").encode())
        resp = b""
        while b"\r\n\r\n" not in resp:
            trozo = self.s.recv(4096)
            if not trozo:
                raise ErrorTFS("El navegador cerró la conexión de captura.")
            resp += trozo
        if b" 101 " not in resp.split(b"\r\n", 1)[0]:
            raise ErrorTFS("El navegador no aceptó la conexión de captura.")
        self.buf = resp.split(b"\r\n\r\n", 1)[1]
        self.n = 0

    def _leer(self, n):
        while len(self.buf) < n:
            trozo = self.s.recv(65536)
            if not trozo:
                raise ErrorTFS("El navegador cerró la conexión de captura.")
            self.buf += trozo
        d, self.buf = self.buf[:n], self.buf[n:]
        return d

    def enviar(self, metodo, params=None):
        self.n += 1
        datos = json.dumps({"id": self.n, "method": metodo, "params": params or {}}).encode()
        mascara = os.urandom(4)
        cab = bytes([0x81])
        ln = len(datos)
        if ln < 126:
            cab += bytes([0x80 | ln])
        elif ln < 65536:
            cab += bytes([0x80 | 126]) + struct.pack(">H", ln)
        else:
            cab += bytes([0x80 | 127]) + struct.pack(">Q", ln)
        self.s.sendall(cab + mascara + bytes(b ^ mascara[i % 4] for i, b in enumerate(datos)))
        return self.n

    def recibir(self):
        mensaje = b""
        while True:
            b1, b2 = self._leer(2)
            ln = b2 & 0x7F
            if ln == 126:
                ln = struct.unpack(">H", self._leer(2))[0]
            elif ln == 127:
                ln = struct.unpack(">Q", self._leer(8))[0]
            datos = self._leer(ln)
            op = b1 & 0x0F
            if op == 8:
                raise ErrorTFS("El navegador cerró la conexión de captura.")
            if op in (0, 1, 2):
                mensaje += datos
                if b1 & 0x80:
                    return json.loads(mensaje.decode("utf-8", "replace"))

    def llamar(self, metodo, params=None, eventos=None, espera=60):
        ident = self.enviar(metodo, params)
        limite = time.time() + espera
        while time.time() < limite:
            m = self.recibir()
            if m.get("id") == ident:
                if "error" in m:
                    raise ErrorTFS(f"Captura: {m['error'].get('message')}")
                return m.get("result", {})
            if eventos is not None and "method" in m:
                eventos(m)
        raise ErrorTFS("El navegador tardó demasiado en responder.")


_JS_AREA = r"""(() => {
  const sel = '.widget, .grid-cell, [class*="widget-container"], [class*="dashboard-grid"] > *';
  const els = [...document.querySelectorAll(sel)].filter(e => { const r = e.getBoundingClientRect(); return r.width > 40 && r.height > 40; });
  const cargando = document.querySelectorAll('[class*="loading"], [class*="shimmer"], [class*="placeholder"], .status-indicator').length;
  if (!els.length) return JSON.stringify({ancho: 0, alto: 0, cargando});
  let r = 0, b = 0, t = 1e9, l = 1e9;
  els.forEach(e => { const x = e.getBoundingClientRect(); r = Math.max(r, x.right); b = Math.max(b, x.bottom); t = Math.min(t, x.top); l = Math.min(l, x.left); });
  return JSON.stringify({ancho: Math.ceil(r + 16), alto: Math.ceil(b + 16), cargando});
})()"""


def _puerto_libre():
    with socket.socket() as so:
        so.bind(("127.0.0.1", 0))
        return so.getsockname()[1]


def _captura_devtools(nav, url, destino, ancho, alto, espera_s, host, perfil):
    puerto = _puerto_libre()
    cmd = [nav, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--no-first-run",
           "--no-default-browser-check", f"--user-data-dir={perfil}", f"--remote-debugging-port={puerto}",
           "--remote-allow-origins=*", f"--auth-server-allowlist={host}", f"--auth-server-whitelist={host}",
           f"--window-size={ancho},{alto}", "about:blank"]
    proc = subprocess.Popen(cmd, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    try:
        ws_url, limite = None, time.time() + 30
        while time.time() < limite and not ws_url:
            try:
                with urllib.request.urlopen(f"http://127.0.0.1:{puerto}/json/list", timeout=3) as r:
                    paginas = [p for p in json.loads(r.read()) if p.get("type") == "page"]
                ws_url = paginas[0]["webSocketDebuggerUrl"] if paginas else None
            except OSError:
                time.sleep(0.5)
        if not ws_url:
            raise ErrorTFS("No se pudo iniciar el navegador para la captura.")
        ws = _WS(ws_url)
        pendientes, ultimo = set(), [time.time()]

        def evento(m):
            met, p = m["method"], m.get("params", {})
            if met == "Network.requestWillBeSent":
                pendientes.add(p.get("requestId"))
                ultimo[0] = time.time()
            elif met in ("Network.loadingFinished", "Network.loadingFailed"):
                pendientes.discard(p.get("requestId"))
                ultimo[0] = time.time()

        ws.llamar("Network.enable", eventos=evento)
        ws.llamar("Page.enable", eventos=evento)
        ws.llamar("Page.navigate", {"url": url}, eventos=evento)
        inicio = time.time()
        area = {}
        while time.time() - inicio < espera_s + 60:
            ws.s.settimeout(1)
            try:
                while True:
                    m = ws.recibir()
                    if "method" in m:
                        evento(m)
            except (socket.timeout, TimeoutError):
                pass
            ws.s.settimeout(30)
            quieto = time.time() - ultimo[0]
            if time.time() - inicio >= 8 and quieto >= 3:
                res = ws.llamar("Runtime.evaluate", {"expression": _JS_AREA, "returnByValue": True}, eventos=evento)
                area = json.loads(res.get("result", {}).get("value") or "{}")
                if area.get("alto") and (not area.get("cargando") or time.time() - inicio >= espera_s):
                    break
        time.sleep(1.5)  # animaciones de las gráficas
        params = {"format": "png"}
        if area.get("ancho") and area.get("alto"):
            params["clip"] = {"x": 0, "y": 0, "width": min(area["ancho"], ancho), "height": min(area["alto"], alto),
                              "scale": 1}
        res = ws.llamar("Page.captureScreenshot", params, eventos=evento, espera=60)
        with open(destino, "wb") as fh:
            fh.write(base64.b64decode(res["data"]))
        try:
            ws.enviar("Browser.close")
        except OSError:
            pass
    finally:
        try:
            proc.wait(timeout=10)
        except subprocess.TimeoutExpired:
            proc.kill()


def capturar_dashboard(url, destino_png, ancho=1600, alto=1800, espera_s=25):
    """Abre la URL en Edge/Chrome invisible (con tu usuario de Windows) y guarda una imagen PNG."""
    if os.name != "nt":
        raise ErrorTFS("La captura de dashboards de TFS solo funciona en Windows.")
    nav = buscar_navegador()
    if not nav:
        raise ErrorTFS("No encontré Microsoft Edge ni Google Chrome en este equipo.")
    estado, _ = obtener(url, espera=45)
    if estado >= 400 or estado == 0:
        raise ErrorTFS(mensaje_estado(estado))
    host = urllib.parse.urlparse(url).hostname or "*"
    perfil = os.path.join(tempfile.gettempdir(), "estatus-correos-tfs")
    os.makedirs(os.path.dirname(os.path.abspath(destino_png)), exist_ok=True)
    tmp = destino_png + ".tmp.png"
    if os.path.exists(tmp):
        os.remove(tmp)
    try:
        _captura_devtools(nav, url, tmp, ancho, alto, max(espera_s, 30), host, perfil)
        if os.path.exists(tmp) and os.path.getsize(tmp) > 5000:
            os.replace(tmp, destino_png)
            return destino_png
    except (ErrorTFS, OSError, ValueError, KeyError):
        pass  # se intenta el método simple
    cmd = [nav, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--no-first-run",
           "--no-default-browser-check", f"--user-data-dir={perfil}",
           f"--auth-server-allowlist={host}", f"--auth-server-whitelist={host}",
           f"--window-size={ancho},{alto}", f"--virtual-time-budget={espera_s * 1000}",
           f"--screenshot={tmp}", url]
    try:
        subprocess.run(cmd, capture_output=True, timeout=espera_s + 90,
                       creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    except subprocess.TimeoutExpired:
        raise ErrorTFS("El dashboard tardó demasiado en cargar.") from None
    if not os.path.exists(tmp) or os.path.getsize(tmp) < 5000:
        raise ErrorTFS("No se pudo tomar la imagen del dashboard.")
    os.replace(tmp, destino_png)
    return destino_png
