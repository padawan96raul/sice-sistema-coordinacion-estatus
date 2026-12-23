# Versión HTML sin servidor

`index.html` es el sistema completo en un solo archivo (HTML, CSS y JavaScript). Se abre con doble clic, sin instalar nada y sin internet. Usa datos de ejemplo ficticios.

| Tema | Cómo funciona aquí |
|---|---|
| Acceso | Selector de perfil (Operativo / Jefe de área), sin contraseñas. |
| Datos | Se guardan en el navegador (localStorage). Respaldo y restauración en .json desde Configuración. |
| Carpeta del equipo | El operativo descarga su estatus (.json) y el jefe lo carga en Configuración. |
| Envío de correos | Simulado: queda en el historial. Se descarga como .eml (o .html dentro de claude.ai). |
| TFS | Se cargan datos pegados, CSV o XLSX y la imagen. No hay consulta con Windows ni OCR. |
| Excel | Genera y lee el formato del sistema y el SGMP con los mismos criterios. |
| Aspecto | Tema IMSS (Cartillas), igual que el sistema Flask; ver 03_FORMATOS_DOCUMENTOS/tema-imss. |

Diferencias con el sistema Flask (v4.12):
- Agrega en «Correos del equipo» la columna Actualización: Enviado actualizado (verde), Enviado sin actualizar (amarillo), Con error (rojo), No actualizado · por enviar (amarillo), con filtros y conteos. [solo en esta versión]
- Notificaciones de cualquier acción o petición (campana en el encabezado, página «Notificaciones», aviso del navegador opcional). [solo en esta versión]
- Encabezado en dos filas (marca y sesión; pestañas del perfil). [solo en esta versión]
- Firma electrónica por cuenta (operativo y jefe) al pie del correo: usar la firma de Outlook (detecta la de `%APPDATA%\Microsoft\Signatures`; si no hay, avisa y ofrece agregarla), subir imagen o armarla con datos. El .eml lleva las imágenes incrustadas. [solo en esta versión; el sistema Flask envía sin firma porque no abre la ventana de Outlook]
- No incluye Outlook, TFS con Windows, OCR ni lectura de carpetas.
- Pruebas automáticas y robot: ver `../pruebas-robot/LEEME.md`.

Fuente del código: se construye uniendo las partes del estilo y del script; este archivo ya es el resultado final.
