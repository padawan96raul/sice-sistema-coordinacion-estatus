*** Settings ***
Documentation     Palabras clave comunes del Sistema de Coordinación de Estatus.
...               Las que cambian entre versiones (Flask / HTML) están en flask.resource y html.resource
...               con los mismos nombres; se elige con la variable VERSION (flask | html).
Library           Browser    timeout=10s
Library           OperatingSystem
Library           String
Library           Collections
Library           ${CURDIR}/LectorEstatus.py
Resource          ${CURDIR}/${VERSION}.resource


*** Variables ***
${VERSION}            flask
# Sistema instalado (Flask): la demostración corre en el puerto 5001 (demo.bat)
${URL_FLASK}          http://127.0.0.1:5001
# Versión HTML: ruta del index.html
${RUTA_HTML}          ${CURDIR}/../../version-html/index.html
# Solo versión HTML: respaldo .json a cargar antes de operar y usuario con el que entrar
${RESPALDO}           ${EMPTY}
${USUARIO_HTML}       ${EMPTY}
# True = demostración con datos ficticios (entra por el selector de perfil, sin contraseña)
${DEMO}               ${True}
# chromium + canal msedge usa el Microsoft Edge ya instalado en Windows (no descarga navegadores)
${NAVEGADOR}          chromium
${CANAL}              msedge
${HEADLESS}           ${True}
# Opcional: ruta de un navegador Chromium/Chrome/Edge específico (deja CANAL vacío si la usas)
${RUTA_NAVEGADOR}     ${EMPTY}
${PROYECTO}           Receta Colectiva
# Fuera de la demostración, el robot NO envía correos salvo que pongas PERMITIR_ENVIO:True
${PERMITIR_ENVIO}     ${False}
${DESCARGAS}          ${OUTPUT_DIR}${/}descargas


*** Keywords ***
Abrir Sistema
    [Documentation]    Abre el navegador y entra al sistema (versión según VERSION).
    VAR    &{opciones}    headless=${HEADLESS}
    IF    $CANAL    Set To Dictionary    ${opciones}    channel=${CANAL}
    IF    $RUTA_NAVEGADOR    Set To Dictionary    ${opciones}    executablePath=${RUTA_NAVEGADOR}
    New Browser    ${NAVEGADOR}    &{opciones}
    New Context    acceptDownloads=True    viewport={'width': 1280, 'height': 900}    locale=es-MX
    New Page    about:blank
    Create Directory    ${DESCARGAS}
    Preparar Version

Cerrar Sistema
    Close Browser    ALL

Abrir Proyecto
    [Documentation]    Desde «Mis proyectos» abre la pestaña Estatus del proyecto indicado.
    [Arguments]    ${nombre}
    Ir A    /mis-proyectos
    ${n}=    Get Element Count    css=main h2 a:has-text("${nombre}")
    IF    ${n} == 0    Fail    No encontré el proyecto «${nombre}» en Mis proyectos.
    Click    css=main h2 a:has-text("${nombre}") >> nth=0
    Wait For Elements State    css=form#form-avance    visible

Actualizar Actividad
    [Documentation]    Cambia el estado y/o las observaciones de la actividad cuyo nombre contiene el texto.
    [Arguments]    ${actividad}    ${estado}=${EMPTY}    ${observaciones}=${EMPTY}
    ${i}=    Evaluate JavaScript    ${None}
    ...    (t) => { const n = s => s.normalize('NFD').replace(/[\\u0300-\\u036f]/g, '').toLowerCase(); return [...document.querySelectorAll('#tabla-tareas tbody tr')].findIndex(tr => { const x = tr.querySelector('input[name=t_desc]'); return x && n(x.value).includes(n(t)); }); }
    ...    arg=${actividad}
    IF    ${i} < 0    Fail    No encontré la actividad «${actividad}» en el proyecto.
    ${fila}=    Set Variable    css=table#tabla-tareas tbody tr >> nth=${i}
    IF    $estado    Select Options By    ${fila} >> select[name=t_estado]    label    ${estado}
    IF    $observaciones    Fill Text    ${fila} >> textarea[name=t_obs]    ${observaciones}

Escribir Nota General
    [Arguments]    ${texto}
    Fill Text    css=textarea[name=nota]    ${texto}

Guardar Estatus
    Click    css=form#form-avance button:has-text("Guardar") >> nth=0
    Mensaje Debe Contener    guardado

Mensaje Debe Contener
    [Arguments]    ${texto}
    Wait For Elements State    css=.flash:has-text("${texto}") >> nth=0    visible    timeout=30s

Ir A Correo Del Proyecto
    Click    css=nav.tabs-proy a:has-text("Correo y envío") >> nth=0
    Wait For Elements State    text=Enviarme una prueba >> nth=0    visible

Descargar Correo Eml
    [Documentation]    Descarga el correo como .eml (se abre con Outlook) y devuelve la ruta.
    [Arguments]    ${nombre}=estatus.eml
    ${promesa}=    Promise To Wait For Download    saveAs=${DESCARGAS}${/}${nombre}
    Click    text=Descargar .eml >> nth=0
    ${archivo}=    Wait For    ${promesa}
    File Should Exist    ${archivo}[saveAs]
    RETURN    ${archivo}[saveAs]

Verificar Permiso De Envio
    IF    not ${DEMO} and not ${PERMITIR_ENVIO}
        Fail    Envío bloqueado: fuera de la demostración el robot solo envía con --variable PERMITIR_ENVIO:True
    END

Enviarme Una Prueba
    Verificar Permiso De Envio
    Click    text=Enviarme una prueba >> nth=0
    Wait For Elements State    css=.flash >> nth=0    visible    timeout=90s

Enviar A Los Destinatarios
    Verificar Permiso De Envio
    Confirmar Y Enviar

Nombre De Archivo
    [Arguments]    ${texto}    ${extension}
    ${s}=    Evaluate    re.sub(r'[^A-Za-z0-9]+', '_', unicodedata.normalize('NFD', $texto).encode('ascii', 'ignore').decode()).strip('_')    modules=re,unicodedata
    RETURN    ${s}.${extension}
