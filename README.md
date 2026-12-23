# SICE · Sistema de Coordinación de Estatus

Arma y envía cada semana el correo de estatus de cada proyecto de pruebas QA y consolida el avance del equipo para el jefe de área.

| Carpeta | Qué hay |
|---|---|
| `06_CODIGO/estatus-correos` | Versión 4.13 en Python y Flask (en uso) |
| `migracion/` | Migración a Java 21 (Spring Boot, cinco micros `mssice-*`) y Angular 21 (`guisice-portal`), y el lanzador `demo/` |
| `docs/` | Conocimiento del sistema, plan de migración y DDL de PostgreSQL |

Cómo se verifica y las decisiones tomadas: `AGENTS.md`. El paquete para Windows listo para usar está en
[sice-demo-paquete](https://github.com/padawan96raul/sice-demo-paquete).

## Esta es la copia pública

Todos los datos son ficticios («(demo)», dominio `ejemplo.mx`). Se quitaron las direcciones internas del Instituto:

- `{{URL_MARKETPLACE_IMSS}}` en `instalacion/Instalar-IMSS-Claude.cmd`: la dirección del marketplace `imss`.
- `https://sice-ds.ejemplo.mx` en `migracion/guisice-portal/proxy.conf.json`: el host de desarrollo lo asigna Infraestructura `[POR DEFINIR]`.
- `.claude/settings.json` no se incluye (es el que activa los plugins `imss`); se toma de la copia interna.

No lleva contraseñas, tokens ni llaves: los programas las piden al correr, en variables de ambiente.
