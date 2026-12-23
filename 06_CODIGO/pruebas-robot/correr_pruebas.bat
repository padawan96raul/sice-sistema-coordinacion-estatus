@echo off
chcp 65001 >nul
cd /d "%~dp0"
title Pruebas Robot - pruebas automaticas
rem Uso: correr_pruebas.bat [flask|html]   (por defecto flask; antes abre demo.bat)
set VERSION=%1
if "%VERSION%"=="" set VERSION=flask
if not exist ".venv\Scripts\python.exe" (echo Primero ejecuta instalar.bat & pause & exit /b 1)
".venv\Scripts\python.exe" -m robot --outputdir "resultados\%VERSION%" --variable VERSION:%VERSION% pruebas
echo.
echo Reporte: resultados\%VERSION%\report.html
start "" "resultados\%VERSION%\report.html"
pause
