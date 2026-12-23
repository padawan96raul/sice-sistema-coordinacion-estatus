"""Lee el archivo de estatus semanal (CSV o Excel .xlsx) para el robot.

Columnas (la primera fila son los encabezados; mayúsculas y acentos no importan):
  proyecto       Nombre del proyecto tal como aparece en «Mis proyectos».   (obligatoria)
  actividad      Parte del nombre de la actividad a actualizar.             (opcional)
  estado         Concluido | En proceso | Pendiente | Bloqueado | Cancelado (opcional)
  observaciones  Texto de observaciones de la actividad.                    (opcional)
  nota           Nota general del estatus (reemplaza la actual).            (opcional)
  accion         guardar | eml | prueba | enviar   (por proyecto; la última que se indique)

Varias filas con el mismo proyecto se juntan en un solo paso del robot.
"""
import csv
import os
import unicodedata

ESTADOS = ["Concluido", "En proceso", "Pendiente", "Bloqueado", "Cancelado"]
ACCIONES = ["guardar", "eml", "prueba", "enviar"]


def _norm(t):
    t = unicodedata.normalize("NFD", str(t or "")).encode("ascii", "ignore").decode()
    return " ".join(t.lower().split())


def _filas_csv(ruta):
    with open(ruta, encoding="utf-8-sig", newline="") as f:
        muestra = f.read(4096)
        f.seek(0)
        try:
            dialecto = csv.Sniffer().sniff(muestra, delimiters=";,\t")
        except csv.Error:
            dialecto = csv.excel
        return list(csv.reader(f, dialecto))


def _filas_xlsx(ruta):
    try:
        import openpyxl
    except ImportError:
        raise RuntimeError("Para leer .xlsx instala openpyxl (pip install openpyxl) o guarda el archivo como CSV.")
    hoja = openpyxl.load_workbook(ruta, read_only=True, data_only=True).active
    return [["" if v is None else str(v) for v in fila] for fila in hoja.iter_rows(values_only=True)]


class LectorEstatus:
    ROBOT_LIBRARY_SCOPE = "GLOBAL"

    def leer_estatus_semanal(self, ruta):
        """Devuelve una lista de proyectos: [{proyecto, nota, accion, actividades:[{actividad, estado, observaciones}]}]."""
        if not os.path.isfile(ruta):
            raise RuntimeError(f"No existe el archivo de estatus: {ruta}")
        filas = _filas_xlsx(ruta) if ruta.lower().endswith((".xlsx", ".xlsm")) else _filas_csv(ruta)
        filas = [f for f in filas if any(str(c).strip() for c in f)]
        if not filas:
            raise RuntimeError("El archivo de estatus está vacío.")
        enc = [_norm(c) for c in filas[0]]
        if "proyecto" not in enc:
            raise RuntimeError("Falta la columna «proyecto» en la primera fila.")
        col = lambda f, n: (f[enc.index(n)].strip() if n in enc and enc.index(n) < len(f) else "")
        proyectos, errores = {}, []
        for i, f in enumerate(filas[1:], start=2):
            nombre = col(f, "proyecto")
            if not nombre:
                errores.append(f"Fila {i}: falta el proyecto.")
                continue
            p = proyectos.setdefault(_norm(nombre), {"proyecto": nombre, "nota": "", "accion": "guardar", "actividades": []})
            if col(f, "nota"):
                p["nota"] = col(f, "nota")
            acc = _norm(col(f, "accion"))
            if acc:
                if acc not in ACCIONES:
                    errores.append(f"Fila {i}: acción «{col(f, 'accion')}» no válida (usa {', '.join(ACCIONES)}).")
                else:
                    p["accion"] = acc
            act, est, obs = col(f, "actividad"), col(f, "estado"), col(f, "observaciones")
            if act:
                est_ok = next((e for e in ESTADOS if _norm(e) == _norm(est)), "") if est else ""
                if est and not est_ok:
                    errores.append(f"Fila {i}: estado «{est}» no válido (usa {', '.join(ESTADOS)}).")
                    continue
                p["actividades"].append({"actividad": act, "estado": est_ok, "observaciones": obs})
            elif est or obs:
                errores.append(f"Fila {i}: hay estado u observaciones pero falta la actividad.")
        if errores:
            raise RuntimeError("El archivo de estatus tiene errores:\n" + "\n".join(errores))
        return list(proyectos.values())
