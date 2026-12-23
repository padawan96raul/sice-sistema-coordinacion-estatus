@echo off
chcp 65001 >nul
cd /d "%~dp0"
title Pruebas Robot - robot de estatus semanal
rem Uso: correr_robot.bat [archivo.csv|xlsx] [flask|html]
rem Por defecto: datos\estatus_semanal_ejemplo.csv contra la demostracion Flask (demo.bat).
set ARCHIVO=%~f1
if "%~1"=="" set ARCHIVO=%~dp0datos\estatus_semanal_ejemplo.csv
set VERSION=%2
if "%VERSION%"=="" set VERSION=flask
if not exist ".venv\Scripts\python.exe" (echo Primero ejecuta instalar.bat & pause & exit /b 1)
".venv\Scripts\python.exe" -m robot --outputdir "resultados\robot_%VERSION%" --variable VERSION:%VERSION% --variable "ARCHIVO:%ARCHIVO%" --variable HEADLESS:False robot
echo.
echo Detalle: resultados\robot_%VERSION%\log.html   Descargas: resultados\robot_%VERSION%\descargas
pause
