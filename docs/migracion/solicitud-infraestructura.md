# Solicitud a Infraestructura: datos para que SICE servidor use TFS y el correo

> Borrador para que el responsable del sistema lo revise y lo envíe por el canal del Instituto (Mesa de Servicio o
> correo a Infraestructura). SICE no lo envía (regla común 1). **No lleva contraseñas**: cada persona escribe la suya en
> SICE, «Mi conexión», y nadie más la ve.

| | |
|---|---|
| Sistema | SICE · Sistema de Coordinación de Estatus |
| Modo | SICE servidor en la PC del jefe del área, mientras no haya OpenShift (AGENTS.md, decisión del 22/12/2026) |
| Equipo servidor | `[POR DEFINIR]`: el nombre de la PC del jefe en la red del Instituto |
| Solicita | `[POR DEFINIR]`: el responsable del sistema |
| Fecha | `[POR DEFINIR]` |

## Para qué

SICE arma el correo semanal de estatus de cada proyecto de pruebas y lee los hallazgos desde TFS. Hoy funciona, pero
con dos cosas apagadas mientras no tenga estos datos:

- los hallazgos se cargan a mano (archivo o pegando la tabla) en lugar de leerse desde TFS;
- el correo se descarga como `.eml` y cada persona lo envía desde su Outlook. Por eso no salen el envío semanal
  automático ni «Enviarme una prueba».

Con los datos de abajo, cada persona entra a TFS y envía desde su propio buzón con **su cuenta del Instituto**, igual
que hoy desde su PC. SICE guarda la contraseña cifrada en la PC del jefe y la vuelve a pedir cuando cambia cada mes.

## 1. TFS

| # | Pregunta | Por qué la necesita SICE | Respuesta |
|---|---|---|---|
| T-1 | Nombre del servidor de TFS (solo el nombre, sin `https://` ni rutas) | Va en `tfs.hosts`. SICE no manda la contraseña a ningún otro servidor, aunque alguien escriba otra URL | `[POR DEFINIR]` |
| T-2 | ¿Responde por HTTPS? ¿Con un certificado que la PC del jefe reconoce? | La contraseña viaja en la autenticación; sin HTTPS no se debe encender | `[POR DEFINIR]` |
| T-3 | Versión de TFS / Azure DevOps Server, o versión de la API REST que acepta (`5.0`, `6.0`, `7.0`) | Va en `tfs.api-version` | `[POR DEFINIR]` |
| T-4 | ¿Qué autenticación acepta con la cuenta de dominio: NTLM, Negotiate (Kerberos) o Basic? | SICE prueba lo que el servidor ofrezca, una vez cada uno (no insiste con la misma contraseña) | `[POR DEFINIR]` |
| T-5 | ¿Con qué forma de usuario: `DOMINIO\usuario`, `usuario@dominio` o solo `usuario`? | Es lo que cada persona escribe en «Mi conexión» | `[POR DEFINIR]` |
| T-6 | ¿Bloquea la cuenta tras N intentos fallidos? ¿Cuántos? | Tras el primer rechazo SICE deja de usar esa contraseña hasta que la persona la actualiza. Así un cambio mensual no bloquea la cuenta | `[POR DEFINIR]` |

## 2. Servidor de correo

| # | Pregunta | Por qué la necesita SICE | Respuesta |
|---|---|---|---|
| C-1 | Servidor y puerto SMTP para enviar con la cuenta de cada persona (normalmente el 587, de envío autenticado) | Van en `correo.smtp.host` y `correo.smtp.puerto` | `[POR DEFINIR]` |
| C-2 | ¿Exige STARTTLS? | `correo.smtp.starttls`; SICE no manda la contraseña sin cifrar si está en `true` | `[POR DEFINIR]` |
| C-3 | ¿Permite `AUTH` (LOGIN o PLAIN) con la cuenta del Instituto desde una PC de la red? ¿Hay que habilitarlo por cuenta (p. ej., «SMTP autenticado» en Exchange o Microsoft 365)? | Sin eso el servidor rechaza la contraseña aunque sea correcta | `[POR DEFINIR]` |
| C-4 | ¿Forma del usuario para SMTP? ¿Es la misma que para TFS (T-5)? | **Hoy «Mi conexión» guarda un solo usuario para TFS y el correo.** Si las dos formas difieren, se cambia el código antes de encenderlo | `[POR DEFINIR]` |
| C-5 | ¿La cuenta puede enviar con su propia dirección como remitente? ¿Hay límite de destinatarios o de envíos por hora? | Cada correo de estatus lleva al equipo y al jefe en copia | `[POR DEFINIR]` |
| C-6 | Dominios de correo a los que se puede escribir | Van en `correo.dominios`. Un destinatario fuera de la lista detiene el envío completo | `[POR DEFINIR]` |
| C-7 | Opcional: ¿hay un relay institucional con cuenta de servicio? | Solo se usaría para quien no haya capturado su contraseña; si no lo hay, ese correo se descarga como `.eml` | `[POR DEFINIR]` |

## 3. Red: el puerto del portal

| # | Pregunta | Por qué | Respuesta |
|---|---|---|---|
| R-1 | Abrir **TCP 8480 de entrada** en la PC del jefe, perfil de dominio, solo desde la red del área si es posible | El equipo entra a SICE desde su navegador. Los micros y la base siguen escuchando solo en `127.0.0.1` | `[POR DEFINIR]` |
| R-2 | Aprobación de la excepción a RN-20 (el portal escucha en la red) | La pide AGENTS.md (decisión del 22/12/2026) | `[POR DEFINIR]` |
| R-3 | ¿La PC del jefe llega al servidor de TFS (T-1) y al de correo (C-1) en esos puertos? | Si no llega, la conexión termina por tiempo (15 s) y SICE lo avisa sin marcar la contraseña como rechazada | `[POR DEFINIR]` |

Comando para el administrador de la PC (lo mismo que dice el `LEEME.txt` del paquete):

```bat
netsh advfirewall firewall add rule name="SICE servidor" dir=in action=allow protocol=TCP localport=8480 profile=domain,private
```

## Cómo se enciende cuando lleguen los datos

Lo hace el jefe en `C:\SICE-demo\datos-servidor\sice-servidor.properties`, con el Bloc de notas y SICE cerrado. **Ahí no
van contraseñas.**

```properties
tfs.hosts={{servidor de TFS, T-1}}
tfs.api-version={{T-3}}
correo.smtp.habilitado=true
correo.smtp.host={{C-1}}
correo.smtp.puerto={{C-1}}
correo.smtp.starttls={{C-2}}
correo.dominios={{C-6}}
```

Después: abrir SICE servidor y que **una sola persona** pruebe primero:

1. Capturar su contraseña en «Mi conexión».
2. «Sincronizar hallazgos» en Datos de TFS.
3. «Enviarme una prueba» en Correo de estatus.

Solo cuando las dos cosas salgan bien se avisa al resto del equipo. Una prueba aprobada vale para ese envío; el envío
semanal automático lo prende el responsable (regla común 14).

## Para OpenShift (después)

Lo mismo aplica a la Solicitud de Arquitectura (`plan-migracion.md`, sección 5). La diferencia: los datos van en el
ConfigMap, la llave de «Mi conexión» en un Secret (`guia-despliegue.md`, 4.1) y hay que confirmar que el namespace llega a
TFS y al servidor de correo.
