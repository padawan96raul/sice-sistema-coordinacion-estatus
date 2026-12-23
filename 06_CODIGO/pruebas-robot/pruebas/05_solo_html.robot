*** Settings ***
Documentation     Funciones que solo tiene la versión HTML: firma electrónica y notificaciones.
Resource          ../recursos/comun.resource
Suite Setup       Skip If    '${VERSION}' != 'html'    La firma electrónica y las notificaciones solo están en la versión HTML.
Test Tags         solo-html


*** Variables ***
${PUESTO}         Analista de Pruebas QA (prueba automática)


*** Test Cases ***
El operativo arma su firma electrónica con sus datos
    Entrar Como    operativo
    Ir A    /mi-cuenta
    Check Checkbox    css=input[name=modo][value=datos]
    Fill Text    css=form#f-firma input[name=puesto]    ${PUESTO}
    Get Text    id=firma-vista    *=    ${PUESTO}
    Click    css=form#f-firma button.btn:not(.sec)
    Mensaje Debe Contener    Firma electrónica guardada

La firma aparece al pie del correo
    Entrar Como    operativo
    Abrir Proyecto    ${PROYECTO}
    Ir A Correo Del Proyecto
    Get Text    id=marco >>> body    *=    ${PUESTO}

Sin firma de Outlook el sistema ofrece agregarla
    Entrar Como    jefe
    Ir A    /mi-cuenta
    Get Text    id=firma-estado    *=    Sin firma de Outlook detectada

El jefe ve sus notificaciones
    Entrar Como    jefe
    Click    id=btn-notif
    Wait For Elements State    id=panel-notif    visible
    Ir A    /notificaciones
    Get Element Count    css=main .notif    >    0
