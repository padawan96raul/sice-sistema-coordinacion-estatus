"""Corre cada script de regresión (test_v*.py) en su propio proceso con pytest.

Cada script fija su base de datos temporal y configura `app` al importarse, por eso no pueden
compartir un proceso. Uso, desde 06_CODIGO/estatus-correos:  python -m pytest pruebas
"""
import glob
import os
import subprocess
import sys

import pytest

AQUI = os.path.dirname(os.path.abspath(__file__))
SCRIPTS = sorted(glob.glob(os.path.join(AQUI, "test_v*.py")))


@pytest.mark.parametrize("script", SCRIPTS, ids=[os.path.basename(s) for s in SCRIPTS])
def test_script_de_regresion(script):
    r = subprocess.run([sys.executable, script], cwd=os.path.dirname(AQUI),
                       capture_output=True, text=True, timeout=300)
    assert r.returncode == 0, f"{os.path.basename(script)} falló:\n{r.stdout[-2000:]}\n{r.stderr[-2000:]}"


def test_hay_scripts():
    assert len(SCRIPTS) >= 13
