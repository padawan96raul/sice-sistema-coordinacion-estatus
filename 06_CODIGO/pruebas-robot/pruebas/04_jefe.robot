*** Settings ***
Documentation     Pantallas del jefe de área.
Resource          ../recursos/comun.resource
Test Setup        Entrar Como    jefe
Test Template     La pantalla del jefe abre
Test Tags         jefe


*** Test Cases ***                RUTA                 TÍTULO
Mi equipo                         /equipo              (?i)equipo
Correos del equipo                /equipo/correos      (?i)correos
Dashboard del equipo              /equipo/dashboard    (?i)dashboard
Cuentas de acceso                 /cuentas             (?i)cuentas


*** Keywords ***
La pantalla del jefe abre
    [Arguments]    ${ruta}    ${titulo}
    Ir A    ${ruta}
    Get Text    css=main h1 >> nth=0    matches    ${titulo}
