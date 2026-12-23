"""Genera el icono de SICE (Sistema de Coordinación de Estatus).

Salida en 06_CODIGO/estatus-correos/static/img/: sice.ico (16 a 256 px, para el acceso directo de
Windows), sice-512.png, sice-180.png y sice-32.png (favicon). Colores del tema IMSS: guinda #611232
y dorado #BC955C. Lleva «IMSS» en pequeño sobre la franja dorada.

Marca de agua opcional: con --logo RUTA (PNG con fondo transparente, el logo oficial que entregue el
área de Comunicación Social) se pone el logo en blanco, tenue, detrás de las iniciales. Este script
no trae el logo: no se dibuja a mano ni se descarga de internet.

Uso: python 05_HERRAMIENTAS/generar_icono_sice.py [--logo RUTA]  (requiere Pillow).
"""
import argparse
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

GUINDA, DORADO, BLANCO = (0x61, 0x12, 0x32, 255), (0xBC, 0x95, 0x5C, 255), (255, 255, 255, 255)
DESTINO = Path(__file__).resolve().parents[1] / "06_CODIGO" / "estatus-correos" / "static" / "img"
FUENTES = ["DejaVuSans-Bold.ttf", "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
           "C:/Windows/Fonts/arialbd.ttf", "arialbd.ttf"]


def fuente(tam):
    for f in FUENTES:
        try:
            return ImageFont.truetype(f, tam)
        except OSError:
            continue
    raise SystemExit("No encontré una fuente negrita (DejaVu Sans Bold o Arial Bold).")


def marca_de_agua(im, ruta_logo, lado):
    """Pone el logo (silueta en blanco, 14 % de opacidad) centrado detrás de las iniciales."""
    logo = Image.open(ruta_logo).convert("RGBA")
    caja = int(lado * 0.62)
    logo.thumbnail((caja, caja), Image.LANCZOS)
    alfa = logo.split()[3].point(lambda a: int(a * 0.14))
    blanco = Image.new("RGBA", logo.size, BLANCO)
    blanco.putalpha(alfa)
    im.alpha_composite(blanco, ((lado - logo.width) // 2, int((lado * 0.74 - logo.height) / 2)))


def icono(lado=1024, ruta_logo=None):
    im = Image.new("RGBA", (lado, lado), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    radio = lado // 6
    d.rounded_rectangle([0, 0, lado - 1, lado - 1], radius=radio, fill=GUINDA)
    # Franja dorada abajo (lleva «IMSS»), recortada a la esquina redondeada
    arriba, abajo = int(lado * 0.74), int(lado * 0.90)
    mascara = Image.new("L", (lado, lado), 0)
    ImageDraw.Draw(mascara).rounded_rectangle([0, 0, lado - 1, lado - 1], radius=radio, fill=255)
    franja = Image.new("L", (lado, lado), 0)
    ImageDraw.Draw(franja).rectangle([0, arriba, lado, abajo], fill=255)
    im.paste(DORADO, (0, 0), Image.composite(franja, Image.new("L", franja.size, 0), mascara))
    fi = fuente(int((abajo - arriba) * 0.72))
    x0, y0, x1, y1 = d.textbbox((0, 0), "IMSS", font=fi)
    d.text(((lado - (x1 - x0)) / 2 - x0, arriba + ((abajo - arriba) - (y1 - y0)) / 2 - y0), "IMSS",
           font=fi, fill=GUINDA)
    if ruta_logo:
        marca_de_agua(im, ruta_logo, lado)
    # Iniciales centradas en la zona guinda
    tam = int(lado * 0.36)
    f = fuente(tam)
    while d.textlength("SICE", font=f) > lado * 0.84:
        tam -= 4
        f = fuente(tam)
    x0, y0, x1, y1 = d.textbbox((0, 0), "SICE", font=f)
    ancho, alto = x1 - x0, y1 - y0
    d.text(((lado - ancho) / 2 - x0, (arriba - alto) / 2 - y0), "SICE", font=f, fill=BLANCO)
    return im


def main():
    ap = argparse.ArgumentParser(description="Genera el icono de SICE")
    ap.add_argument("--logo", help="PNG oficial del IMSS con fondo transparente, para la marca de agua")
    a = ap.parse_args()
    if a.logo and not Path(a.logo).is_file():
        raise SystemExit(f"No encuentro el logo: {a.logo}")
    DESTINO.mkdir(parents=True, exist_ok=True)
    base = icono(ruta_logo=a.logo)
    base.resize((512, 512), Image.LANCZOS).save(DESTINO / "sice-512.png")
    base.resize((180, 180), Image.LANCZOS).save(DESTINO / "sice-180.png")
    base.resize((32, 32), Image.LANCZOS).save(DESTINO / "sice-32.png")
    base.resize((256, 256), Image.LANCZOS).save(
        DESTINO / "sice.ico", sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])
    print("Icono generado en", DESTINO)


if __name__ == "__main__":
    main()
