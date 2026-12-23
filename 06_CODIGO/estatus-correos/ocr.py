"""
Lectura de la imagen (captura) de una consulta de TFS con el reconocimiento de
texto (OCR) que incluye Windows 10/11. No requiere instalar nada.

1) _palabras_windows(ruta): ejecuta el OCR de Windows mediante PowerShell y
   devuelve cada palabra con su posición.
2) filas_desde_palabras(palabras): reconstruye la tabla usando la posición de
   los encabezados (ID, Title, Assigned To, State, Work Item Type…).
"""
import base64
import json
import os
import re
import subprocess
import tempfile


class ErrorOCR(Exception):
    pass


_SCRIPT = r"""
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
try {
  Add-Type -AssemblyName System.Runtime.WindowsRuntime
  $asTaskGen = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
      $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and
      $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
  function Esperar($op, [Type]$tipo) {
    $t = $asTaskGen.MakeGenericMethod($tipo).Invoke($null, @($op)); $t.Wait(-1) | Out-Null; $t.Result
  }
  [Windows.Storage.StorageFile,Windows.Storage,ContentType=WindowsRuntime] | Out-Null
  [Windows.Media.Ocr.OcrEngine,Windows.Foundation,ContentType=WindowsRuntime] | Out-Null
  [Windows.Graphics.Imaging.BitmapDecoder,Windows.Graphics,ContentType=WindowsRuntime] | Out-Null
  $archivo = Esperar ([Windows.Storage.StorageFile]::GetFileFromPathAsync('__RUTA__')) ([Windows.Storage.StorageFile])
  $flujo = Esperar ($archivo.OpenAsync([Windows.Storage.FileAccessMode]::Read)) ([Windows.Storage.Streams.IRandomAccessStream])
  $dec = Esperar ([Windows.Graphics.Imaging.BitmapDecoder]::CreateAsync($flujo)) ([Windows.Graphics.Imaging.BitmapDecoder])
  $escala = 1
  if ($dec.PixelWidth -lt 1600) { $escala = 2 }
  $tr = New-Object Windows.Graphics.Imaging.BitmapTransform
  $tr.ScaledWidth = [uint32]($dec.PixelWidth * $escala); $tr.ScaledHeight = [uint32]($dec.PixelHeight * $escala)
  $tr.InterpolationMode = [Windows.Graphics.Imaging.BitmapInterpolationMode]::Fant
  $bmp = Esperar ($dec.GetSoftwareBitmapAsync([Windows.Graphics.Imaging.BitmapPixelFormat]::Bgra8,
          [Windows.Graphics.Imaging.BitmapAlphaMode]::Premultiplied, $tr,
          [Windows.Graphics.Imaging.ExifOrientationMode]::IgnoreExifOrientation,
          [Windows.Graphics.Imaging.ColorManagementMode]::DoNotColorManage)) ([Windows.Graphics.Imaging.SoftwareBitmap])
  $motor = [Windows.Media.Ocr.OcrEngine]::TryCreateFromUserProfileLanguages()
  if ($null -eq $motor) { throw 'Windows no tiene un idioma de reconocimiento de texto (OCR) instalado.' }
  $res = Esperar ($motor.RecognizeAsync($bmp)) ([Windows.Media.Ocr.OcrResult])
  $pal = New-Object System.Collections.ArrayList
  foreach ($l in $res.Lines) { foreach ($w in $l.Words) {
    [void]$pal.Add([ordered]@{ t = $w.Text; x = $w.BoundingRect.X / $escala; y = $w.BoundingRect.Y / $escala;
                               w = $w.BoundingRect.Width / $escala; h = $w.BoundingRect.Height / $escala }) } }
  '@@OCR@@' + (@{ ok = $true; palabras = $pal.ToArray() } | ConvertTo-Json -Depth 4 -Compress)
} catch {
  '@@OCR@@' + (@{ ok = $false; detalle = [string]$_.Exception.Message } | ConvertTo-Json -Compress)
}
"""


def _palabras_windows(ruta, timeout=90):
    if os.name != "nt":
        raise ErrorOCR("La lectura de imágenes usa el reconocimiento de texto de Windows.")
    script = _SCRIPT.replace("__RUTA__", os.path.abspath(ruta).replace("'", "''"))
    cod = base64.b64encode(script.encode("utf-16-le")).decode("ascii")
    try:
        r = subprocess.run(["powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", cod],
                           capture_output=True, timeout=timeout,
                           creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    except (FileNotFoundError, subprocess.TimeoutExpired) as e:
        raise ErrorOCR(f"No se pudo ejecutar el reconocimiento de texto: {type(e).__name__}") from None
    salida = r.stdout.decode("utf-8", "replace")
    if "@@OCR@@" not in salida:
        raise ErrorOCR("El reconocimiento de texto no respondió. " + r.stderr.decode("utf-8", "replace")[:300])
    res = json.loads(salida.split("@@OCR@@", 1)[1].strip())
    if not res.get("ok"):
        raise ErrorOCR(res.get("detalle") or "Error del reconocimiento de texto.")
    pal = res.get("palabras") or []
    return [pal] if isinstance(pal, dict) else pal


# --------------------------------------------------------------------------
# Reconstrucción de la tabla
# --------------------------------------------------------------------------
ENCABEZADOS = {
    "tfs_id": {"id", "ld", "1d", "il", "lo", "io"},
    "titulo": {"title", "título", "titulo"},
    "asignado": {"assigned", "asignado", "asignado a"},
    "estado": {"state", "estado"},
    "tipo": {"work", "tipo"},
    "area": {"area", "área"},
    "iteracion": {"iteration", "iteración", "iteracion"},
    "etiquetas": {"tags", "etiquetas"},
}
VIÑETAS = {"●", "•", "◦", "o", "0", "e", "·", "■", "©", "®"}


def _lineas(palabras):
    """Agrupa palabras por renglón según su posición vertical."""
    if not palabras:
        return []
    alturas = sorted(p["h"] for p in palabras if p.get("h"))
    tol = (alturas[len(alturas) // 2] if alturas else 12) * 0.6
    lineas = []
    for p in sorted(palabras, key=lambda p: p["y"] + p["h"] / 2):
        c = p["y"] + p["h"] / 2
        if lineas and abs(lineas[-1]["c"] - c) <= tol:
            lineas[-1]["p"].append(p)
            lineas[-1]["c"] = (lineas[-1]["c"] + c) / 2
        else:
            lineas.append({"c": c, "p": [p]})
    return [sorted(l["p"], key=lambda p: p["x"]) for l in lineas]


def _parecido(a, b):
    """Igual, o a una letra de distancia en palabras de 4+ letras (el OCR confunde l/i/t…)."""
    if a == b:
        return True
    if len(b) < 4 or abs(len(a) - len(b)) > 1:
        return False
    if len(a) == len(b):
        return sum(x != y for x, y in zip(a, b)) <= 1
    corta, larga = (a, b) if len(a) < len(b) else (b, a)
    return any(larga[:i] + larga[i + 1:] == corta for i in range(len(larga)))


def _limpio(t):
    return re.sub(r"[^\wáéíóúñ]", "", (t or "").lower())


def filas_desde_palabras(palabras):
    """Devuelve (filas, columnas_detectadas). Cada fila: dict con tfs_id, titulo, asignado, estado, tipo…"""
    lineas = _lineas(palabras)
    enc_i, columnas = None, []
    for i, l in enumerate(lineas):
        cols = []
        for p in l:
            k = _limpio(p["t"])
            for campo, nombres in ENCABEZADOS.items():
                if any(_parecido(k, _limpio(n)) for n in nombres) and campo not in [c[0] for c in cols]:
                    cols.append((campo, p["x"]))
        if (({"tfs_id", "titulo"} <= {c[0] for c in cols} and len(cols) >= 3) or
                ("titulo" in {c[0] for c in cols} and len(cols) >= 3 and l and re.fullmatch(r"[\w|]{1,3}", l[0]["t"]))):
            if "tfs_id" not in {c[0] for c in cols}:  # «ID» mal leído: la primera palabra del renglón es la columna ID
                cols.append(("tfs_id", l[0]["x"]))
            enc_i, columnas = i, sorted(cols, key=lambda c: c[1])
            break
    if enc_i is None:
        leido = " / ".join(" ".join(p["t"] for p in l) for l in lineas[:3])[:160]
        raise ErrorOCR("No encontré los encabezados de la tabla (ID, Title, State…) en la imagen. "
                       "Incluye la fila de encabezados en la captura." + (f" Se leyó: «{leido}»." if leido else
                                                                          " No se leyó texto."))
    margen = 6
    filas = []
    for l in lineas[enc_i + 1:]:
        celdas = {c: [] for c, _ in columnas}
        for p in l:
            col = columnas[0][0]
            for campo, x in columnas:
                if p["x"] + margen >= x:
                    col = campo
            celdas[col].append(p["t"])
        ident = re.sub(r"[Oo]", "0", "".join(celdas.get("tfs_id", [])))
        ident = re.sub(r"[lI|]", "1", ident)
        m = re.search(r"\d{3,9}", ident)
        if not m:
            continue
        def txt(campo):
            v = " ".join(celdas.get(campo, [])).strip()
            return re.sub(r"\s*(\.{2,}|…)\s*$", "", v).strip()
        truncado = any(re.search(r"(\.{2,}|…)$", t) for t in celdas.get("titulo", []))
        for campo in celdas:  # quitar «...» sueltos que TFS pone al cortar textos
            celdas[campo] = [t for t in celdas[campo] if not re.fullmatch(r"\.{2,}|…", t.strip())]
        estado = celdas.get("estado", [])
        while estado and estado[0].strip() in VIÑETAS:
            estado = estado[1:]
        filas.append({
            "tfs_id": int(m.group(0)), "titulo": txt("titulo"), "asignado": txt("asignado"),
            "estado": re.sub(r"^[●•·]\s*", "", " ".join(estado)).strip(), "tipo": txt("tipo"),
            "area": txt("area"), "iteracion": txt("iteracion"), "etiquetas": txt("etiquetas"),
            "truncado": truncado,
        })
    return filas, [c for c, _ in columnas]


def items_desde_imagen(ruta, url_base="", proyecto="", palabras=None):
    """Lee la imagen y devuelve (items normalizados, resumen)."""
    palabras = palabras if palabras is not None else _palabras_windows(ruta)
    filas, columnas = filas_desde_palabras(palabras)
    if not filas:
        raise ErrorOCR("Se leyó la imagen pero no se reconocieron filas con ID.")
    items = []
    for f in filas:
        area = f["area"]
        url = (f"{url_base.rstrip('/')}/{proyecto}/_workitems/edit/{f['tfs_id']}" if url_base and proyecto
               else (f"{url_base.rstrip('/')}/_workitems/edit/{f['tfs_id']}" if url_base else ""))
        items.append({"tfs_id": f["tfs_id"], "ref": str(f["tfs_id"]), "titulo": f["titulo"] or f"#{f['tfs_id']}",
                      "tipo": f["tipo"], "estado": f["estado"], "asignado": f["asignado"], "severidad": "",
                      "prioridad": "", "area": area, "area_corta": re.split(r"[\\/]", area)[-1] if area else "",
                      "etiquetas": f["etiquetas"], "iteracion": f["iteracion"], "creado": "", "modificado": "",
                      "url": url})
    truncados = sum(1 for f in filas if f["truncado"])
    return items, {"hoja": "imagen (lectura de texto)", "fila_encabezado": 1,
                   "columnas": {c: c for c in columnas}, "registros": len(items), "truncados": truncados}


_SCRIPT_MUESTRA = r"""
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$bmp = New-Object System.Drawing.Bitmap 900, 130
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.Clear([System.Drawing.Color]::White)
$g.TextRenderingHint = [System.Drawing.Text.TextRenderingHint]::AntiAliasGridFit
$f = New-Object System.Drawing.Font('Segoe UI', 13)
$b = [System.Drawing.Brushes]::Black
$filas = @(@('ID','Title','Assigned To','State'), @('11369','Error al guardar solicitud','Ana Perez','Active'),
           @('11370','Boton sin color','Luis Gomez','Closed'))
$xs = @(12, 110, 470, 700); $y = 12
foreach ($r in $filas) { for ($i = 0; $i -lt 4; $i++) { $g.DrawString($r[$i], $f, $b, $xs[$i], $y) }; $y += 38 }
$bmp.Save('__RUTA__', [System.Drawing.Imaging.ImageFormat]::Png)
$g.Dispose(); $bmp.Dispose()
'@@OK@@'
"""


def probar_motor(timeout=90):
    """Prueba real (solo Windows): dibuja una tabla de muestra, la lee con el OCR y la reconstruye."""
    if os.name != "nt":
        raise ErrorOCR("Solo disponible en Windows.")
    ruta = os.path.join(tempfile.gettempdir(), "estatus_ocr_muestra.png")
    script = _SCRIPT_MUESTRA.replace("__RUTA__", ruta.replace("'", "''"))
    cod = base64.b64encode(script.encode("utf-16-le")).decode("ascii")
    try:
        r = subprocess.run(["powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", cod],
                           capture_output=True, timeout=timeout,
                           creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    except (FileNotFoundError, subprocess.TimeoutExpired) as e:
        raise ErrorOCR(f"No se pudo generar la imagen de muestra: {type(e).__name__}") from None
    if b"@@OK@@" not in r.stdout:
        raise ErrorOCR("No se pudo generar la imagen de muestra. " + r.stderr.decode("utf-8", "replace")[:200])
    try:
        filas, _ = filas_desde_palabras(_palabras_windows(ruta, timeout))
    finally:
        try:
            os.remove(ruta)
        except OSError:
            pass
    return filas
