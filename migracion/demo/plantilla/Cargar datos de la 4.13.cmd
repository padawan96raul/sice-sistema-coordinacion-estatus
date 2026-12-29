@echo off
chcp 65001 >nul
cd /d "%~dp0"
title SICE servidor - cargar los datos de la version 4.13

rem Carga en SICE servidor los proyectos, cuentas, historial, TFS y capturas de una PC que usaba la version 4.13.
rem Se arrastra su archivo estatus.db sobre este archivo (la carpeta "adjuntos" y un mapa-cuentas.csv de al lado se toman solos).
rem Primero simula y muestra el reporte; solo carga si confirmas. Antes de cargar guarda un respaldo de SICE.

set "BD413=%~1"
if "%BD413%"=="" (
  echo Arrastra el archivo estatus.db de la 4.13 sobre "Cargar datos de la 4.13.cmd",
  echo o escribe su ruta completa y presiona Enter.
  set /p "BD413=estatus.db: "
)
if "%BD413%"=="" exit /b 1

echo.
echo Antes de seguir, cierra la ventana de "SICE servidor".
echo.
echo Algunos datos de la 4.13 pueden no tener duenio (proyectos de un usuario borrado, envios de un proyecto borrado).
echo   1 = no cargarlos (se cuentan en el reporte)
echo   2 = cargarlos en la cuenta "migracion", en el proyecto pausado "Proyectos eliminados (migracion)"
choice /c 12 /n /m "Elige 1 o 2: "
if errorlevel 2 (set "HUERFANOS=cuenta-migracion") else (set "HUERFANOS=omitir")

set "JAVA=%~dp0jre\bin\java.exe"
set "OPC=-Xmx384m -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8"
"%JAVA%" %OPC% -jar "%~dp0app\sice-demo.jar" --servidor --cargar-413 "%BD413%" --huerfanos %HUERFANOS%
if errorlevel 1 (
  pause
  exit /b 1
)
choice /c SN /n /m "Revisa el reporte. Cargar de verdad? (S/N): "
if errorlevel 2 exit /b 0
"%JAVA%" %OPC% -jar "%~dp0app\sice-demo.jar" --servidor --cargar-413 "%BD413%" --huerfanos %HUERFANOS% --ejecutar
pause
