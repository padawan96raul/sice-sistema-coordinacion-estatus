@echo off
chcp 65001 >nul
cd /d "%~dp0"
title SICE - Sistema de Coordinacion de Estatus - DEMOSTRACION
if not exist ".venv\Scripts\python.exe" (
  echo Primero ejecuta iniciar.bat una vez para preparar el sistema.
  pause
  exit /b 1
)
set ESTATUS_DEMO=1
".venv\Scripts\python.exe" app.py
pause
