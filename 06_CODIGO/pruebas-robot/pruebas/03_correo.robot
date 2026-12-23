*** Settings ***
Documentation     Correo de estatus: vista, .eml y envío de prueba (en la demostración no se envía nada).
Resource          ../recursos/comun.resource
Test Setup        Entrar Como    operativo
Test Tags         operativo    correo


*** Test Cases ***
El correo se puede descargar como .eml
    Abrir Proyecto    ${PROYECTO}
    Ir A Correo Del Proyecto
    ${ruta}=    Descargar Correo Eml    prueba_estatus.eml
    ${eml}=    Get File    ${ruta}
    Should Contain    ${eml}    Subject:
    Should Contain    ${eml}    text/html

Enviarme una prueba en la demostración
    Skip If    not ${DEMO}    Solo en la demostración.
    Abrir Proyecto    ${PROYECTO}
    Ir A Correo Del Proyecto
    Enviarme Una Prueba
    Mensaje Debe Contener    prueba

El envío queda en el historial
    Ir A    /historial
    Get Text    css=main h1 >> nth=0    *=    Historial
    Get Element Count    css=main table tbody tr    >    0

Fuera de la demostración no se envía sin permiso
    [Documentation]    Verifica el candado del robot sin tocar Outlook.
    VAR    ${DEMO}    ${False}    scope=TEST
    Run Keyword And Expect Error    *Envío bloqueado*    Verificar Permiso De Envio
