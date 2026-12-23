*** Settings ***
Documentation     Pruebas automáticas del Sistema de Coordinación de Estatus (Robot Framework + Browser/Playwright).
...               Corren SOLO contra la demostración (datos ficticios). Versión: --variable VERSION:flask | html
Resource          ../recursos/comun.resource
Suite Setup       Abrir Sistema
Suite Teardown    Cerrar Sistema
