#!/bin/bash
# Arma la carpeta y el ZIP de «SICE demo» para Windows. No publica ni sube nada: deja el resultado en --salida.
#
#   bash armar-paquete.sh --jre <carpeta del JRE 21 de Windows> --salida <carpeta> [--sin-compilar]
#
# --jre       carpeta con bin\java.exe del JRE de Windows (Eclipse Temurin 21; ver LEEME.md, «De dónde sale el JRE»).
# --sin-compilar  usa los jar y el portal ya construidos (target/ y dist/); sin esta opción corre mvn package (con sus pruebas)
#                 en los cinco micros y en el lanzador, y ng build en el portal.
set -euo pipefail
AQUI=$(cd "$(dirname "$0")" && pwd); MIG=$(cd "$AQUI/.." && pwd); REPO=$(cd "$MIG/.." && pwd)
JRE=""; SALIDA=""; COMPILAR=1
while [ $# -gt 0 ]; do
  case "$1" in
    --jre) JRE="$2"; shift 2 ;;
    --salida) SALIDA="$2"; shift 2 ;;
    --sin-compilar) COMPILAR=0; shift ;;
    *) echo "Opción desconocida: $1"; exit 2 ;;
  esac
done
[ -n "$JRE" ] && [ -f "$JRE/bin/java.exe" ] || { echo "Falta --jre con bin/java.exe (JRE 21 de Windows)."; exit 2; }
[ -n "$SALIDA" ] || { echo "Falta --salida."; exit 2; }
MICROS="proyectos cuentas tfs envios equipo"

if [ $COMPILAR = 1 ]; then
  for m in $MICROS; do echo "== mvn package mssice-$m"; (cd "$MIG/mssice-$m" && mvn -q clean package); done
  echo "== ng build"; (cd "$MIG/guisice-portal" && npx ng build)
  echo "== lanzador"; (cd "$AQUI/sice-demo" && mvn -q clean package)
fi

DEST="$SALIDA/SICE-demo"
if [ -e "$DEST" ]; then echo "Ya existe $DEST: muévelo o elige otra --salida."; exit 2; fi
mkdir -p "$DEST/app/lib" "$DEST/app/micros" "$DEST/jre"
TMP=$(mktemp -d)

for m in $MICROS; do
  JAR=$(ls "$MIG/mssice-$m"/target/mssice-$m-*.jar | grep -v original | head -1)
  echo "== $m: $(basename "$JAR")"
  rm -rf "$TMP/$m"; mkdir -p "$TMP/$m"; (cd "$TMP/$m" && unzip -q "$JAR")
  mkdir -p "$DEST/app/micros/$m"
  cp -r "$TMP/$m/BOOT-INF/classes" "$DEST/app/micros/$m/classes"
  grep -i '^Start-Class:' "$TMP/$m/META-INF/MANIFEST.MF" | cut -d: -f2 | tr -d ' \r' > "$DEST/app/micros/$m/main.txt"
  # El orden de classpath.idx es el que usa Spring Boot al correr el jar.
  sed -n 's/^- "BOOT-INF\/lib\/\(.*\)"\r\{0,1\}$/\1/p' "$TMP/$m/BOOT-INF/classpath.idx" > "$DEST/app/micros/$m/lib.txt"
  [ -s "$DEST/app/micros/$m/lib.txt" ] || { echo "classpath.idx vacío en $m"; exit 1; }
  for lib in $(cat "$DEST/app/micros/$m/lib.txt"); do
    if [ -f "$DEST/app/lib/$lib" ]; then
      cmp -s "$DEST/app/lib/$lib" "$TMP/$m/BOOT-INF/lib/$lib" || { echo "Dos versiones distintas de $lib"; exit 1; }
    else
      cp "$TMP/$m/BOOT-INF/lib/$lib" "$DEST/app/lib/$lib"
    fi
  done
done
rm -rf "$TMP"

cp "$AQUI/sice-demo/target/sice-demo.jar" "$DEST/app/sice-demo.jar"
cp -r "$MIG/guisice-portal/dist/guisice-portal/browser" "$DEST/app/portal"
cp "$REPO/06_CODIGO/estatus-correos/static/img/sice.ico" "$DEST/app/sice.ico"
cp -r "$JRE/." "$DEST/jre/"
cp -r "$AQUI/plantilla/ejemplos" "$DEST/ejemplos"
# Windows espera CRLF en .cmd y .txt.
for f in "SICE demo.cmd" "SICE servidor.cmd" "Restablecer contrasena del jefe.cmd" "Restaurar respaldo.cmd" "Cargar datos de la 4.13.cmd" "Crear acceso directo.cmd" "LEEME.txt"; do sed 's/\r\{0,1\}$/\r/' "$AQUI/plantilla/$f" > "$DEST/$f"; done
for f in "$DEST"/ejemplos/*; do sed -i 's/\r\{0,1\}$/\r/' "$f"; done

(cd "$SALIDA" && rm -f SICE-demo.zip && zip -q -r -9 SICE-demo.zip SICE-demo)
# Además, en partes de 45 MB que se descomprimen todas en la misma carpeta (para quien no puede bajar 155 MB de un jalón).
python3 "$AQUI/partir-paquete.py" "$SALIDA" --max 45
echo "== Listo: $SALIDA/SICE-demo.zip ($(du -h "$SALIDA/SICE-demo.zip" | cut -f1))"
(cd "$SALIDA" && sha256sum SICE-demo.zip)
