*** Settings ***
Documentation     Palabras clave propias del sistema instalado (Flask).


*** Keywords ***
Preparar Version
    No Operation

Ir A
    [Arguments]    ${ruta}
    Go To    ${URL_FLASK}${ruta}
    Wait For Elements State    css=main h1, main h2 >> nth=0    visible

Entrar Como
    [Documentation]    En la demostración usa el selector de perfil; fuera de ella, las variables de
    ...    entorno ESTATUS_USUARIO y ESTATUS_CLAVE (la contraseña nunca va escrita en los archivos).
    [Arguments]    ${rol}=operativo
    IF    ${DEMO}
        Go To    ${URL_FLASK}/demostracion/perfil/${rol}
    ELSE
        Go To    ${URL_FLASK}/login
        Fill Text    css=input[name=usuario]    %{ESTATUS_USUARIO}
        Fill Secret    css=input[name=clave]    %ESTATUS_CLAVE
        Click    css=form button:has-text("Entrar")
    END
    Wait For Elements State    css=main h1, main h2 >> nth=0    visible

Cerrar Sesion
    Click    css=button.btn-salir

Confirmar Y Enviar
    Handle Future Dialogs    action=accept
    Click    css=button[name=modo][value=todos]
    Wait For Elements State    css=.flash >> nth=0    visible    timeout=90s

Descargar Respaldo
    Log    En el sistema instalado los datos ya quedan guardados en su base de datos.
