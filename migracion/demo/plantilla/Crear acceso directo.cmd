@echo off
chcp 65001 >nul
cd /d "%~dp0"
title SICE demo - Crear acceso directo

rem Crea en el Escritorio los accesos directos "SICE demo" y "SICE servidor" con el icono de SICE. Si ya existen, los actualiza;
rem no borra nada.
rem Apuntan a jre\bin\javaw.exe con --ventana, sin consola: en algunas PC del Instituto Windows no deja abrir una consola desde
rem un acceso directo ("Memoria insuficiente para ejecutar este programa", visto el 22/12/2026 con el .cmd y con cmd.exe).
rem SICE abre entonces su propia ventana. Tambien deja en esta carpeta "Restablecer contrasena del jefe".

if not exist "%~dp0jre\bin\javaw.exe" (
  echo No encuentro jre\bin\javaw.exe junto a este archivo. Descomprime el paquete completo.
  pause
  exit /b 1
)

set "SICE_DIR=%~dp0"
powershell -NoProfile -Command ^
  "$d = $env:SICE_DIR.TrimEnd('\');" ^
  "$esc = [Environment]::GetFolderPath('Desktop');" ^
  "$sh = New-Object -ComObject WScript.Shell;" ^
  "$jar = [char]34 + (Join-Path $d 'app\sice-demo.jar') + [char]34;" ^
  "foreach ($n in @(@('SICE demo', 'demostracion', '', $esc), @('SICE servidor', 'servidor del equipo', ' --servidor', $esc), @('Restablecer contrasena del jefe', 'restablecer la contrasena del jefe', ' --servidor --restablecer-jefe', $d))) {" ^
  "  $lnk = Join-Path $n[3] ($n[0] + '.lnk'); $ya = Test-Path $lnk;" ^
  "  $s = $sh.CreateShortcut($lnk);" ^
  "  $s.TargetPath = Join-Path $d 'jre\bin\javaw.exe';" ^
  "  $s.Arguments = '-Xmx384m -Dfile.encoding=UTF-8 -jar ' + $jar + ' --ventana' + $n[2];" ^
  "  $s.WorkingDirectory = $d;" ^
  "  $s.IconLocation = (Join-Path $d 'app\sice.ico') + ',0';" ^
  "  $s.Description = 'SICE - Sistema de Coordinacion de Estatus (' + $n[1] + ')';" ^
  "  $s.WindowStyle = 1;" ^
  "  $s.Save();" ^
  "  if ($ya) { 'Acceso directo actualizado: ' + $lnk } else { 'Acceso directo creado: ' + $lnk }" ^
  "}"
if errorlevel 1 (
  echo No se pudo crear el acceso directo. Puedes crearlo a mano: ver el paso 2 de LEEME.txt.
  pause
  exit /b 1
)
echo.
echo Listo. En el Escritorio: "SICE servidor" para el equipo y "SICE demo" para la demostracion.
pause
