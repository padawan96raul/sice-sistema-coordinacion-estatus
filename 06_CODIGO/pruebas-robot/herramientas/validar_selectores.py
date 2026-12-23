"""Valida, sin Robot Framework, que los selectores de las pruebas siguen funcionando.

Recorre los mismos pasos que la suite .robot con Playwright para Python. Úsalo
después de cambiar pantallas del sistema, antes de correr la suite completa.

  python herramientas/validar_selectores.py flask http://127.0.0.1:5001
  python herramientas/validar_selectores.py html  C:/ruta/index.html

Solo contra la DEMOSTRACIÓN (datos ficticios): no envía correos.
Requiere: pip install playwright  (y un navegador: Edge con --canal msedge, o
`playwright install chromium` si tu institución lo permite).
"""
import argparse
import os
import pathlib
import sys
import tempfile

from playwright.sync_api import sync_playwright, expect

PROYECTO = "Receta Colectiva"


class Sistema:
    def __init__(self, page, version, base):
        self.p, self.v = page, version
        self.base = base if version == "flask" else pathlib.Path(base).resolve().as_uri()

    def ir_a(self, ruta):
        self.p.goto(self.base + ruta if self.v == "flask" else f"{self.base}#{ruta}")
        self.p.wait_for_load_state()
        self.p.locator("main h1").first.wait_for()

    def entrar_como(self, rol):
        ruta = f"/demostracion/perfil/{rol}" if self.v == "flask" else f"/perfil/{rol}"
        self.p.goto(self.base + ruta if self.v == "flask" else f"{self.base}#{ruta}")
        self.p.wait_for_load_state()
        self.p.locator("main h1").first.wait_for()

    def abrir_proyecto(self, nombre):
        self.ir_a("/mis-proyectos")
        self.p.locator("main h2 a", has_text=nombre).first.click()
        self.p.locator("#form-avance").wait_for()

    def fila_actividad(self, texto):
        i = self.p.evaluate("""t => { const n = s => s.normalize('NFD').replace(/[\\u0300-\\u036f]/g,'').toLowerCase();
            return [...document.querySelectorAll('#tabla-tareas tbody tr')].findIndex(tr => { const x = tr.querySelector('input[name=t_desc]'); return x && n(x.value).includes(n(t)); }); }""", texto)
        assert i >= 0, f"No encontré la actividad «{texto}»"
        return self.p.locator("#tabla-tareas tbody tr").nth(i)

    def guardar_estatus(self):
        self.p.locator("#form-avance button", has_text="Guardar").first.click()
        self.p.wait_for_load_state()

    def flash(self, texto):
        expect(self.p.locator(".flash").filter(has_text=texto).first).to_be_visible()

    def pestana_correo(self):
        self.p.locator("nav a, .tabs a", has_text="Correo y envío").first.click()
        self.p.locator("text=Enviarme una prueba").first.wait_for()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("version", choices=["flask", "html"])
    ap.add_argument("base", help="URL de la demo (flask) o ruta del index.html (html)")
    ap.add_argument("--canal", default="", help="msedge para usar el Edge instalado")
    ap.add_argument("--ver", action="store_true", help="muestra el navegador")
    a = ap.parse_args()
    ok, fallas = 0, []

    def paso(nombre, fn):
        nonlocal ok
        try:
            fn(); ok += 1; print(f"  OK    {nombre}")
        except Exception as e:  # noqa: BLE001
            fallas.append(nombre); print(f"  FALLA {nombre}: {str(e).splitlines()[0][:160]}")

    with sync_playwright() as pw:
        b = pw.chromium.launch(headless=not a.ver, channel=a.canal or None)
        ctx = b.new_context(accept_downloads=True, viewport={"width": 1280, "height": 900})
        pg = ctx.new_page(); pg.set_default_timeout(8000)
        s = Sistema(pg, a.version, a.base)
        print(f"Validando selectores · versión {a.version}")
        paso("Entrar como operativo", lambda: s.entrar_como("operativo"))
        paso("Mis proyectos lista el proyecto", lambda: (s.ir_a("/mis-proyectos"), expect(pg.locator("main h2 a", has_text=PROYECTO).first).to_be_visible()))
        paso("Abrir proyecto (pestaña Estatus)", lambda: s.abrir_proyecto(PROYECTO))

        def editar():
            fila = s.fila_actividad("Ejecución de pruebas")
            fila.locator("select[name=t_estado]").select_option(label="En proceso")
            fila.locator("textarea[name=t_obs]").fill("Observación de prueba (robot)")
            pg.locator("textarea[name=nota]").fill("Nota de prueba escrita por el robot.")
        paso("Editar actividad y nota", editar)
        paso("Guardar estatus", lambda: (s.guardar_estatus(), s.flash("guardado")))
        paso("El cambio se conserva", lambda: (s.abrir_proyecto(PROYECTO), expect(pg.locator("textarea[name=nota]")).to_have_value("Nota de prueba escrita por el robot.")))
        paso("Pestaña Correo y envío", s.pestana_correo)

        def eml():
            with pg.expect_download() as d:
                pg.locator("text=Descargar .eml").first.click()
            destino = os.path.join(tempfile.gettempdir(), "validar_estatus.eml"); d.value.save_as(destino)
            assert os.path.getsize(destino) > 500
        paso("Descargar .eml", eml)
        paso("Enviarme una prueba (demo, no envía)", lambda: (pg.locator("text=Enviarme una prueba").first.click(), pg.wait_for_load_state(), s.flash("prueba")))
        paso("Historial", lambda: s.ir_a("/historial"))
        paso("Entrar como jefe de área", lambda: s.entrar_como("jefe"))
        for r, t in [("/equipo", "equipo"), ("/equipo/correos", "Correos"), ("/equipo/dashboard", "Dashboard"), ("/cuentas", "Cuentas")]:
            paso(f"Jefe · {r}", lambda r=r, t=t: (s.ir_a(r), expect(pg.locator("main h1").first).to_contain_text(t, ignore_case=True)))
        if a.version == "html":
            paso("Firma electrónica en Mi cuenta", lambda: (s.ir_a("/mi-cuenta"), expect(pg.locator("#f-firma")).to_be_visible(), expect(pg.locator("#firma-vista table")).to_be_visible()))
            paso("Notificaciones", lambda: (pg.locator("#btn-notif").click(), expect(pg.locator("#panel-notif")).to_be_visible()))
        b.close()
    print(f"\n{ok} correctos · {len(fallas)} con falla")
    sys.exit(1 if fallas else 0)


if __name__ == "__main__":
    main()
