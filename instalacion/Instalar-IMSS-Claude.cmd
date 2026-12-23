@echo off
setlocal EnableExtensions
chcp 65001 >nul
title Instalar marketplace IMSS para Claude Code

rem Reinstala el marketplace "imss" (repo IA-DIDT del TFS) y sus plugins, segun INSTALAR.md.
rem No pide ni guarda contrasenas: git usa la sesion de Windows. Si git las pide, se escriben solo en su ventana.

set "MARKETPLACE={{URL_MARKETPLACE_IMSS}}#develop"
set "PLUGINS=imss-base imss-desarrollo imss-bd imss-ux imss-qa imss-documentacion gpia-conocimiento"

echo.
echo === 1. Requisitos ===
call :requisito node   "Node 18 o posterior: https://nodejs.org"
call :requisito git    "Git para Windows (incluye Git Bash): https://git-scm.com"
call :requisito claude "Claude Code 2.1.295 o posterior"
if defined FALTA goto :fallo
node --version
git --version
call claude --version
python --version >nul 2>&1 || echo AVISO: Python 3 no esta en el PATH. imss-ux e imss-desarrollo lo necesitan.

echo.
echo === 2. Quitar el marketplace imss anterior, si lo hay ===
call claude plugin marketplace remove imss >nul 2>&1
echo Listo.

echo.
echo === 3. Agregar el marketplace desde el TFS ===
call claude plugin marketplace add "%MARKETPLACE%"
if errorlevel 1 (
    echo No se pudo agregar el marketplace. Revisa que estes en la red del IMSS y tengas acceso de lectura a IA-DIDT.
    goto :fallo
)

echo.
echo === 4. Instalar los plugins ===
set "ERRORES="
for %%P in (%PLUGINS%) do (
    echo -- %%P
    call claude plugin install %%P@imss || set "ERRORES=1"
)

echo.
echo === 5. Resultado ===
call claude plugin list
echo.
if defined ERRORES (
    echo Algun plugin no se instalo. Revisa los mensajes de arriba.
) else (
    echo Instalacion terminada. Abre Claude Code y comprueba con:  /imss-base:imss-guardrails
)
echo.
pause
exit /b 0

:requisito
where %1 >nul 2>&1 || (echo FALTA %1 - %~2 & set "FALTA=1")
exit /b 0

:fallo
echo.
echo La instalacion no termino. Corrige lo de arriba y vuelve a dar doble clic.
pause
exit /b 1
