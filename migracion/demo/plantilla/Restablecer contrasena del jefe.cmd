@echo off
chcp 65001 >nul
cd /d "%~dp0"
title SICE servidor - restablecer la contrasena del jefe

rem Para el jefe que olvido su contrasena (nadie mas se la puede restablecer desde Cuentas).
rem Arranca el servidor, genera una contrasena temporal nueva, la muestra solo en esta ventana y deja SICE abierto.

echo Antes de seguir, cierra la ventana de "SICE servidor" si esta abierta.
pause
call "%~dp0SICE servidor.cmd" --restablecer-jefe
