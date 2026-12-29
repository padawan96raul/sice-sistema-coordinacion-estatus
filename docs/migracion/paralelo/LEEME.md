# Paso 5: un ciclo de estatus en paralelo (app anterior y SICE)

Antes de retirar la app anterior (4.13, la que cada quien corre en su PC y envía con Outlook) se corre **una semana** con las dos y se
comparan los correos. Lo decide y lo coordina el responsable del sistema. Este documento es la guía y `comparar_correos.py` es la
herramienta. Plan general: [`../plan-migracion.md`](../plan-migracion.md), sección 6.

## La regla de la semana: un solo correo real

**Los destinatarios reciben solo el correo de la app anterior**, como siempre. SICE solo genera los suyos para compararlos:

- en SICE servidor, `correo.smtp.habilitado=false` (es como viene). Así no sale el envío semanal automático ni «Enviar desde SICE»;
- nadie usa «Enviar desde SICE» esa semana. «Enviarme una prueba» tampoco hace falta: el `.eml` basta para comparar.

Prender el envío de SICE es una decisión del responsable, después del ciclo, y una aprobación vale para un envío (regla común 14,
`guia-despliegue.md` sección 4.4).

## Antes de la semana

1. SICE servidor instalado en la PC del jefe, y el equipo ya entra desde su navegador (`LEEME.txt` del paquete).
2. Cada operativo da de alta en SICE sus proyectos **con los mismos datos que en la app anterior**: destinatarios, copias, días y hora,
   saludo, textos y agrupación. Mientras la carga automática del paso 6 no esté aprobada, se captura a mano.
3. Se acuerda **qué proyectos entran**: todos, o al menos uno por operativo.
4. Una carpeta compartida para los `.eml`, p. ej. `Paralelo\<semana>\`. **Ojo:** los correos reales tienen nombres y direcciones del
   Instituto. La carpeta va en la red interna con acceso solo del equipo y se borra al cerrar el ciclo (moviéndola a `_to_delete`).

## Durante la semana

Para cada proyecto, **el día de su envío y antes de enviarlo**:

1. Captura el avance en la app anterior y en SICE. Lo más fácil es cargar el mismo formato de Excel en las dos.
2. Descarga el correo de las dos:
   - app anterior: «Descargar .eml» en la vista previa del proyecto;
   - SICE: Correo de estatus, «Descargar .eml».
3. Guárdalos en la carpeta con este nombre, para que el script los empareje:
   - `<proyecto>.anterior.eml`
   - `<proyecto>.sice.eml`
4. Envía **solo** el de la app anterior, como siempre.

## Comparar

Con Python 3 (no necesita instalar nada):

```bash
python comparar_correos.py --carpeta "Paralelo\2027-01-11"
```

También se pueden comparar dos archivos sueltos:

```bash
python comparar_correos.py Citas.anterior.eml Citas.sice.eml
```

Por cada par dice «Sin diferencias de contenido» o lista lo que cambia, en este orden: asunto, Para, CC, número de imágenes,
adjuntos y los renglones del texto que solo están en uno (`-` la anterior, `+` SICE). Las horas se ignoran. Solo lee: no envía ni se
conecta a nada.

### Diferencias esperadas (no son error)

| Diferencia | Por qué |
|---|---|
| En SICE, CC con los integrantes del equipo | SICE agrega «equipo en copia» (corrección del 22/12/2026), si el proyecto lo tiene marcado |
| Imágenes de más en SICE | La dona y el gráfico de asignación van incrustados |
| Remitente | Mientras el correo de SICE esté apagado, el `.eml` lo abre y lo envía cada quien desde su Outlook |

Cualquier otra diferencia se anota en la tabla de abajo y se revisa con quien hizo el proyecto antes de dar el paso 6.

## Registro del ciclo

| Proyecto | Operativo | ¿Sin diferencias? | Diferencias no esperadas | Corregido en | Revisó |
|---|---|---|---|---|---|
| `[POR DEFINIR]` | | | | | |

## Al cerrar

- Si todos los proyectos salen «Sin diferencias», o solo con las esperadas, el responsable decide si sigue el **paso 6**: cargar los
  datos de cada PC (`../carga/`, `../mapeo-carga-4.13.md`) y retirar la app anterior.
- La carpeta de `.eml` se mueve a `_to_delete` y la borra quien la creó.

## Cómo se probó el script (23/12/2026)

Con correos de datos ficticios:
- el mismo `.eml` de SICE contra sí mismo da «Sin diferencias» (código 0);
- una prueba y un envío del mismo proyecto de la demo difieren solo en Para y CC;
- un `.eml` de la 4.13 generado por su propia app (proyecto vacío) contra uno de SICE: lee los dos formatos, el asunto coincide y
  muestra las tablas que faltan del lado de la 4.13.
