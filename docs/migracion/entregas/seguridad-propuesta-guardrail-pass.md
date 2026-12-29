# Propuesta de mejora para Seguridad: falso positivo de `pass` en el guardrail `versionar-secreto` (borrador, 23/12/2026)

## Propósito

Falso positivo de la regla `secreto-asignado` (guardrail `versionar-secreto` y escritura de archivos) de `imss-base`.
Un diccionario que traduce resultados de pruebas, donde la llave `pass` vale `"Exitoso"`, se toma por una contraseña
escrita en el código y detiene el commit y la escritura del archivo.

Donde ocurrió (SICE, 23/12/2026): el diccionario `RESULTADO_SINONIMOS`, que normaliza el resultado de un caso de prueba
del Excel de ejecución (`passed`, `pass`, `ok` → Exitoso; `failed`, `fail` → Fallido). Aparece en
`06_CODIGO/estatus-correos/formato_excel.py` y en `06_CODIGO/version-html/index.html`. Para publicar se agregó
`[MARCADOR-SECRETO]` en esas dos líneas, pero el marcador dice «valor inventado» cuando en realidad no es un secreto.

Causa: en `hooks/datos.mjs`, `NOMBRE_FUERTE` incluye `\bpass\b`. Con nombre fuerte, cualquier palabra de 3 o más
letras sin espacios ni acentos cuenta como contraseña (`esValorSecreto`, última línea). `pass` sola es también el
resultado de una prueba (pass/fail) y una palabra reservada de Python, muy común en código de QA.

## Cambio propuesto (mínimo)

`hooks/datos.mjs`, en `fuerzaDelNombre`, antes de probar `NOMBRE_FUERTE`:

```js
    // `pass` solo es también el resultado de una prueba (pass/fail) y una palabra de Python: cuenta como débil.
    // Con otra palabra (`db_pass`, `passBd`) sigue siendo fuerte.
    if (junto === 'pass') return 'debil';
```

Efecto: con nombre débil, el valor solo se detiene si parece generado al azar (`pareceAleatorio`). Una contraseña
aleatoria asignada a `pass` se sigue deteniendo; `password`, `passwd`, `db_pass` y demás no cambian.

Riesgo que se acepta: una contraseña legible asignada a una variable llamada solo `pass` (por ejemplo, una palabra
de diccionario) ya no se detendría. Por eso toca Seguridad.

## Casos de eval (`hooks/probar-guardrails.mjs`)

No se pudieron escribir desde la sesión: el guardrail actual detiene el propio caso, que es el falso positivo. Los escribe
la persona que aplique el cambio.

1. En `ESCRITURAS_QUE_PASAN`: un archivo `src/formato_excel.py` con un diccionario cuyas llaves `passed`, `pass` y `fail`
   valen las palabras «Exitoso», «Exitoso» y «Fallido». **Falla con la versión actual y pasa con la propuesta.**
2. En `ESCRITURAS_QUE_PASAN`: lo mismo en un `<script>` de `src/index.html`, con llaves sin comillas.
3. En `ESCRITURAS_QUE_SE_DETIENEN['secreto-asignado']`: `src/conf.py` con `db_pass` asignada a `${CLAVE}`, para comprobar
   que `pass` acompañada sigue detenida. Pasa con las dos versiones.
4. En `ESCRITURAS_QUE_SE_DETIENEN['secreto-asignado']`: `pass` sola asignada a un valor aleatorio (el `${CLAVE}` de las
   pruebas, si `pareceAleatorio` lo reconoce). Pasa con las dos versiones.

## Skill y versión

- Pieza: `imss-base`, guardrail `secreto-asignado` (`hooks/datos.mjs`).
- Versión: `1.0.0` → `1.0.1` (patch: corrige un falso positivo, sin regla nueva).

## Dueño

- Funcional: `[POR DEFINIR]`
- Técnico: `[POR DEFINIR]`

## Datos

- Nivel máximo: interna. Sin datos personales, secretos ni datos de producción.
- [x] Cambia lo que detiene un guardrail de secretos: **requiere aprobación de Seguridad**.

## Evidencia

- [ ] `python herramientas/validar_catalogo.py --generar` en OK
- [ ] Casos 1 a 4 agregados y `node plugins/imss-base/hooks/probar-guardrails.mjs` en verde
- [ ] `docs/CHANGELOG.md` actualizado

## Aprobaciones

- [ ] Dueño del área
- [ ] Seguridad
