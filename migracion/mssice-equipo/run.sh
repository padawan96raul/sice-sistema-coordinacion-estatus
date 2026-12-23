#!/bin/bash
# Levanta el microservicio con las variables de .env (se leen tal cual: la URL de la base trae '&').
cd "$(dirname "$0")"
while IFS='=' read -r k v; do
  k="${k//$'\r'/}"; v="${v//$'\r'/}"
  [[ -z "$k" || "$k" == \#* ]] && continue
  export "$k=$v"
done < .env
# En Git Bash (Windows) la variable TZ no llega a los programas de Windows, y sin ella el servicio no
# arranca ("Invalid time zone specification '${TZ}'"). Se pasa a Java como propiedad del sistema.
case "$(uname -s)" in
  MINGW*|MSYS*|CYGWIN*) export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:+$JAVA_TOOL_OPTIONS }-DTZ=$TZ" ;;
esac
exec mvn -DskipTests spring-boot:run
