@echo off
chcp 65001 >nul
cd /d "%~dp0"
title Pruebas Robot - instalar
if not exist ".venv\Scripts\python.exe" (
  python -m venv .venv || (echo No se encontró Python 3.10+. & pause & exit /b 1)
)
".venv\Scripts\python.exe" -m pip install --upgrade pip
".venv\Scripts\python.exe" -m pip install -r requirements.txt || (echo No se pudo instalar. Revisa el proxy o pide los paquetes a soporte. & pause & exit /b 1)
echo.
echo Listo. Se usará el Microsoft Edge instalado (no se descargan navegadores).
pause
