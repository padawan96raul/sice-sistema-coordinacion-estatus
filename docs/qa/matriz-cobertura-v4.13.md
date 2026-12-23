# Matriz de cobertura · reglas RN-01 a RN-24 contra pruebas · v4.13

Fecha: 17/12/2026 · Skill de referencia: `qa-matriz-cobertura` (`imss-qa`).
Fuente de las reglas: `01_PROCESO/MD_MAESTRO_Sistema_Correos_Estatus.md`, sección 6.
Pruebas: `06_CODIGO/estatus-correos/pruebas/test_v*.py` (13 scripts; `python -m pytest pruebas`) y
`06_CODIGO/pruebas-robot/pruebas/*.robot` (18 casos de interfaz).

Evidencia: **línea** = la aserción citada se revisó; **palabra clave** = se encontró por búsqueda y conviene
confirmarla al tocar esa prueba.

## Resumen

| Alcance | Reglas | Con prueba (v4.12) | Con prueba (v4.13) | Cobertura v4.13 | Brechas |
|---|---|---|---|---|---|
| RN-01 a RN-24 | 24 | 16 | 24 | 100 % | — (RN-20 y RN-24 cerradas el 18/12/2026) |

## Matriz

| Regla | Qué exige | Prueba | Evidencia | Estado |
|---|---|---|---|---|
| RN-01 | Total a reportar ponderado 10/30/60 | `test_v40.py` | Línea: resultado `80.5` con pesos 10/30/60 | Cubierta |
| RN-02 | % por fila = min(100, round((E+F)×100/T)) | `test_v413_reglas.py` | Línea: 67 %, tope de 100, total 0 | **Nueva** |
| RN-03 | Pendientes vacíos = max(0, T−E−F) | `test_v413_reglas.py`, `test_v48.py` | Línea: 5, nunca negativo, capturado se respeta | **Nueva** |
| RN-04 | Total «promedio» o «cp» | `test_v413_reglas.py`, `test_v48.py` | Línea: 60 % y 40 %; fila sin total no cuenta | **Nueva** |
| RN-05 | % Diseño con identificados | `test_v413_reglas.py`, `test_v48.py` | Línea: 66.67 y tope de 100 | **Nueva** |
| RN-06 | «No aplica» no cuenta en el Total CP | `test_v48.py`, `test_v43.py` | Línea: `No aplica: 1` (test_v48:61) | Cubierta |
| RN-07 | SGMP: Fallido > Pendiente > No aplica > Exitoso | `test_v48.py` | Línea: `Fallidos: CP003`, `Pendientes: CP004` | Cubierta |
| RN-08 | SGMP: ID sin descripción = identificado | `test_v48.py` | Palabra clave: `identificados` (8) | Cubierta |
| RN-09 | SGMP: HU desde Observaciones; sin HU → «Sin HU» | `test_v48.py` | Palabra clave: `Sin HU`, `BIS` | Cubierta |
| RN-10 | Una fila inválida rechaza todo el archivo | `test_v43.py`, `test_v48.py` | Línea: «rechazo: nada se guarda» (v43:31, v48:64) | Cubierta |
| RN-11 | Envío una vez por día programado, desde la hora | `test_v413_reglas.py` | Línea: antes, a la hora, ya enviado, pausado | **Nueva** |
| RN-12 | PC apagada: envía al abrir ese día; si pasó, no | `test_v413_reglas.py` | Línea: jueves 22:30 sí, viernes no | **Nueva** |
| RN-13 | El líder envía; integrantes en copia; el líder nunca en copia | `test_v412.py` | Palabra clave: `líder` (13) | Cubierta |
| RN-14 | Copia al jefe sin duplicar | `test_v40.py`, `test_v412.py` | Línea: `laura@ejemplo.mx` en CC | Cubierta |
| RN-15 | «Sin cambios» por huella; aviso 48 h | `test_v411.py` | Palabra clave: `huella`, `sin_cambios` (9) | Cubierta |
| RN-16 | «Sin publicar» con más de 26 h | `test_v30.py` | Palabra clave | Cubierta |
| RN-17 | Hallazgo cerrado según la configuración | `test_v31.py`, `test_v30.py` | Línea: estados cerrados se conservan al guardar | Cubierta |
| RN-18 | Contraseña 8+, letras y números; 5 intentos = bloqueo | `test_v30.py` | Línea: «letras y números» (v30:64), «bloqueada» (v30:80) | Cubierta |
| RN-19 | Siempre un jefe activo | `test_v30.py` | Línea: «no se puede quitar el último jefe» (v30:47) | Cubierta |
| RN-20 | Solo escucha en 127.0.0.1 | `test_v413_rn20_rn24.py` | Con `ESTATUS_HOST=0.0.0.0` el servidor real responde en 127.0.0.1 y no en la IP de la red; avisa que ignora la variable | **Nueva** (falla si la variable vuelve a obedecerse) |
| RN-21 | Sin contraseñas SMTP ni tokens en la base | `test_v413_reglas.py` | Línea: columnas eliminadas, datos y respaldo conservados | **Nueva** (falla en v4.12) |
| RN-22 | La demostración nunca envía ni consulta TFS | `test_v31.py`; Robot `03_correo.robot` | Línea: `outlook.enviar` reemplazado por uno que detiene la prueba (v31:52) | Cubierta |
| RN-23 | El correo solo lleva estilos en línea | `test_v413_reglas.py` | Línea: sin `<link>` ni `<style>`, con `style=` | **Nueva** |
| RN-24 | El sistema usa el tema IMSS (Cartillas) | `test_v413_rn20_rn24.py`; revisión visual en `docs/ux/` | Toda pantalla hereda de `base.html`; `tema-imss.css` es la última hoja; el tema no agrega textos fuera de la barra IMSS | **Nueva** (el aspecto se sigue revisando con capturas) |

## Problemas

| Problema | Regla | Cómo corregir |
|---|---|---|
| ~~`ESTATUS_HOST` deja cambiar la dirección en que escucha el servidor~~ | RN-20 | **Corregido el 18/12/2026:** ningún arranque la usaba. Se fijó `HOST_LOCAL = "127.0.0.1"` (`direccion_escucha()` en `app.py`); si alguien define la variable, la app avisa que la ignora. Con su prueba |
| El aspecto de RN-24 no se prueba con aserciones | RN-24 | La prueba cubre lo comprobable (herencia, orden y textos); el aspecto se sigue revisando con capturas antes y después (`docs/ux/`) |
| Las pruebas Python se llaman por versión (`test_v40.py`) y no por regla | Todas | Esta matriz es el índice regla → prueba. Renombrarlas rompe la relación con el historial de versiones; se decidió no hacerlo |
| La interfaz solo se prueba sobre la demostración | RN-22 | Es lo correcto: nunca correr Robot contra una instalación real |
| `test_v31.py` falla si hay una demostración abierta en el puerto 5001: la guía muestra «Ir a la demostración» en vez de «Abrir demostración» | — | Cerrar la demostración antes de `pytest`, o que la prueba acepte los dos textos |
