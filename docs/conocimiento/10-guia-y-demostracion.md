# SICE · Guía, evaluación y demostración

## Propósito
Enseñar el sistema por rol, recoger la opinión de quien lo usa y mostrarlo sin datos reales.

## Pantalla
`/guia` (recorrido por perfil con resaltado), `/guia/pasos.json`, `/guia/evaluacion.csv`,
`/demostracion/perfil/<rol>` (cambia de perfil en la demostración).

## API
Las rutas anteriores en `GET`; la evaluación se guarda con `POST` desde la guía.

## Datos
`evaluaciones` (`pantalla`, `opinion` Útil | Mejorar | Descartar, `comentario` hasta 1000 caracteres, `cuenta`, `fecha`).
La demostración usa su propia base (`demo/demo.db`) y datos ficticios con «(demo)» y dominio `ejemplo.mx`.

## Reglas
- RN-22: la demostración nunca envía correos ni consulta TFS; corre en el puerto 5001.
- La clave de la demostración se genera al arrancar y se muestra en su pantalla de acceso (`ESTATUS_CLAVE_DEMO` la fija).
- F-095: la evaluación se exporta en CSV con BOM.

## Lo que salió bien
Las pruebas de Robot Framework corren sobre la demostración, nunca sobre una instalación real.

## Retos
`test_v31.py` falla si hay una demostración abierta en el 5001, porque la guía cambia el texto del botón.

## Pendientes
DU-09: quién recibe la evaluación y qué decide con ella.

## Relacionados
`docs/qa/matriz-cobertura-v4.13.md`, `06_CODIGO/pruebas-robot/LEEME.md`.
