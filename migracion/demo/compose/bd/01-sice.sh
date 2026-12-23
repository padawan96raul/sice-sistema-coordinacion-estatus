#!/bin/bash
# Base sicesdds, esquema estatus y los usuarios como en DS. Corre una sola vez, al crear el volumen de la base.
# Sin contraseñas: en la demo la base acepta conexiones sin clave (POSTGRES_HOST_AUTH_METHOD=trust) solo dentro de la red de
# Compose, porque no publica su puerto; igual que la demo de Windows, que solo escucha en 127.0.0.1. Un ambiente real usa los
# usuarios con contraseña del Secret de OpenShift (guía de despliegue).
set -euo pipefail
psql -v ON_ERROR_STOP=1 -U postgres <<'SQL'
CREATE ROLE sicedsowner LOGIN;
CREATE ROLE sicedsapp LOGIN;
CREATE ROLE sicedslectura NOLOGIN;
CREATE DATABASE sicesdds OWNER sicedsowner ENCODING 'UTF8' TEMPLATE template0;
\connect sicesdds
REVOKE ALL ON SCHEMA public FROM PUBLIC;
REVOKE ALL ON DATABASE sicesdds FROM PUBLIC;
CREATE SCHEMA estatus AUTHORIZATION sicedsowner;
GRANT CONNECT ON DATABASE sicesdds TO sicedsapp, sicedslectura;
GRANT USAGE ON SCHEMA estatus TO sicedsapp, sicedslectura;
ALTER DEFAULT PRIVILEGES FOR ROLE sicedsowner IN SCHEMA estatus GRANT SELECT, INSERT, UPDATE ON TABLES TO sicedsapp;
ALTER DEFAULT PRIVILEGES FOR ROLE sicedsowner IN SCHEMA estatus GRANT USAGE, SELECT ON SEQUENCES TO sicedsapp;
ALTER DEFAULT PRIVILEGES FOR ROLE sicedsowner IN SCHEMA estatus GRANT SELECT ON TABLES TO sicedslectura;
ALTER ROLE sicedsapp SET search_path TO estatus;
SQL
