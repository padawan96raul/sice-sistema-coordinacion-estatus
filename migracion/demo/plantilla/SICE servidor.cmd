@echo off
chcp 65001 >nul
cd /d "%~dp0"
title SICE servidor del equipo - mientras esta ventana este abierta, el equipo puede entrar

rem Servidor del equipo (decision del 22/12/2026): SICE corre en esta PC y el equipo entra desde su navegador.
rem Sus datos van en datos-servidor y nunca se mezclan con la demostracion (carpeta datos).

if not exist "%~dp0jre\bin\java.exe" (
  echo No encuentro jre\bin\java.exe junto a este archivo. Descomprime el paquete completo y vuelve a intentar.
  pause
  exit /b 1
)

"%~dp0jre\bin\java.exe" -Xmx384m -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -jar "%~dp0app\sice-demo.jar" --servidor %*

echo.
echo SICE servidor se detuvo. Si fue un error, los registros estan en la carpeta datos-servidor\registros.
pause
