"""Utilidades compartidas: localiza el código del sistema dentro del paquete."""
import os
import sys

CODIGO = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "06_CODIGO", "estatus-correos"))


def usar_codigo(ruta=None):
    ruta = os.path.abspath(ruta or CODIGO)
    if not os.path.isfile(os.path.join(ruta, "formato_excel.py")):
        sys.exit(f"No encontré el código del sistema en {ruta}. Usa --codigo.")
    sys.path.insert(0, ruta)
    return ruta
