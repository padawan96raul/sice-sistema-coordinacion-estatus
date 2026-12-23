"""Configuración por omisión y lectura de la tabla config.

Extraído de app.py en la v4.13 (reestructura con los lineamientos del marketplace imss).
app.py reexporta estos nombres: el código y las pruebas que usan `app.<nombre>` no cambian.
"""
import os

# Demostración: nunca envía ni consulta TFS (RN-22). Se fija al arrancar con ESTATUS_DEMO=1.
DEMO = os.environ.get("ESTATUS_DEMO") == "1"
DIAS = ["Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"]
MESES = ["enero", "febrero", "marzo", "abril", "mayo", "junio", "julio",
         "agosto", "septiembre", "octubre", "noviembre", "diciembre"]


CONFIG_DEFAULT = {
    "metodo_envio": "outlook",      # solo Outlook (cuenta institucional)
    "outlook_modo": "enviar",       # enviar | borrador
    "modo_prueba": "1",
    "tfs_url": "",
    "tfs_api": "5.0",
    "tfs_verificar_ssl": "1",
    "tfs_estados_cerrados": "Closed, Done, Resolved, Removed, Cerrado, Resuelto, Terminado, Eliminado, Atendido, Corregido, Solucionado, Validado, Concluido, Rechazado",
    "tfs_sync_minutos": "60",
    "equipo_carpeta": "",           # carpeta compartida del equipo (OneDrive/SharePoint/red)
    "copia_jefe": "",               # correo del jefe de área: recibe copia de cada estatus para responderlo
    "resumen_activo": "0",          # correo automático de resumen del equipo para el jefe
    "resumen_para": "",
    "resumen_dias": "4",
    "resumen_hora": "19:00",
}

def leer_config(con):
    cfg = {r["clave"]: r["valor"] for r in con.execute("SELECT * FROM config")}
    cfg["metodo_envio"] = "outlook"  # solo se envía con la cuenta institucional por Outlook
    cfg.pop("clave_sesion", None)
    if not (cfg.get("tfs_estados_cerrados") or "").strip():
        cfg["tfs_estados_cerrados"] = CONFIG_DEFAULT["tfs_estados_cerrados"]
    if DEMO:
        cfg["modo_prueba"] = "1"  # en la demostración nunca se envían correos
    return cfg


def lista_dias(texto):
    return [int(d) for d in (texto or "").split(",") if d.strip().isdigit()]


def conjunto(texto):
    return {x.strip().lower() for x in (texto or "").split(",") if x.strip()}
