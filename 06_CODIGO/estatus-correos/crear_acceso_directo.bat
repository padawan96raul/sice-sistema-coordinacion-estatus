@echo off
chcp 65001 >nul
cd /d "%~dp0"
title SICE - Crear acceso directo

rem Crea en el Escritorio el acceso directo "SICE - Sistema de Coordinacion de Estatus"
rem que abre iniciar.bat con el icono static\img\sice.ico. No borra nada: si ya existe, lo actualiza.

if not exist "%~dp0iniciar.bat" (
  echo No encuentro iniciar.bat junto a este archivo. Corre este archivo desde la carpeta estatus-correos.
  pause
  exit /b 1
)
if not exist "%~dp0static\img\sice.ico" (
  echo No encuentro el icono static\img\sice.ico. Genera el icono con 05_HERRAMIENTAS\generar_icono_sice.py.
  pause
  exit /b 1
)

set "SICE_DIR=%~dp0"
powershell -NoProfile -Command ^
  "$d = $env:SICE_DIR.TrimEnd('\');" ^
  "$esc = [Environment]::GetFolderPath('Desktop');" ^
  "$lnk = Join-Path $esc 'SICE - Sistema de Coordinacion de Estatus.lnk';" ^
  "$ya = Test-Path $lnk;" ^
  "$s = (New-Object -ComObject WScript.Shell).CreateShortcut($lnk);" ^
  "$s.TargetPath = Join-Path $d 'iniciar.bat';" ^
  "$s.WorkingDirectory = $d;" ^
  "$s.IconLocation = (Join-Path $d 'static\img\sice.ico') + ',0';" ^
  "$s.Description = 'SICE - Sistema de Coordinacion de Estatus';" ^
  "$s.WindowStyle = 1;" ^
  "$s.Save();" ^
  "if ($ya) { 'Acceso directo actualizado: ' + $lnk } else { 'Acceso directo creado: ' + $lnk }"
if errorlevel 1 (
  echo No se pudo crear el acceso directo. Puedes crearlo a mano: clic derecho en iniciar.bat, Enviar a, Escritorio.
  pause
  exit /b 1
)
echo.
echo Listo. Abre SICE con doble clic en el icono del Escritorio.
pause
