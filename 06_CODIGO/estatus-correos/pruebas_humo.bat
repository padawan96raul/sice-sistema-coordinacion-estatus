@echo off
chcp 65001 >nul
cd /d "%~dp0"
title Pruebas de humo - SICE
if not exist ".venv\Scripts\python.exe" (
  echo Primero ejecuta iniciar.bat para preparar el sistema.
  pause
  exit /b 1
)
".venv\Scripts\python.exe" app.py --humo --outlook
echo.
pause
