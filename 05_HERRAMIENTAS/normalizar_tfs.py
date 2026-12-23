"""Convierte un export de TFS (CSV, XLSX o texto pegado) en items normalizados, como lo hace el sistema.

Uso:  python normalizar_tfs.py ARCHIVO [--texto] [--url-base URL] [--proyecto NOMBRE] [--codigo RUTA]
--texto: ARCHIVO es un .txt con la tabla copiada de TFS (tabuladores).
Imprime JSON {"items": [...], "resumen": {...}}. No modifica ningún dato.
"""
import argparse
import json
import sys

from _comun import usar_codigo


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("archivo")
    ap.add_argument("--texto", action="store_true", help="El archivo es texto pegado")
    ap.add_argument("--url-base", default="", help="URL de la colección de TFS para armar enlaces")
    ap.add_argument("--proyecto", default="", help="Proyecto de TFS para los enlaces")
    ap.add_argument("--codigo", help="Carpeta de estatus-correos")
    a = ap.parse_args()
    usar_codigo(a.codigo)
    import importacion
    try:
        if a.texto:
            with open(a.archivo, encoding="utf-8-sig") as fh:
                items, res = importacion.importar("texto", texto=fh.read(), url_base=a.url_base, proyecto=a.proyecto)
        else:
            with open(a.archivo, "rb") as fh:
                items, res = importacion.importar(a.archivo, fh.read(), url_base=a.url_base, proyecto=a.proyecto)
    except Exception as e:  # ErrorImportacion u otro error de lectura
        print(json.dumps({"ok": False, "error": str(e)}, ensure_ascii=False))
        return 1
    print(json.dumps({"ok": True, "items": items, "resumen": res}, ensure_ascii=False, indent=2, default=str))
    return 0


if __name__ == "__main__":
    sys.exit(main())
