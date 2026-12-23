*** Settings ***
Documentation     El operativo actualiza el estatus semanal de un proyecto.
Resource          ../recursos/comun.resource
Test Setup        Entrar Como    operativo
Test Tags         operativo    estatus


*** Variables ***
${NOTA}           Nota escrita por la prueba automática (dato de ejemplo).
${OBS}            Observación de la prueba automática.


*** Test Cases ***
Actualizar una actividad y la nota general
    Abrir Proyecto    ${PROYECTO}
    Actualizar Actividad    Ejecución de pruebas    En proceso    ${OBS}
    Escribir Nota General    ${NOTA}
    Guardar Estatus

Los cambios guardados se conservan
    Abrir Proyecto    ${PROYECTO}
    Get Property    css=textarea[name=nota]    value    ==    ${NOTA}
    Get Property    css=table#tabla-tareas textarea[name=t_obs] >> nth=2    value    ==    ${OBS}

Una actividad que no existe da un error claro
    Abrir Proyecto    ${PROYECTO}
    Run Keyword And Expect Error    *No encontré la actividad*    Actualizar Actividad    Actividad inexistente XYZ    Concluido
