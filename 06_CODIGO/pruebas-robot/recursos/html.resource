*** Settings ***
Documentation     Palabras clave propias de la versión HTML (un solo index.html; datos en el navegador).


*** Variables ***
${URL_HTML}       ${EMPTY}


*** Keywords ***
Preparar Version
    File Should Exist    ${RUTA_HTML}    No existe el index.html: indica la ruta con --variable RUTA_HTML:C:/ruta/index.html
    ${uri}=    Evaluate    pathlib.Path($RUTA_HTML).resolve().as_uri()    modules=pathlib
    Set Global Variable    ${URL_HTML}    ${uri}
    Go To    ${URL_HTML}
    IF    $RESPALDO    Restaurar Respaldo    ${RESPALDO}

Ir A
    [Arguments]    ${ruta}
    Cerrar Avisos
    Go To    ${URL_HTML}#${ruta}
    Wait For Elements State    css=main h1, main h2 >> nth=0    visible
    Cerrar Avisos

Entrar Como
    [Documentation]    Demostración: perfil operativo o jefe. Con respaldo: la cuenta USUARIO_HTML.
    [Arguments]    ${rol}=operativo
    IF    $USUARIO_HTML
        Go To    ${URL_HTML}#/login
        ${hay}=    Get Element Count    css=button.persona
        IF    ${hay} == 0
            Cerrar Sesion
            Wait For Elements State    css=button.persona >> nth=0    visible
        END
        ${n}=    Get Element Count    css=button.persona:has-text("${USUARIO_HTML}")
        IF    ${n} == 0    Fail    No hay una cuenta activa «${USUARIO_HTML}» en los datos del navegador.
        Click    css=button.persona:has-text("${USUARIO_HTML}") >> nth=0
    ELSE
        Go To    ${URL_HTML}#/perfil/${rol}
    END
    Wait For Elements State    css=main h1, main h2 >> nth=0    visible
    Cerrar Avisos

Cerrar Avisos
    [Documentation]    Cierra avisos informativos (p. ej. «Bienvenido(a)») que tapan la pantalla.
    FOR    ${_}    IN RANGE    3
        ${n}=    Get Element Count    css=#capa .ventana
        IF    ${n} == 0    BREAK
        Click    css=#capa .ventana .btn:not(.sec) >> nth=-1
    END

Cerrar Sesion
    Click    id=btn-salir

Confirmar Y Enviar
    Click    id=btn-enviar
    Click    css=.ventana [data-r='1']
    Wait For Elements State    css=.flash >> nth=0    visible    timeout=90s

Restaurar Respaldo
    [Documentation]    Carga en el navegador del robot un respaldo .json descargado desde Configuración.
    [Arguments]    ${archivo}
    File Should Exist    ${archivo}
    Go To    ${URL_HTML}#/perfil/operativo
    Ir A    /configuracion
    Upload File By Selector    id=arch-respaldo    ${archivo}
    Click    css=.ventana [data-r='1']
    Mensaje Debe Contener    Respaldo restaurado

Descargar Respaldo
    [Documentation]    Descarga los datos actualizados para restaurarlos en tu navegador (Configuración → Restaurar respaldo).
    Ir A    /configuracion
    ${promesa}=    Promise To Wait For Download    saveAs=${DESCARGAS}${/}respaldo_actualizado.json
    Click    id=btn-respaldo
    ${archivo}=    Wait For    ${promesa}
    Log    Respaldo con los cambios del robot: ${archivo}[saveAs]    console=True
