<#
.SYNOPSIS
    Levanta el microservicio con las variables de .env, desde PowerShell.

.DESCRIPTION
    Equivalente de run.sh para Windows. Existe porque en PowerShell el comando 'bash' del PATH
    resuelve al de WSL (C:\WINDOWS\system32\bash.exe), que falla con
    "execvpe(/bin/bash) failed: No such file or directory" si no hay distro instalada. Si estas
    en Git Bash, usa run.sh.

    Las variables se leen tal cual del .env: la URL de la base trae '&' y no hay que escaparlo.

.EXAMPLE
    .\run.ps1
#>
$ErrorActionPreference = "Stop"

Set-Location $PSScriptRoot

if (-not (Test-Path ".env")) {
    Write-Error "No hay .env en $PSScriptRoot. Copia .env.example a .env y llena los valores."
    exit 1
}

foreach ($linea in Get-Content ".env") {
    $texto = $linea.Trim()
    if ($texto -eq "" -or $texto.StartsWith("#")) { continue }

    # Solo se parte en el PRIMER '=': la URL de la base trae '=' adentro (?currentSchema=...).
    $corte = $texto.IndexOf("=")
    if ($corte -lt 1) { continue }

    $clave = $texto.Substring(0, $corte).Trim()
    $valor = $texto.Substring($corte + 1)

    Set-Item -Path "Env:$clave" -Value $valor
}

# Saltar las pruebas aqui no es saltarse la verificacion: es arrancar la aplicacion.
# Para verificar va 'mvn test', que es otra cosa.
& mvn -DskipTests spring-boot:run
exit $LASTEXITCODE
