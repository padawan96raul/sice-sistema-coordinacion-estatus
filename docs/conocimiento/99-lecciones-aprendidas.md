# SICE · Lecciones aprendidas

Fuentes: el historial de versiones en los nombres y la documentación de las pruebas (`test_v283` a `test_v413`),
las dudas DU-01 a DU-15 del MD maestro y la reestructura del 17/12/2026. Lo deducido se marca [inferido].

## Lo que funcionó
- **Sin credenciales guardadas.** Cambiar SMTP por Outlook (2.9) y el token de TFS por el usuario de Windows
  quitó el mayor riesgo del sistema.
- **Respaldo antes de todo**: migraciones, limpiezas y deshacer. Nadie ha tenido que reconstruir datos [inferido].
- **Una prueba por versión** dejó una red de 12 scripts que atrapa regresiones de punta a punta.
- **Demostración aislada** con datos ficticios: permite enseñar y probar con Robot sin tocar nada real.
- **Huella del estatus**: detecta el correo que sale igual que la semana pasada.

## Lo que no
- Un solo archivo de 4,345 líneas: cada versión agregó funciones a `app.py` sin separar responsabilidades.
- Dos implementaciones de la misma lógica (Flask y la versión HTML) que ya divergen (DU-11).
- Skills del sistema dentro del paquete y, al mismo tiempo, en el marketplace: dos fuentes de verdad (retiradas en la 4.13).
- Las etiquetas de los formularios no estaban asociadas a sus campos: para un lector de pantalla, 39 campos no tenían nombre (corregido en la 4.13).
- Una variable de ambiente (`ESTATUS_HOST`) contradecía una regla de negocio (RN-20) sin que nada lo avisara. Se corrigió fijando la dirección y probando el servidor real contra la IP de la red, no solo el código.

## Reglas que fijó el dueño
- Ningún correo sale sin aprobación por envío; la demostración nunca envía (RN-22, regla común 14 de `imss-base`).
- Un archivo con una fila inválida se rechaza completo (RN-10).
- Los estilos van al sistema y el correo solo lleva estilos en línea (RN-23).

## Recomendaciones para el siguiente sistema
1. Separar en módulos desde la primera versión: rutas, servicios, datos y conectores.
2. Nombrar las pruebas por regla y mantener la matriz de cobertura desde el inicio.
3. Decidir temprano si el sistema es local o institucional: cambia el correo, la autenticación y la base.
4. Usar la norma de BD con siglas desde la primera tabla, aunque sea SQLite: migrar nombres después cuesta más.
5. Revisar accesibilidad con una herramienta automática en cada versión; cuesta minutos.
