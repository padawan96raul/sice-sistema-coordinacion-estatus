# ADR-0001: Mantener el SICE como aplicación local por PC y planear su migración al stack institucional

- **Estado:** Propuesto. Actualización del 18/12/2026: la persona responsable decidió migrar a Java y Angular
  (`migracion/`). Falta consultar al CAT y a Seguridad antes de darlo por Aceptado.
- **Fecha:** 2026-12-17
- **Decide:** dueño técnico del SICE `[POR DEFINIR]` con el jefe de área de QA
- **Consultados:** Arquitectura (Comité de Arquitectura Tecnológica, CAT), DBA, Seguridad `[POR CONSULTAR]`

## Contexto
El Sistema de Coordinación de Estatus (SICE) v4.12 es una aplicación Flask con SQLite que cada analista QA corre
en su PC (RN-20). Envía con su Outlook clásico por COM, lee TFS con su usuario de Windows, usa el OCR de Windows
y publica su estado en una carpeta compartida para el jefe. Así no guarda contraseñas ni tokens.

Los lineamientos de `imss-desarrollo` piden microservicios Java 21 / Spring Boot 4 con el sobre
`ResponseServiceDto`, portal Angular 21 y PostgreSQL con la norma de BD de `imss-bd`, desplegados en OpenShift.
**El SICE no los cumple.** Además, tres de sus integraciones no existen en un servidor: el Outlook de cada
persona, el usuario de Windows para TFS y el OCR de Windows. El «nuevo Outlook» no tiene COM (DU-06), así
que el envío actual tiene fecha de caducidad.

## Opciones consideradas
### Opción A — Dejarlo como está
- A favor: funciona y está probado; costo cero.
- En contra: incumple los lineamientos; el código sigue creciendo en un archivo; queda expuesto a DU-06.
### Opción B — Reestructurar la aplicación local (v4.13) y planear la migración
- A favor: aplica ya lo que no depende del stack (reglas comunes, datos sin credenciales, accesibilidad,
  pruebas, documentación) y deja listo el plan con DDL, arquitectura y pendientes.
- En contra: el stack sigue sin cumplir hasta que se migre.
### Opción C — Migrar ya al stack institucional
- A favor: cumple el lineamiento completo; base central; sin depender de cada PC.
- En contra: semanas de trabajo. Requiere Solicitud de Arquitectura (BD y namespace), un relay de correo
  institucional o Microsoft Graph con cuenta de servicio, una cuenta de servicio para TFS y redefinir la
  supervisión del jefe sin carpeta compartida. Cambia la forma de trabajar del equipo.

## Decisión
Opción B: reestructurar la aplicación local en la v4.13 y dejar planeada la migración (`docs/migracion/`).
Porque obtiene ahora lo que no depende del stack, y la migración necesita decisiones y recursos (correo,
TFS, BD, namespace) que no dependen del equipo de QA.

**Esta decisión se aparta de la norma institucional de desarrollo** (`imss-desarrollo`: backend-imss y
frontend-imss) y, si el sistema se considera institucional, de la norma de BD (`imss-bd`). El apartamiento es
temporal y se cierra con la migración.

## Consecuencias
- Ganamos: credenciales fuera de la base, 22 de 24 reglas con prueba, pantallas sin fallas automáticas de
  accesibilidad, documentación por proceso y un plan de migración con DDL.
- Pagamos: dos arquitecturas por un tiempo (la local y la de destino).
- Hay que vigilar: la salida del Outlook clásico (DU-06); RN-20 ya no depende de vigilancia: desde el
  18/12/2026 la dirección es fija y probada; el crecimiento de `app.py`.

## Pendientes
- [ ] Nombrar dueño técnico y dueño funcional.
- [ ] Confirmar con el CAT si el SICE se considera sistema institucional (obliga a migrar).
- [ ] Decidir el canal de correo de servidor (relay SMTP institucional o Graph) con Seguridad.
- [ ] Confirmar las siglas SICE con el DBA.
