"""
Envío de correos a través de Microsoft Outlook (clásico) instalado en este
equipo. El correo sale de la cuenta configurada en Outlook y queda guardado en
"Elementos enviados", igual que si se enviara a mano.

Usa la automatización COM de Outlook mediante PowerShell (incluido en Windows),
por lo que no requiere instalar paquetes adicionales. El script se pasa con
-EncodedCommand, de modo que no depende de la política de ejecución de scripts.
"""
import base64
import json
import os
import subprocess
import tempfile


class ErrorOutlook(Exception):
    pass


_SCRIPT = r"""
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$res = [ordered]@{ ok = $false; detalle = ''; en_enviados = $false; cuenta = ''; cuentas = @() }
try {
  $d = Get-Content -LiteralPath '__RUTA__' -Raw -Encoding UTF8 | ConvertFrom-Json
  $yaAbierto = @(Get-Process -Name OUTLOOK -ErrorAction SilentlyContinue).Count -gt 0
  try { $ol = New-Object -ComObject Outlook.Application }
  catch { throw "No se pudo abrir Outlook en este equipo (se requiere Outlook clásico de escritorio). $($_.Exception.Message)" }
  $ns = $ol.GetNamespace('MAPI')
  $lista = @(); foreach ($a in $ns.Accounts) { $lista += [string]$a.SmtpAddress }
  $res.cuentas = $lista

  if ($d.modo -eq 'cuentas') {
    $res.ok = $true
    $res.detalle = 'Outlook respondió correctamente.'
  } elseif ($d.modo -eq 'reuniones') {
    # Solo lectura del calendario: asunto, lugar, horario y repetición (no se abre el cuerpo ni se modifica nada)
    $cal = $ns.GetDefaultFolder(9)
    $items = $cal.Items
    $items.Sort('[Start]')
    $items.IncludeRecurrences = $true
    $ini = (Get-Date).Date; $fin = $ini.AddDays([int]$d.dias)
    # El filtro de fechas depende del idioma de Windows: se prueban varios formatos y se valida el resultado
    $inv = [Globalization.CultureInfo]::InvariantCulture
    $sel = $null; $vacio = $null
    foreach ($fmt in @('g', 'dd/MM/yyyy HH:mm', 'MM/dd/yyyy HH:mm', 'yyyy-MM-dd HH:mm')) {
      try {
        if ($fmt -eq 'g') { $a = $ini.ToString('g'); $b = $fin.ToString('g') }
        else { $a = $ini.ToString($fmt, $inv); $b = $fin.ToString($fmt, $inv) }
        $filtro = "[Start] >= '$a' AND [Start] < '$b'"
        $prueba = $items.Restrict($filtro)
        $primero = $prueba.GetFirst()
        if ($primero -eq $null) { if ($vacio -eq $null) { $vacio = $filtro }; continue }
        if ($primero.Start -ge $ini.AddDays(-1) -and $primero.Start -lt $fin) { $sel = $items.Restrict($filtro); break }
      } catch {}
    }
    if ($sel -eq $null -and $vacio) { $sel = $items.Restrict($vacio) }
    if ($sel -eq $null) { throw 'No se pudo leer el calendario de Outlook con el formato de fecha de este equipo.' }
    $vistos = @{}; $lista = @(); $n = 0
    foreach ($it in $sel) {
      $n++; if ($n -gt 600) { break }
      try {
        if ($it.Class -ne 26) { continue }
        if ($it.Start -lt $ini) { continue }
        if ($it.Start -ge $fin) { break }
        if ($it.AllDayEvent) { continue }
        $asunto = [string]$it.Subject; $lugar = [string]$it.Location
        $hi = $it.Start.ToString('HH:mm'); $hf = $it.End.ToString('HH:mm')
        $clave = $asunto + '|' + $hi + '|' + $hf
        $dow = ([int]$it.Start.DayOfWeek + 6) % 7
        if ($vistos.ContainsKey($clave)) {
          $r = $vistos[$clave]
          if (-not $r.recurrente -and -not ($r.dias -contains $dow)) { $r.dias += $dow }
          continue
        }
        $dias = @($dow); $rec = [bool]$it.IsRecurring
        if ($rec) {
          try {
            $pat = $it.GetRecurrencePattern()
            $m = [int]$pat.DayOfWeekMask
            if ($m -gt 0) { $dias = @(); $bits = @(2,4,8,16,32,64,1); for ($k = 0; $k -lt 7; $k++) { if ($m -band $bits[$k]) { $dias += $k } } }
            elseif ($pat.RecurrenceType -eq 0) { $dias = @(0,1,2,3,4,5,6) }
          } catch {}
        }
        $r = [ordered]@{ asunto = $asunto; lugar = $lugar; inicio = $hi; fin = $hf; dias = $dias; recurrente = $rec;
                         teams = ($lugar -match 'Teams'); fecha = $it.Start.ToString('yyyy-MM-dd') }
        $vistos[$clave] = $r; $lista += $r
      } catch {}
    }
    $res.reuniones = $lista
    $res.ok = $true
  } else {
    $cuenta = $null
    foreach ($a in $ns.Accounts) {
      if ($a.SmtpAddress -and $d.remitente -and $a.SmtpAddress.ToLower() -eq $d.remitente.ToLower()) { $cuenta = $a }
    }
    $mail = $ol.CreateItem(0)
    if ($cuenta) {
      [void]$mail.GetType().InvokeMember('SendUsingAccount', [Reflection.BindingFlags]::SetProperty, $null, $mail, @($cuenta))
      $res.cuenta = [string]$cuenta.SmtpAddress
    } else {
      $res.cuenta = 'cuenta predeterminada de Outlook'
    }
    $mail.To = [string]$d.para
    if ($d.cc) { $mail.CC = [string]$d.cc }
    $mail.Subject = [string]$d.asunto
    $mail.HTMLBody = [string]$d.html
    if ($d.incrustadas) {
      foreach ($im in @($d.incrustadas)) {
        $adj = $mail.Attachments.Add([string]$im.ruta, 1, 0, [string]$im.cid)
        $adj.PropertyAccessor.SetProperty('http://schemas.microsoft.com/mapi/proptag/0x3712001F', [string]$im.cid)
        $adj.PropertyAccessor.SetProperty('http://schemas.microsoft.com/mapi/proptag/0x7FFE000B', $true)
        if ($im.adjunto) { [void]$mail.Attachments.Add([string]$im.ruta, 1, 0, [string]$im.nombre) }
      }
      $mail.HTMLBody = [string]$d.html
    }
    if ($d.modo -eq 'borrador') {
      $mail.Save()
      $res.ok = $true
      $res.detalle = 'Guardado en Borradores de Outlook para revisarlo y enviarlo.'
    } else {
      $inicio = (Get-Date).AddMinutes(-1)
      $mail.Send()
      if (-not $yaAbierto) { try { $ns.SendAndReceive($false) } catch {} }
      if ($cuenta) { $enviados = $cuenta.DeliveryStore.GetDefaultFolder(5) } else { $enviados = $ns.GetDefaultFolder(5) }
      for ($i = 0; $i -lt [int]$d.espera -and -not $res.en_enviados; $i++) {
        Start-Sleep -Seconds 1
        $items = $enviados.Items
        $items.Sort('[SentOn]', $true)
        $n = 0
        foreach ($it in $items) {
          $n++; if ($n -gt 15) { break }
          try { if ($it.Subject -eq $d.asunto -and $it.SentOn -ge $inicio) { $res.en_enviados = $true; break } } catch {}
        }
      }
      $res.ok = $true
      if ($res.en_enviados) { $res.detalle = 'Enviado desde Outlook; la copia está en Elementos enviados.' }
      else { $res.detalle = 'Entregado a Outlook (Bandeja de salida); aparecerá en Elementos enviados en cuanto Outlook sincronice.' }
      if (-not $yaAbierto) { Start-Sleep -Seconds 5 }
    }
  }
} catch {
  $res.ok = $false
  $res.detalle = [string]$_.Exception.Message
}
'@@RESULTADO@@' + ($res | ConvertTo-Json -Compress -Depth 6)
"""


def disponible():
    return os.name == "nt"


def _ejecutar(datos, timeout=150):
    if not disponible():
        raise ErrorOutlook("El envío por Outlook solo funciona en Windows con Outlook clásico instalado.")
    carpeta = tempfile.mkdtemp(prefix="estatus_ol_")
    ruta = os.path.join(carpeta, "datos.json")
    try:
        with open(ruta, "w", encoding="utf-8") as fh:
            json.dump(datos, fh, ensure_ascii=False)
        script = _SCRIPT.replace("__RUTA__", ruta.replace("'", "''"))
        codificado = base64.b64encode(script.encode("utf-16-le")).decode("ascii")
        try:
            r = subprocess.run(
                ["powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", codificado],
                capture_output=True, timeout=timeout,
                creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
        except FileNotFoundError:
            raise ErrorOutlook("No se encontró PowerShell en este equipo.") from None
        except subprocess.TimeoutExpired:
            raise ErrorOutlook("Outlook tardó demasiado en responder. ¿Está abierto y sin ventanas "
                               "de diálogo pendientes?") from None
        salida = r.stdout.decode("utf-8", "replace")
        if "@@RESULTADO@@" not in salida:
            error = (r.stderr.decode("utf-8", "replace") or salida).strip()
            raise ErrorOutlook(f"PowerShell no pudo controlar Outlook: {error[:400]}")
        return json.loads(salida.split("@@RESULTADO@@", 1)[1].strip())
    finally:
        try:
            os.remove(ruta)
            os.rmdir(carpeta)
        except OSError:
            pass


def enviar(para, cc, asunto, html, remitente, modo="enviar", espera=20, incrustadas=None):
    """Envía (modo='enviar') o guarda en Borradores (modo='borrador').
    Devuelve dict con ok, detalle, en_enviados, cuenta."""
    res = _ejecutar({"modo": modo, "para": para, "cc": cc or "", "asunto": asunto, "html": html,
                     "remitente": remitente or "", "espera": espera,
                     "incrustadas": [dict(im, ruta=os.path.abspath(im["ruta"])) for im in (incrustadas or [])]})
    if not res.get("ok"):
        raise ErrorOutlook(res.get("detalle") or "Outlook devolvió un error desconocido.")
    return res


def reuniones(dias=14):
    """Reuniones del calendario de Outlook (incluye las de Teams) de los próximos `dias` días.
    Solo lectura. Devuelve [{asunto, lugar, inicio 'HH:MM', fin, dias [0=lunes..], recurrente, teams}]."""
    res = _ejecutar({"modo": "reuniones", "dias": int(dias)}, timeout=120)
    if not res.get("ok"):
        raise ErrorOutlook(res.get("detalle") or "Outlook no respondió.")
    lista = res.get("reuniones") or []
    if isinstance(lista, dict):
        lista = [lista]
    for r in lista:
        d = r.get("dias")
        r["dias"] = sorted({int(x) for x in (d if isinstance(d, list) else [d]) if x is not None})
    return lista


def cuentas():
    """Verifica que Outlook responda y devuelve las cuentas configuradas."""
    res = _ejecutar({"modo": "cuentas"}, timeout=90)
    if not res.get("ok"):
        raise ErrorOutlook(res.get("detalle") or "Outlook no respondió.")
    lista = res.get("cuentas") or []
    return [lista] if isinstance(lista, str) else list(lista)
