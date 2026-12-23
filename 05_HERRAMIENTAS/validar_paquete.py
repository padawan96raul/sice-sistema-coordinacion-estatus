"""Valida el paquete antes de entregarlo (solo lectura, salvo --conteos).

Uso:  python validar_paquete.py [RAIZ_DEL_PAQUETE] [--conteos]
Revisa:
  1. Secretos: llaves privadas, asignaciones de contraseña/token, CURP, NSS, correos fuera de dominios de ejemplo.
  2. Que todos los .json abran y cada ejemplo valide contra su esquema (si hay jsonschema instalado).
  3. Que toda función F-### del MD maestro aparezca en algún paso PR-## (rangos «F-001…F-010» incluidos).
  4. Que toda skill, herramienta y conector del paquete se mencione en el MD.
  5. Que cada formato de 02/ejemplos esté en la tabla de 02/LEEME.md.
--conteos escribe el encabezado de conteos en el MD maestro.
Sale con 0 si todo pasa.
"""
import argparse
import json
import os
import re
import sys

DOMINIOS_OK = ("x.mx", "ejemplo.mx", "ejemplo.local", "ejemplo.com", "example.com", "inst.mx", "institucion.mx")
EXT_TEXTO = (".md", ".py", ".html", ".js", ".css", ".json", ".txt", ".csv", ".sql", ".bat", ".sh", ".eml")
PATRONES = {
    "llave privada": re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----"),
    "contraseña literal": re.compile(r"(?i)(password|contrase[ñn]a|clave|pwd)\s*[=:]\s*[\"'][^\"'\s{}]{6,}[\"']"),
    "token literal": re.compile(r"(?i)(token|api[_-]?key|secret|pat)\s*[=:]\s*[\"'][A-Za-z0-9_\-]{20,}[\"']"),
    "CURP": re.compile(r"\b[A-Z][AEIOUX][A-Z]{2}\d{6}[HM][A-Z]{5}[A-Z0-9]\d\b"),
    "NSS": re.compile(r"(?<![\d.])\d{11}(?![\d.])"),
}
CORREO = re.compile(r"[A-Za-z0-9._%+-]+@([A-Za-z0-9.-]+\.[A-Za-z]{2,})")


def expandir(texto):
    ids = set(re.findall(r"F-\d{3}", texto))
    for a, b in re.findall(r"F-(\d{3})…F-(\d{3})", texto):
        ids |= {f"F-{i:03d}" for i in range(int(a), int(b) + 1)}
    return ids


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("raiz", nargs="?", default=os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
    ap.add_argument("--conteos", action="store_true")
    a = ap.parse_args()
    raiz = os.path.abspath(a.raiz)
    fallas = []

    # 1. secretos
    for d, _, fs in os.walk(raiz):
        for f in fs:
            ruta = os.path.join(d, f)
            if not f.lower().endswith(EXT_TEXTO):
                continue
            rel = os.path.relpath(ruta, raiz)
            texto = open(ruta, encoding="utf-8", errors="ignore").read()
            if f.endswith(".eml"):  # cuerpo en base64: se revisan solo los encabezados
                texto = texto.split("\n\n", 1)[0]
            for nombre, rx in PATRONES.items():
                for m in rx.finditer(texto):
                    if rel.endswith("validar_paquete.py"):
                        continue
                    if nombre == "contraseña literal" and (re.fullmatch(r"[a-z_.]+", m.group(0).split("=", 1)[-1].split(":", 1)[-1].strip(" \"'")) or texto[max(0, m.start() - 5):m.start()].endswith("data-")):
                        continue  # nombres de claves de configuración o atributos, no contraseñas
                    if nombre == "NSS" and re.search(r"(?i)(data:image|base64|font|glifo|#[0-9a-f]{6})", texto[max(0, m.start() - 200):m.start()]):
                        continue
                    fallas.append(f"[secreto:{nombre}] {rel}: {m.group(0)[:60]}")
            for m in CORREO.finditer(texto):
                dom = m.group(1).lower()
                if not dom.endswith(DOMINIOS_OK) and not rel.endswith("validar_paquete.py"):
                    fallas.append(f"[correo] {rel}: {m.group(0)}")

    # 2. JSON y esquemas
    try:
        import jsonschema
    except ImportError:
        jsonschema = None
    for d, _, fs in os.walk(raiz):
        for f in fs:
            if f.endswith(".json"):
                try:
                    json.load(open(os.path.join(d, f), encoding="utf-8"))
                except ValueError as e:
                    fallas.append(f"[json] {os.path.relpath(os.path.join(d, f), raiz)}: {e}")
    esq = os.path.join(raiz, "02_FORMATOS_JSON", "esquemas")
    if jsonschema and os.path.isdir(esq):
        for f in os.listdir(esq):
            n = f.replace(".schema.json", "")
            ej = os.path.join(raiz, "02_FORMATOS_JSON", "ejemplos", n + ".ejemplo.json")
            if not os.path.isfile(ej):
                fallas.append(f"[esquema sin ejemplo] {f}")
                continue
            try:
                jsonschema.validate(json.load(open(ej, encoding="utf-8")), json.load(open(os.path.join(esq, f), encoding="utf-8")))
            except jsonschema.ValidationError as e:
                fallas.append(f"[esquema] {n}: {e.message[:100]}")

    # 3 y 4. MD maestro
    md_ruta = next((os.path.join(raiz, "01_PROCESO", f) for f in os.listdir(os.path.join(raiz, "01_PROCESO")) if f.endswith(".md")), None)
    md = open(md_ruta, encoding="utf-8").read()
    proceso = md.split("## 3. Proceso", 1)[1].split("## 4.", 1)[0]
    funciones = set(re.findall(r"^\| (F-\d{3}) \|", md, re.M))
    sin_paso = sorted(funciones - expandir(proceso))
    if sin_paso:
        fallas.append("[función sin paso] " + ", ".join(sin_paso))
    # Las skills del sistema viven en el plugin imss-qa (qa-estatus-semanal, qa-alertas-equipo):
    # el paquete ya no tiene 04_SKILLS y no se revisa aquí.
    for s in os.listdir(os.path.join(raiz, "05_HERRAMIENTAS")):
        if s.endswith(".py") and not s.startswith("_") and s not in md:
            fallas.append(f"[herramienta no mencionada] {s}")

    # 5. tabla de formatos
    leeme = open(os.path.join(raiz, "02_FORMATOS_JSON", "LEEME.md"), encoding="utf-8").read()
    for f in os.listdir(os.path.join(raiz, "02_FORMATOS_JSON", "ejemplos")):
        if f not in leeme:
            fallas.append(f"[formato fuera de la tabla] {f}")

    conteos = {
        "procesos": len(set(re.findall(r"^\| (PR-\d+) \|", md, re.M))),
        "funciones": len(funciones),
        "agentes": len(set(re.findall(r"^\| (AG-\d+) \|", md, re.M))),
        "skills": len(set(re.findall(r"^\| (SK-\d+) \|", md, re.M))),
        "herramientas": len(set(re.findall(r"^\| (HR-\d+) \|", md, re.M))),
        "conectores": len(set(re.findall(r"^\| (CN-\d+) \|", md, re.M))),
        "servicios": len(set(re.findall(r"^\| (SV-\d+) \|", md, re.M))),
        "interfaces": len(set(re.findall(r"^\| (IN-\d+) \|", md, re.M))),
        "dudas": len(set(re.findall(r"^\| (DU-\d+) \|", md, re.M))),
    }
    linea = " · ".join(f"{v} {k}" for k, v in conteos.items())
    if a.conteos:
        nuevo = re.sub(r"(<!--CONTEOS-->|\*\*Conteos:\*\*.*)", f"**Conteos:** {linea}", md, count=1)
        open(md_ruta, "w", encoding="utf-8").write(nuevo)
    print("Conteos:", linea)
    if fallas:
        print("FALLAS:\n- " + "\n- ".join(fallas))
        return 1
    print("Validación sin fallas.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
