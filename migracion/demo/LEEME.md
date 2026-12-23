# Demostración de SICE

SICE completo (los cinco micros, el portal y PostgreSQL 16) para enseñarlo en una PC, sin servidores del Instituto. Hay dos formas;
las dos cargan los mismos datos «(demo)» y **nunca envían correos reales ni consultan TFS ni el Directorio Activo** (RN-22):

- un **directorio de prueba** (LDAP en memoria) reemplaza al Directorio Activo: acepta los cuatro usuarios demo con una clave que se
  genera en cada arranque;
- un **buzón simulado** (SMTP local) recibe lo que SICE «envía» y lo guarda como `.eml` en una carpeta;
- TFS queda apagado (`TFS_HABILITADO=false`): los datos se cargan como lo haría una persona, desde archivos.

| Usuario | Rol |
|---|---|
| `ana.demo`, `luis.demo`, `sofia.demo` | Operativos |
| `jefa.demo` | Jefa de área |

Los datos: 4 proyectos con hallazgos, HU y tareas, avance capturado, la imagen de la consulta de TFS y un dashboard (dibujados por el
lanzador, sin datos reales), un `.eml` descargado y un correo «enviado» al buzón simulado.

> **El mismo paquete de Windows trae también `SICE servidor`**, que no es una demostración: es SICE para trabajar con el equipo
> mientras no haya OpenShift (decisión del 22/12/2026, AGENTS.md). Ver «SICE servidor» más abajo.

## 1. Paquete para Windows (sin instalar nada)

Un ZIP con Java 21 (Eclipse Temurin), PostgreSQL 16 portátil, los micros y el portal.

**Para quien lo usa** (viene también en `LEEME.txt` dentro del ZIP):

1. Descomprime el ZIP en una carpeta corta, sin espacios ni acentos, por ejemplo `C:\SICE-demo`.
2. Doble clic en **`SICE demo.cmd`**. La primera vez tarda uno o dos minutos (prepara la base y carga los datos).
3. Se abre el navegador en `http://127.0.0.1:8480/`. La ventana negra muestra los usuarios y **la clave de esta sesión**.
4. Para cerrar SICE, cierra esa ventana. **`Crear acceso directo.cmd`** deja el icono «SICE demo» en el escritorio.

Todo escucha solo en `127.0.0.1`: nadie más en la red lo ve. Los datos quedan en `datos\` y se conservan entre arranques; para empezar
de cero se mueve esa carpeta fuera (el lanzador la vuelve a crear). Puertos que usa: 8480 (portal), 15432, 13890, 12525 y 18091–18095.

**Para armarlo** (Linux o Git Bash, con JDK 21, Maven, Node 22 y `zip`):

```bash
bash armar-paquete.sh --jre <carpeta del JRE 21 de Windows> --salida <carpeta de salida>
```

Compila los cinco micros **con sus pruebas**, el portal y el lanzador (`--sin-compilar` usa lo ya construido), separa cada jar de Spring
Boot en sus clases y sus librerías (las comunes una sola vez) y arma `SICE-demo/`, `SICE-demo.zip` (155 MB) y el mismo paquete en ZIP normales de hasta 45 MB
(`partir-paquete.py`), que se descomprimen todos en la misma carpeta: así no hace falta ningún `.cmd` para unirlos, porque los
navegadores y Windows bloquean la descarga de los `.cmd`.

**De dónde sale el JRE**: Eclipse Temurin 21 para Windows x64, la distribución de Adoptium. Al 22/12/2026 se tomó la 21.0.13.1+2 de la
imagen oficial `eclipse-temurin:21-jre-nanoserver` de Docker Hub (verificada por su digest), porque el sitio de Adoptium no estaba
disponible desde el ambiente de trabajo. Cualquier JRE 21 de Windows x64 sirve; el que se use en el Instituto lo aprueba Arquitectura.

**El lanzador** (`sice-demo/`, `mx.gob.imss.sice.demo.SiceDemo`) arranca PostgreSQL (`io.zonky.test:embedded-postgres`, binarios
oficiales empaquetados), el directorio de prueba (UnboundID), el buzón simulado, los micros como procesos Java con sus variables, el
portal con su reenvío a `/mssice-*` y, la primera vez, carga los datos llamando a las mismas API que usa el portal. El secreto del token
y las contraseñas de la base se generan al azar en cada arranque y no se guardan en ningún archivo. Registros: `datos\registros\`.

## 2. Docker Compose

Para quien tiene Docker (Docker Desktop en Windows, o Docker con Compose v2):

```bash
cd compose
bash preparar-env.sh
```

(en PowerShell: `.\preparar-env.ps1`). Crea `compose/.env` con el secreto del token y la clave de los usuarios demo generados al azar en
esa máquina, y las imágenes públicas de Docker Hub (las del Instituto las aprueba Arquitectura, P-9 y P-10 de la guía de despliegue).
`.env` no entra al repositorio.

```bash
docker compose up --build
```

La primera vez construye las imágenes con los `Dockerfile` reales de cada micro (corren sus pruebas) y del portal. Cuando el contenedor
`apoyo` dice «SICE demo listo», abre `http://127.0.0.1:8480/`; la clave de los usuarios es `SICE_DEMO_CLAVE` de `.env`. Los correos
«enviados» quedan en `compose/buzon/`. Para empezar de cero: `docker compose down -v`.

Diferencias con un ambiente real, a propósito: la base no publica su puerto y acepta conexiones sin clave solo dentro de la red de
Compose (los micros mandan `FAKE-sin-clave-en-la-demo`), y el portal reenvía `/mssice-*` con un nginx propio de la demo
(`compose/portal/nginx-demo.conf`); en OpenShift lo hace la ruta.

## Qué enseñar

1. **ana.demo** → Proyectos → *Cartillas digitales (demo)* → **Datos de TFS**: conteos, carga desde archivo (`ejemplos/` trae un CSV y
   un TSV) y **Capturas para el correo** (imagen de la consulta y dashboard).
2. → **Avance del correo**: tablas de ejecución, porcentajes que calcula el micro y formato de Excel.
3. → **Correo de estatus**: vista previa con el anexo (gráfico de asignación, dona, hallazgos abiertos, capturas), **Descargar para
   Outlook (.eml)** y **Enviar desde SICE**, que llega al buzón simulado.
4. **jefa.demo** → **Equipo**: KPI, avance por operativo y proyecto, alertas, resumen por correo; **Cuentas** y **Frases**.

## SICE servidor (el equipo entra a la PC del jefe)

`SICE servidor.cmd` corre el mismo lanzador con `--servidor`:

- datos en `datos-servidor/` (persisten; nunca se mezclan con `datos/` de la demo) y configuración en
  `datos-servidor/sice-servidor.properties` (puerto, dominios de correo, relay apagado; **sin contraseñas**);
- sin directorio de prueba, sin buzón simulado y sin datos «(demo)»; `mssice-cuentas` con `SICE_AUTENTICACION=local`;
- la primera vez pregunta en la ventana el dominio del correo y el usuario y nombre del jefe, crea su cuenta con una contraseña
  temporal (BCrypt en `sicet_credencial`) y la muestra **solo en la ventana** (no va a registros ni archivos);
- el portal escucha en todas las interfaces (puerto 8480) y muestra las direcciones «Desde otras PC»; los micros y PostgreSQL siguen
  en 127.0.0.1. El puerto lo tiene que permitir el Firewall de Windows (excepción a RN-20, la autoriza Infraestructura);
- `Restablecer contrasena del jefe.cmd` (`--restablecer-jefe`): temporal nueva para el jefe que olvidó la suya;
- la contraseña del relay, si un día se enciende, va en la variable de ambiente `ENVIO_SMTP_PASSWORD` de quien abre el servidor.

## Cómo se verificó (22/12/2026)

- Paquete: el lanzador con los binarios de PostgreSQL para Linux y un usuario sin privilegios (PostgreSQL no corre como root), sobre la
  misma carpeta del ZIP: primer arranque en unos 25 s con datos sembrados y el correo en el buzón; segundo arranque reutiliza la base
  con otra clave. Recorrido con Playwright por el portal (login de operativa y jefa, Proyectos, TFS con capturas, Avance, Correo con 3
  imágenes en línea, Equipo): sin respuestas 5xx.
- Windows real, la PC del responsable (22/12/2026), con las 4 partes descomprimidas en una carpeta: arrancó en unos 90 s la primera vez (la base,
  los cinco micros, los datos y el correo en el buzón), la jefa inició sesión por el portal y su tablero dio 3 operativos y 4
  proyectos. Matando el lanzador de golpe, el siguiente arranque detiene los micros y la base que quedaron abiertos y arranca.
  En Windows Java no lee la línea de comandos de otro proceso: un micro se reconoce por ser el `java.exe` del `jre` de la demo.
- Compose: `docker compose up --build` con Docker 29 y Compose v5: 9 contenedores, datos sembrados, correo en `buzon/` y el mismo
  recorrido sin respuestas 5xx.
- SICE servidor, en Linux con un usuario sin privilegios y el paquete armado: primer arranque con las preguntas, cuenta del jefe
  creada y la temporal en ningún archivo de `datos-servidor`. Recorrido con Playwright **por la IP de red**: el jefe entra con la
  temporal y la cambia; alta de un operativo con su temporal; el operativo la cambia y no ve Cuentas; contraseña equivocada → aviso →
  vuelve a escribir y entra; «Solicita tu cuenta» → pendiente → el jefe aprueba → entra; el jefe restablece → la vieja ya no sirve y la
  temporal obliga a cambiarla (11 de 11). Reinicio: conserva los datos y no vuelve a preguntar; `--restablecer-jefe` funciona. La demo
  sigue con el directorio de prueba y solo en 127.0.0.1.
