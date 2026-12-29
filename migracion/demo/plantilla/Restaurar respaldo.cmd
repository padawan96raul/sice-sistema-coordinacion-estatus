@echo off
chcp 65001 >nul
cd /d "%~dp0"
title SICE servidor - restaurar un respaldo

rem Regresa la base de SICE servidor a un respaldo (sice-respaldo-AAAAMMDD-HHMMSS.zip, con su .sha256 al lado).
rem Antes guarda un respaldo del estado actual ("antes-de-restaurar") en la misma carpeta, por si hay que regresar.
rem Se puede arrastrar el .zip sobre este archivo.

set "RESPALDO=%~1"
if "%RESPALDO%"=="" (
  echo Arrastra el archivo sice-respaldo-....zip sobre "Restaurar respaldo.cmd",
  echo o escribe su ruta completa y presiona Enter.
  set /p "RESPALDO=Respaldo: "
)
if "%RESPALDO%"=="" exit /b 1

echo.
echo Antes de seguir, cierra la ventana de "SICE servidor". Lo capturado despues de ese respaldo se pierde
echo (queda guardado en el respaldo "antes-de-restaurar").
pause
"%~dp0jre\bin\java.exe" -Xmx384m -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -jar "%~dp0app\sice-demo.jar" --servidor --restaurar "%RESPALDO%"
pause
