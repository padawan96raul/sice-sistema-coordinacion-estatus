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
@(
    'TZ=America/Mexico_City'
    'SICE_BUILDER_IMAGE=maven:3.9-eclipse-temurin-21'
    'SICE_RUNTIME_IMAGE=eclipse-temurin:21-jre'
    'SICE_NODE_IMAGE=node:22-alpine'
    'SICE_NGINX_IMAGE=nginxinc/nginx-unprivileged:1.27-alpine'
    'SICE_POSTGRES_IMAGE=postgres:16-alpine'
    "JWT_SECRET=$(Azar 48)"
    "SICE_DEMO_CLAVE=sice-$(Azar 4)"
) | Set-Content -Encoding ascii .env
Write-Output 'Listo: .env creado. La clave de los usuarios demo es SICE_DEMO_CLAVE dentro de .env.'
