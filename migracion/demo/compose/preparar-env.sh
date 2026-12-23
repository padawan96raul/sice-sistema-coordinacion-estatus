#!/bin/bash
# Crea .env para el Compose de la demo, con el secreto del token y la clave de los usuarios demo generados al azar en esta
# máquina. No lo sobrescribe si ya existe. Las imágenes son las públicas de Docker Hub: sirven para la demo; las del Instituto
# las aprueba Arquitectura (guía de despliegue, P-9).
set -euo pipefail
cd "$(dirname "$0")"
if [ -f .env ]; then echo ".env ya existe: no se toca."; exit 0; fi
azar() { LC_ALL=C tr -dc 'A-Za-z0-9' < /dev/urandom | head -c "$1"; }
umask 077
{
  echo "TZ=America/Mexico_City"
  echo "SICE_BUILDER_IMAGE=maven:3.9-eclipse-temurin-21"
  echo "SICE_RUNTIME_IMAGE=eclipse-temurin:21-jre"
  echo "SICE_NODE_IMAGE=node:22-alpine"
  echo "SICE_NGINX_IMAGE=nginxinc/nginx-unprivileged:1.27-alpine"
  echo "SICE_POSTGRES_IMAGE=postgres:16-alpine"
  echo "JWT_SECRET=$(azar 48)"
  # Llave de «Mi conexión» (AES-256): 32 bytes al azar en Base64.
  echo "SICE_LLAVE_CREDENCIALES=$(head -c 32 /dev/urandom | base64 | tr -d '\n')"
  echo "SICE_DEMO_CLAVE=sice-$(azar 4)"
} > .env
echo "Listo: .env creado. La clave de los usuarios demo es SICE_DEMO_CLAVE dentro de .env."
