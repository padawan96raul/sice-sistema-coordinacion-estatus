# SICE · Correo, envío e historial

## Propósito
Armar el correo de estatus, revisarlo y enviarlo por Outlook a mano o en el día y hora programados.

## Pantalla
`/proyectos/<pid>/vista-previa` (De, Para, CC, asunto y cuerpo; enviarme una prueba; enviar ahora),
`/proyectos/<pid>/correo.html`, `/proyectos/<pid>/descargar.eml`, `/historial`.

## API
Las tres rutas `GET` del proyecto, más las acciones `POST` de la vista previa. Conector `outlook.py`
(PowerShell con `-EncodedCommand`, sin `shell=True`). Programador: `revisar_envios` cada 30 s.

## Datos
`historial` (fecha, origen, destinatarios, asunto, estado, detalle, `sin_cambios`), `estatus_semanal` (una
fila por proyecto y semana), `proyectos.ultimo_envio`, `proyectos.huella_envio`.

## Reglas
- RN-11: una vez por día programado, desde la hora; «Enviar ahora» ese día cuenta como el envío.
- RN-12: si la PC estuvo apagada, envía al abrir ese mismo día; si pasó el día, no.
- RN-14: la copia al jefe se agrega a CC sin duplicar. F-042: el líder nunca va en CC.
- RN-15: «sin cambios» si la huella es igual a la del envío anterior; aviso 48 h antes.
- RN-23: el correo solo lleva estilos en línea.
- F-043: «Enviarme una prueba» no cuenta como envío ni cambia la huella. F-044: el `.eml` lleva `X-Unsent: 1`.
- Saludo automático: antes de las 12 «Buenos días», antes de las 19 «Buenas tardes», si no «Buenas noches».

## Lo que salió bien
La huella detecta el correo que sale igual que la semana anterior, y lo ven el operativo y el jefe.

## Retos
Outlook clásico debe estar abierto a la hora del envío; si no, el error queda en el historial.

## Pendientes
DU-06: el «nuevo Outlook» no tiene COM; sin él, el sistema no envía.

## Relacionados
`06-estatus-semanal.md`, `03-configuracion.md`, `08-equipo-jefe.md`.
