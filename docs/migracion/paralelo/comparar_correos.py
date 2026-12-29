"""Compara el correo de estatus de la app anterior (4.13) con el de SICE para el mismo proyecto y la misma semana.

Paso 5 del plan de migración: durante un ciclo de estatus se descargan los dos .eml de cada proyecto («descargar.eml» en la
4.13, «Descargar .eml» en Correo de estatus de SICE) y este script dice en qué difieren. Solo lee los archivos: no envía, no
se conecta a nada y no guarda nada fuera del reporte que imprime.

Uso:
    python comparar_correos.py ANTERIOR.eml SICE.eml
    python comparar_correos.py --carpeta CARPETA     # pares «<nombre>.anterior.eml» y «<nombre>.sice.eml»

Sale con 0 si no hay diferencias de contenido, 1 si las hay y 2 si un archivo no se pudo leer.
"""

import argparse
import difflib
import re
import sys
from email import policy
from email.parser import BytesParser
from email.utils import getaddresses
from html.parser import HTMLParser
from pathlib import Path

# Lo que cambia entre dos correos correctos y no es contenido: la fecha del envío, los identificadores y el nombre que pone el
# remitente. Se normaliza antes de comparar para que el reporte muestre solo lo que ve el destinatario.
_FECHA_HORA = re.compile(r"\b\d{1,2}:\d{2}(:\d{2})?\b")


class _Texto(HTMLParser):
    """Texto visible del HTML, un renglón por celda o párrafo, sin estilos ni scripts."""

    BLOQUES = {"p", "div", "br", "tr", "td", "th", "li", "h1", "h2", "h3", "h4", "table"}

    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.partes, self._omitir, self.imagenes = [], 0, 0

    def handle_starttag(self, tag, attrs):
        if tag in ("style", "script", "head"):
            self._omitir += 1
        elif tag == "img":
            self.imagenes += 1
        if tag in self.BLOQUES:
            self.partes.append("\n")

    def handle_endtag(self, tag):
        if tag in ("style", "script", "head") and self._omitir:
            self._omitir -= 1
        if tag in self.BLOQUES:
            self.partes.append("\n")

    def handle_data(self, data):
        if not self._omitir:
            self.partes.append(data)

    def renglones(self):
        texto = "".join(self.partes).replace("\xa0", " ")
        return [r for r in (" ".join(x.split()) for x in texto.split("\n")) if r]


def leer(ruta: Path) -> dict:
    with ruta.open("rb") as f:
        msg = BytesParser(policy=policy.default).parse(f)
    html = msg.get_body(preferencelist=("html",))
    texto = _Texto()
    if html is not None:
        texto.feed(html.get_content())
    adjuntos = sorted(p.get_filename() or p.get_content_type() for p in msg.iter_attachments()
                      if p.get_content_disposition() == "attachment")
    return {
        "asunto": " ".join(str(msg.get("Subject", "")).split()),
        "para": _direcciones(msg.get_all("To", [])),
        "cc": _direcciones(msg.get_all("Cc", [])),
        "renglones": [_FECHA_HORA.sub("hh:mm", r) for r in texto.renglones()],
        "imagenes": texto.imagenes,
        "adjuntos": adjuntos,
    }


def _direcciones(encabezados) -> set:
    return {correo.strip().lower() for _, correo in getaddresses([str(h) for h in encabezados]) if correo.strip()}


def comparar(anterior: dict, sice: dict) -> list:
    """Diferencias en el orden en que las revisaría una persona. Lista vacía: el contenido coincide."""
    dif = []
    if anterior["asunto"] != sice["asunto"]:
        dif.append(f"Asunto\n  anterior: {anterior['asunto']}\n  SICE:     {sice['asunto']}")
    for campo, nombre in (("para", "Para"), ("cc", "CC")):
        falta, sobra = anterior[campo] - sice[campo], sice[campo] - anterior[campo]
        if falta or sobra:
            dif.append(f"{nombre}\n  solo en la anterior: {', '.join(sorted(falta)) or '-'}"
                       f"\n  solo en SICE:        {', '.join(sorted(sobra)) or '-'}")
    if anterior["imagenes"] != sice["imagenes"]:
        dif.append(f"Imágenes en el cuerpo: anterior {anterior['imagenes']}, SICE {sice['imagenes']}")
    if anterior["adjuntos"] != sice["adjuntos"]:
        dif.append(f"Adjuntos\n  anterior: {', '.join(anterior['adjuntos']) or '-'}\n  SICE:     {', '.join(sice['adjuntos']) or '-'}")
    cuerpo = [l for l in difflib.unified_diff(anterior["renglones"], sice["renglones"], "anterior", "SICE", n=1, lineterm="")]
    if cuerpo:
        dif.append("Texto del cuerpo (- solo en la anterior, + solo en SICE)\n  " + "\n  ".join(cuerpo[2:]))
    return dif


def pares(carpeta: Path) -> list:
    salida = []
    for a in sorted(carpeta.glob("*.anterior.eml")):
        s = a.with_name(a.name.replace(".anterior.eml", ".sice.eml"))
        salida.append((a, s))
    return salida


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("archivos", nargs="*", type=Path)
    ap.add_argument("--carpeta", type=Path)
    a = ap.parse_args()
    if a.carpeta:
        lista = pares(a.carpeta)
        if not lista:
            print(f"No hay archivos «*.anterior.eml» en {a.carpeta}.")
            return 2
    elif len(a.archivos) == 2:
        lista = [tuple(a.archivos)]
    else:
        ap.error("da dos archivos .eml o --carpeta")

    codigo = 0
    for anterior, sice in lista:
        print(f"== {anterior.name}  vs  {sice.name}")
        try:
            dif = comparar(leer(anterior), leer(sice))
        except (OSError, ValueError) as e:
            print(f"   No se pudo leer: {e}")
            codigo = 2
            continue
        if not dif:
            print("   Sin diferencias de contenido.")
        for d in dif:
            print("   " + d.replace("\n", "\n   "))
        if dif and codigo == 0:
            codigo = 1
    return codigo


if __name__ == "__main__":
    sys.exit(main())
