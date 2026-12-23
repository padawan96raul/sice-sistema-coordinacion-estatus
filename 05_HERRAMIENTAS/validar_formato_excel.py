"""Valida un Excel de ejecución (formato del sistema o SGMP) con las mismas reglas del sistema.

Uso:  python validar_formato_excel.py ARCHIVO.xlsx [--codigo RUTA] [--json]
Sale con código 0 si el archivo cumple; 1 si no cumple (lista hoja, fila y columna).
No modifica ningún dato.
"""
import argparse
import json
import sys

from _comun import usar_codigo


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("archivo", help=".xlsx, .xlsm o .csv")
    ap.add_argument("--codigo", help="Carpeta de estatus-correos (por defecto la del paquete)")
    ap.add_argument("--json", action="store_true", help="Imprime el resultado como JSON")
    a = ap.parse_args()
    usar_codigo(a.codigo)
    import formato_excel
    with open(a.archivo, "rb") as fh:
        datos = fh.read()
    info = {}
    try:
        filas, origen = formato_excel.leer(datos, a.archivo, info)
    except formato_excel.ErrorFormato as e:
        errores = getattr(e, "errores", None) or [str(e)]
        print(json.dumps({"ok": False, "errores": errores}, ensure_ascii=False, indent=2) if a.json
              else "NO CUMPLE:\n- " + "\n- ".join(errores))
        return 1
    res = {"ok": True, "origen": origen, "identificados": info.get("identificados"), "filas": filas}
    if a.json:
        print(json.dumps(res, ensure_ascii=False, indent=2))
    else:
        print(f"CUMPLE: {origen}")
        for f in filas:
            print(f"  {f['nombre']}: total {f['total']}, exitosos {f['exitosos']}, fallidos {f['fallidos']}, pendientes {f['pendientes']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
