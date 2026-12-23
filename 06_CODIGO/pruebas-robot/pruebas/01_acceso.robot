*** Settings ***
Documentation     Acceso por perfil y permisos.
Resource          ../recursos/comun.resource
Test Tags         acceso    humo


*** Test Cases ***
El operativo entra y ve sus proyectos
    Entrar Como    operativo
    Ir A    /mis-proyectos
    Get Text    css=main h1 >> nth=0    ==    Mis proyectos
    Get Element Count    css=main h2 a    >    0

El jefe de área entra y ve su equipo
    Entrar Como    jefe
    Ir A    /equipo
    Get Text    css=main h1 >> nth=0    matches    (?i)equipo

El operativo no puede abrir pantallas del jefe
    Entrar Como    operativo
    Ir A    /cuentas
    Get Text    css=main    *=    Sin permiso
