---
name: operar-sistema-estatus
description: "[propuesto] Opera el Sistema de correos de estatus (v4.12) de punta a punta: instala, registra proyectos, captura el estatus semanal, revisa y envía el correo con aprobación. Úsala cuando haya que preparar o enviar el estatus semanal de un proyecto de pruebas QA."
---
# Operar el sistema de correos de estatus

Estado: **[propuesto]**. No existía una skill en las fuentes.

## Antes de empezar
- Lee `01_PROCESO/MD_MAESTRO_Sistema_Correos_Estatus.md` (procesos PR-01…PR-13, reglas RN-01…RN-23).
- Trabaja en la PC del operativo o en la demostración (`demo.bat`, puerto 5001). Nunca en datos reales sin permiso.

## Pasos
1. **Arranque (PR-01).** Ejecuta `iniciar.bat` (Windows) o `./iniciar.sh`. Abre `http://127.0.0.1:5000`. Corre `python app.py --humo`; si falla, detente y reporta.
2. **Cuenta (PR-02).** Inicia sesión con la cuenta que te den. No crees cuentas sin instrucción.
3. **Proyecto (PR-04).** «Mis proyectos → + Nuevo proyecto». Llena nombre, daily, líder, integrantes, Para, días y hora (por defecto jueves 18:00). Guarda.
4. **TFS (PR-05).** «Datos de TFS»: carga el export (Opción 2) o la captura (Opción 1). Valida antes con la skill `importar-datos-tfs`.
5. **Estatus (PR-06).** «Estatus»: Análisis, actividades, ejecución. Si hay Excel (sistema o SGMP), valídalo con `validar-formato-ejecucion` y cárgalo con «⬆ Cargar Excel lleno». Revisa que Diseño y Total cuadren con RN-01…RN-05.
6. **Revisión (PR-07).** «Correo y envío»: revisa De, Para, CC, asunto y cuerpo con los criterios DOC-01 (03_FORMATOS_DOCUMENTOS). Usa «Enviarme una prueba».
7. **Envío (PR-08).** Pide aprobación explícita al operativo. Solo entonces «Enviar ahora». Si no hay aprobación, deja el envío automático o «Descargar .eml».
8. **Registro.** Revisa «Historial»: estado `enviado`, `borrador`, `modo prueba` o `error` con detalle.

## Reglas que no se rompen
- No envíes correos reales sin aprobación por envío.
- No inventes porcentajes ni casos; todo sale de la captura o de archivos validados.
- No borres datos: «Limpiar» solo con confirmación y avisa que existe «Deshacer».
- No guardes contraseñas ni tokens en archivos.
