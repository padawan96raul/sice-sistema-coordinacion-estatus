"""Parte la carpeta SICE-demo en varios ZIP normales de hasta --max MB, que se descomprimen todos en la misma carpeta.

Así nadie necesita un .cmd para unirlos (los navegadores y Windows bloquean descargar .cmd) ni un programa como 7-Zip:
el Explorador de Windows abre cada uno. Cada ZIP trae la carpeta SICE-demo/ con una parte de los archivos.

    python3 partir-paquete.py <carpeta que contiene SICE-demo> [--max 45]
"""
import os
import sys
import zipfile
import zlib

base = sys.argv[1]
tope = int(sys.argv[sys.argv.index('--max') + 1]) * 1024 * 1024 if '--max' in sys.argv else 45 * 1024 * 1024
raiz = os.path.join(base, 'SICE-demo')

archivos = []
for carpeta, _, nombres in os.walk(raiz):
    for n in sorted(nombres):
        ruta = os.path.join(carpeta, n)
        datos = open(ruta, 'rb').read()
        comprimido = len(zlib.compress(datos, 9))
        archivos.append((os.path.relpath(ruta, base).replace(os.sep, '/'), comprimido))

# Los archivos de la raíz (SICE demo.cmd, LEEME.txt...) van en la parte 1, para que se vean al abrirla.
archivos.sort(key=lambda a: (a[0].count('/') > 1, a[0]))
partes = [[]]
tam = [0]
for nombre, comprimido in archivos:
    if comprimido > tope:
        sys.exit(f'{nombre} pesa {comprimido // 1048576} MB comprimido: más que --max.')
    for i, t in enumerate(tam):
        if t + comprimido + 200 <= tope:
            partes[i].append(nombre)
            tam[i] += comprimido + 200
            break
    else:
        partes.append([nombre])
        tam.append(comprimido + 200)

total = len(partes)
for i, lista in enumerate(partes, 1):
    destino = os.path.join(base, f'SICE-demo-parte-{i}-de-{total}.zip')
    if os.path.exists(destino):
        sys.exit(f'Ya existe {destino}: muévelo antes.')
    with zipfile.ZipFile(destino, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for nombre in sorted(lista):
            z.write(os.path.join(base, nombre), nombre)
    print(f'{os.path.basename(destino)}: {len(lista)} archivos, {os.path.getsize(destino) // 1048576} MB')
