*** Settings ***
Documentation     ROBOT QUE OPERA EL SISTEMA: actualiza el estatus semanal de tus proyectos a partir
...               de un archivo (CSV o Excel) y, según la columna «accion», guarda, descarga el .eml,
...               se envía una prueba o envía a los destinatarios.
...
...               Seguridad: fuera de la demostración el robot NO envía correos salvo con
...               --variable PERMITIR_ENVIO:True. La contraseña se toma de la variable de entorno
...               ESTATUS_CLAVE (nunca se escribe en los archivos).
Resource          ../recursos/comun.resource
Suite Setup       Abrir Sistema
Suite Teardown    Cerrar Sistema


*** Variables ***
${ARCHIVO}        ${CURDIR}/../datos/estatus_semanal_ejemplo.csv


*** Tasks ***
Actualizar el estatus semanal desde el archivo
    ${proyectos}=    Leer Estatus Semanal    ${ARCHIVO}
    Log    ${proyectos.__len__()} proyecto(s) en ${ARCHIVO}    console=True
    Entrar Como    operativo
    VAR    @{fallas}
    FOR    ${p}    IN    @{proyectos}
        TRY
            Procesar Proyecto    ${p}
            Log    OK · ${p}[proyecto] · ${p}[accion]    console=True
        EXCEPT    AS    ${error}
            Take Screenshot    filename=error-{index}
            Log    FALLA · ${p}[proyecto]: ${error}    level=WARN
            Append To List    ${fallas}    ${p}[proyecto]: ${error}
        END
    END
    Descargar Respaldo
    IF    ${fallas}    Fail    No se completaron ${fallas.__len__()} proyecto(s):\n${{ "\\n".join($fallas) }}


*** Keywords ***
Procesar Proyecto
    [Arguments]    ${p}
    Abrir Proyecto    ${p}[proyecto]
    FOR    ${a}    IN    @{p}[actividades]
        Actualizar Actividad    ${a}[actividad]    ${a}[estado]    ${a}[observaciones]
    END
    IF    $p['nota']    Escribir Nota General    ${p}[nota]
    Guardar Estatus
    IF    '${p}[accion]' == 'guardar'    RETURN
    Ir A Correo Del Proyecto
    IF    '${p}[accion]' == 'eml'
        ${nombre}=    Nombre De Archivo    ${p}[proyecto]    eml
        ${ruta}=    Descargar Correo Eml    ${nombre}
        Log    Correo listo para abrir en Outlook: ${ruta}    console=True
    ELSE IF    '${p}[accion]' == 'prueba'
        Enviarme Una Prueba
    ELSE IF    '${p}[accion]' == 'enviar'
        Enviar A Los Destinatarios
    END
    Take Screenshot    filename=estatus-{index}
