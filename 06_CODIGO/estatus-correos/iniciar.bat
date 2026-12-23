@echo off
chcp 65001 >nul
cd /d "%~dp0"
title SICE - Sistema de Coordinacion de Estatus

rem --- Buscar un Python real (py launcher o python en PATH) ---
set "PY="
py -3 --version >nul 2>&1 && set "PY=py -3"
if not defined PY (
  python --version >nul 2>&1 && set "PY=python"
)
if not defined PY (
  echo.
  echo  ============================================================
  echo   No se encontro Python en esta computadora.
  echo.
  echo   1. Descargalo de https://www.python.org/downloads/
  echo   2. Al instalar, marca la casilla "Add python.exe to PATH"
  echo   3. Cierra esta ventana y vuelve a abrir iniciar.bat
  echo  ============================================================
  echo.
  start "" "https://www.python.org/downloads/"
  pause
  exit /b 1
)

rem --- Crear entorno e instalar Flask la primera vez ---
if not exist ".venv\Scripts\python.exe" (
  if exist ".venv" rmdir /s /q ".venv"
  echo Preparando el sistema por primera vez, espera un momento...
  %PY% -m venv .venv
  if errorlevel 1 goto error
  ".venv\Scripts\python.exe" -m pip install --upgrade pip >nul
  ".venv\Scripts\python.exe" -m pip install -r requirements.txt
  if errorlevel 1 goto error
)

".venv\Scripts\python.exe" app.py
pause
exit /b 0

:error
echo.
echo  No se pudo preparar el sistema. Revisa tu conexion a internet
echo  y vuelve a ejecutar iniciar.bat. Si persiste, envia una captura de esta ventana.
if exist ".venv" rmdir /s /q ".venv"
pause
exit /b 1
