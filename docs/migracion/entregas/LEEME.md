# Entregas pendientes: qué mandar y a quién (29/12/2026)

SICE no envía nada fuera del equipo (regla común 1): cada entrega la manda el responsable del sistema, en el orden que decida.
Los textos son borradores para copiar y ajustar. Ninguno lleva contraseñas, direcciones internas ni datos personales.

| # | A quién | Qué decide esa persona | Qué se adjunta | Estado |
|---|---|---|---|---|
| 1 | Infraestructura | Datos de TFS y del servidor de correo; abrir el puerto 8480 del portal | [`../solicitud-infraestructura.md`](../solicitud-infraestructura.md) | Lista para enviar. Fecha de decisión: 22/12/2026 |
| 2 | DBA | Revisión de la V5 y aplicar el permiso del rol de lectura (V4-03) | [`../sql/V5__sice_conexion_baja.sql`](../sql/V5__sice_conexion_baja.sql), [`../sql/mantenimiento/permisos-lectura-conexion.sql`](../sql/mantenimiento/permisos-lectura-conexion.sql) y [`../revision-dba-ddl.md`](../revision-dba-ddl.md) (secciones de la V4 y la V5) | Lista para enviar |
| 3 | Seguridad (dueño de `imss-base`) | Aceptar o no el cambio del guardrail para `pass` | [`seguridad-propuesta-guardrail-pass.md`](seguridad-propuesta-guardrail-pass.md) | Borrador listo |
| 4 | El equipo | Correr la semana en paralelo | [`../paralelo/LEEME.md`](../paralelo/LEEME.md) | Cuando Infraestructura responda, o antes solo con `.eml` |

## 1. Infraestructura

> Asunto: SICE · datos de TFS y del servidor de correo, y puerto del portal
>
> Hola. Para que SICE (Sistema de Coordinación de Estatus) lea los hallazgos de TFS y envíe el correo semanal con la cuenta del
> Instituto de cada persona, necesitamos los datos que vienen en el documento adjunto (preguntas T-1 a T-6, C-1 a C-7 y R-1 a R-3).
> SICE corre en la PC del jefe de área; solo pedimos abrir el puerto 8480 en la red interna. No pedimos contraseñas: cada persona
> captura la suya en SICE y se guarda cifrada. ¿Nos pueden responder o indicar con quién lo vemos? Gracias.

## 2. DBA

> Asunto: SICE · revisión de la migración V5 y permiso del rol de lectura
>
> Hola. Te comparto la V5 de SICE: al dar de baja una cuenta se borra su contraseña del Instituto guardada (protocolo de seguridad).
> Atiende los hallazgos V4-01, 02, 04, 05 y 06 de tu revisión de la V4. Va probada en PostgreSQL 16; la revisión previa propone
> «apto para pruebas».
> También va el script del permiso por columnas del rol de lectura (V4-03), para correrlo fuera de Flyway después de la V5;
> trae marcadores para el esquema y el rol. Antes de aplicar la V5 en un ambiente con datos, la consulta previa de V5-02 debe dar 0.
> ¿Lo puedes revisar? Gracias.

## 3. Seguridad

> Asunto: imss-base · falso positivo de `pass` en el guardrail versionar-secreto
>
> Hola. En SICE, el guardrail `versionar-secreto` detiene un diccionario de resultados de prueba (`pass` → «Exitoso») como si
> fuera una contraseña. Adjunto la propuesta: un cambio de una línea, el caso de prueba que falla hoy y pasa con el cambio, y el
> riesgo que se acepta. No apagamos el guardrail: mientras decides, el código lleva un marcador. ¿La puedes revisar? Gracias.

## 4. El equipo: semana en paralelo

No depende de nadie fuera del equipo si se compara solo con los `.eml`: la guía está en [`../paralelo/LEEME.md`](../paralelo/LEEME.md).
La regla es un solo correo real: los destinatarios reciben solo el de la app anterior.
