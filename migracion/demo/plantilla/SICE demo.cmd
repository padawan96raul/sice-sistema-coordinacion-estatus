@echo off
chcp 65001 >nul
cd /d "%~dp0"
title SICE demo - para detenerlo, cierra esta ventana

if not exist "%~dp0jre\bin\java.exe" (
  echo No encuentro jre\bin\java.exe junto a este archivo. Descomprime el paquete completo y vuelve a intentar.
  pause
  exit /b 1
)

"%~dp0jre\bin\java.exe" -Xmx384m -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -jar "%~dp0app\sice-demo.jar"

echo.
echo SICE demo se detuvo. Si fue un error, los registros estan en la carpeta datos\registros.
pause
