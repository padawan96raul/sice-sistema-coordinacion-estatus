"""Lista alertas del equipo leyendo la carpeta compartida (solo lectura).

Uso:  python alertas_equipo.py CARPETA_DEL_EQUIPO [--horas 26] [--json]
Lee <carpeta>/<operativo>/estado.json y reporta:
  - operativos sin publicar en más de N horas (por defecto 26, como el sistema),
  - correos enviados sin cambios respecto al anterior,
  - proyectos que saldrán sin cambios en el próximo envío,
  - incidencias abiertas de criticidad 1 o 2.
"""
import argparse
import json
import os
import re
import sys
from datetime import datetime


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("carpeta")
    ap.add_argument("--horas", type=float, default=26)
    ap.add_argument("--json", action="store_true")
    a = ap.parse_args()
    if not os.path.isdir(a.carpeta):
        sys.exit(f"No existe la carpeta {a.carpeta}")
    out = {"sin_publicar": [], "enviados_sin_cambios": [], "por_enviar_sin_cambios": [], "criticas_abiertas": []}
    for nombre in sorted(os.listdir(a.carpeta)):
        ruta = os.path.join(a.carpeta, nombre, "estado.json")
        if not os.path.isfile(ruta):
            continue
        with open(ruta, encoding="utf-8") as fh:
            e = json.load(fh)
        op = e.get("operativo", {}).get("nombre", nombre)
        try:
            horas = (datetime.now() - datetime.strptime(e.get("generado", ""), "%Y-%m-%d %H:%M")).total_seconds() / 3600
        except ValueError:
            horas = None
        if horas is None or horas > a.horas:
            out["sin_publicar"].append({"operativo": op, "generado": e.get("generado"), "horas": round(horas, 1) if horas else None})
        nombres = {p.get("id"): p.get("nombre") for p in e.get("proyectos", [])}
        for x in e.get("envios", []):
            if x.get("sin_cambios"):
                out["enviados_sin_cambios"].append({"operativo": op, "proyecto": x.get("proyecto") or nombres.get(x.get("proyecto_id")), "fecha": x.get("fecha")})
        for p in e.get("proyectos", []):
            if p.get("activo") and p.get("sin_actualizar"):
                out["por_enviar_sin_cambios"].append({"operativo": op, "proyecto": p.get("nombre"), "proximo_envio": p.get("proximo_envio")})
            for h in (p.get("incidencias") or {}).get("abiertas_lista", []):
                m = re.match(r"\s*(\d+)", str(h.get("severidad") or ""))
                if m and int(m.group(1)) <= 2:
                    out["criticas_abiertas"].append({"operativo": op, "proyecto": p.get("nombre"), "id": h.get("id"), "titulo": h.get("titulo"), "severidad": h.get("severidad")})
    if a.json:
        print(json.dumps(out, ensure_ascii=False, indent=2))
    else:
        for k, v in out.items():
            print(f"{k}: {len(v)}")
            for x in v:
                print("  - " + ", ".join(f"{a_}={b}" for a_, b in x.items()))
    return 0


if __name__ == "__main__":
    sys.exit(main())
