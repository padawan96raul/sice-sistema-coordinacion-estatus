# Crea .env para el Compose de la demo, con el secreto del token y la clave de los usuarios demo generados al azar en esta
# máquina. No lo sobrescribe si ya existe.
$ErrorActionPreference = 'Stop'
Set-Location -Path $PSScriptRoot
if (Test-Path .env) { Write-Output '.env ya existe: no se toca.'; exit 0 }
function Azar([int]$n) {
    $letras = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789'.ToCharArray()
    $bytes = New-Object byte[] $n
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    -join ($bytes | ForEach-Object { $letras[$_ % $letras.Length] })
}
function Llave {
    # PowerShell 5.1 (.NET Framework) no tiene RandomNumberGenerator.GetBytes(n): se llena un arreglo.
    $bytes = New-Object byte[] 32
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    [Convert]::ToBase64String($bytes)
}
@(
    'TZ=America/Mexico_City'
    'SICE_BUILDER_IMAGE=maven:3.9-eclipse-temurin-21'
    'SICE_RUNTIME_IMAGE=eclipse-temurin:21-jre'
    'SICE_NODE_IMAGE=node:22-alpine'
    'SICE_NGINX_IMAGE=nginxinc/nginx-unprivileged:1.27-alpine'
    'SICE_POSTGRES_IMAGE=postgres:16-alpine'
    "JWT_SECRET=$(Azar 48)"
    # Llave de «Mi conexión» (AES-256): 32 bytes al azar en Base64.
    "SICE_LLAVE_CREDENCIALES=$(Llave)"
    "SICE_DEMO_CLAVE=sice-$(Azar 4)"
) | Set-Content -Encoding ascii .env
Write-Output 'Listo: .env creado. La clave de los usuarios demo es SICE_DEMO_CLAVE dentro de .env.'
