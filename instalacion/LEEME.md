# Instalar los plugins del IMSS para trabajar en SICE

`Instalar-IMSS-Claude.cmd` reinstala el marketplace `imss` (repo IA-DIDT del TFS, rama `develop`) con sus 7 plugins:
imss-base, imss-desarrollo, imss-bd, imss-ux, imss-qa, imss-documentacion y gpia-conocimiento.

## Requisitos

- Estar en la red del IMSS y tener acceso de lectura a IA-DIDT.
- Node 18 o posterior.
- Git para Windows.
- Claude Code 2.1.295 o posterior.
- Python 3.

El instalador no pide ni guarda contraseñas: git usa tu sesión de Windows.

## Pasos

1. Haz doble clic en `Instalar-IMSS-Claude.cmd`.
2. Abre Claude Code en la carpeta de este repo. `.claude/settings.json` activa los 7 plugins y apunta al mismo marketplace.
3. Comprueba la instalación con estos comandos:
   - `/imss-base:imss-guardrails`
   - `/imss-desarrollo:imss-verificar`

**Aviso:** el instalador se escribió y revisó fuera de Windows y no se ha probado en una PC del IMSS. Si un paso
falla, el mensaje dice qué falta.
