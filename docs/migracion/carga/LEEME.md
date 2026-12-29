# Carga de la 4.13 a PostgreSQL (SICE)

`cargar_4_13.py` sigue el [mapeo](../mapeo-carga-4.13.md). Carga **una copia** de un `estatus.db` y su carpeta
`adjuntos` en la base de SICE. Es una propuesta del plan de migración: no se ha corrido contra ningún ambiente
del IMSS.

## Antes

1. Hay que respaldar el `estatus.db` y la carpeta `adjuntos` de la PC, y trabajar sobre una copia.
2. Se corre `../sql/mantenimiento/conteos-previos-carga.sql` sobre la copia.
3. Una persona decide qué hacer con los huérfanos (H-10). El script no tiene valor por omisión para eso:
   - `--huerfanos omitir` no los carga y los cuenta en el reporte;
   - `--huerfanos cuenta-migracion` los asigna a la cuenta `migracion` y al proyecto «Proyectos eliminados (migración)».
4. Se arma `mapa-cuentas.csv` (`usuario_4_13,usuario_red`) con las cuentas que lista el conteo previo. El mismo
   archivo se usa para todas las PC. Las cuentas que no estén en el mapa quedan pendientes.
5. La base ya tiene `V1__sice_ddl.sql` y `V2__sice_semillas_catalogos.sql`.

## Correr

Conexión: solo por las variables de libpq `PGHOST`, `PGPORT`, `PGDATABASE` y `PGUSER`, con el usuario owner del
ambiente. La contraseña va en `PGPASSWORD` o en `~/.pgpass`, puesta por la persona en su terminal. Nunca va
en el script ni en el chat (regla común 3).

```bash
pip install -r requirements.txt
```

Simulación: hace todo, al final deshace y no copia archivos.

```bash
python cargar_4_13.py --sqlite copia.db --esquema <esquema> --ambiente DS --huerfanos omitir --adjuntos copia-adjuntos --mapa-cuentas mapa-cuentas.csv
```

De verdad: igual, más `--nfs-ruta <NFS_RUTA> --ejecutar`.

```bash
python cargar_4_13.py --sqlite copia.db --esquema <esquema> --ambiente DS --huerfanos omitir --adjuntos copia-adjuntos --mapa-cuentas mapa-cuentas.csv --nfs-ruta <NFS_RUTA> --ejecutar
```

- **Una transacción por copia:** si algo falla, la base queda como estaba.
- **Archivos:** se copian antes del commit y cada copia se compara con su SHA-256 (regla común 12). Si la base
  falla después de copiar, los archivos ya copiados quedan en el NFS sin fila en `sicet_archivo`. El reporte lo
  dice, y no se borran solos (regla común 11).
- **Varias PC:** se cargan una tras otra. Las cuentas se unen por usuario de red (con el mismo `--mapa-cuentas`), y los contactos y las frases repetidos
  no se duplican. Los proyectos no se unen: cargar dos veces la misma copia los duplica.

## Probado (18/12/2026, PostgreSQL 16 local y la base de demostración de la 4.13, con datos ficticios)

| Prueba | Resultado |
|---|---|
| Simulación | Leyó y cargó todo; después del rollback, 0 proyectos en la base |
| Carga real | 6 cuentas, 6 proyectos, 20 tareas, 18 envíos, 41 estatus semanales, 31 elementos de TFS, 12 integrantes, 6 contactos, 18 frases, 13 parámetros (5 de `config` omitidos: secreto, rutas y marcas de demo) |
| Archivos | 5 capturas de dashboards en el NFS de prueba con el mismo SHA-256 que el original; las donas no se cargan |
| Fechas | La hora del envío se conserva en hora local de México |
| Segunda PC con `omitir` | Las 5 cuentas se unen. Omite el usuario sin cuenta, su proyecto con sus filas, y el envío de un proyecto borrado |
| Segunda PC con `cuenta-migracion` | El usuario sin cuenta y el envío del proyecto borrado quedan en la cuenta `migracion` |
| Login institucional (18/12/2026) | No se cargan hash ni restablecimientos. 2 cuentas en el mapa quedan con su usuario de red; las otras 4 quedan pendientes |
| Segunda PC sin el mapa | Las cuentas mapeadas en la primera se vuelven a crear como pendientes, porque no coinciden. Por eso el mapa es uno solo para todas las PC |
| Sin variables de conexión | Se detiene, nombra las variables que faltan y sale con código 2 |

## En SICE servidor (29/12/2026): «Cargar datos de la 4.13.cmd»

En el servidor del equipo no hace falta Python: el lanzador trae el mismo mapeo en Java
(`migracion/demo/sice-demo/.../Carga413.java`). Se cierra SICE servidor y se arrastra el `estatus.db` (con su carpeta
`adjuntos` y, si hace falta, un `mapa-cuentas.csv` al lado) sobre `Cargar datos de la 4.13.cmd`. Pregunta qué hacer con los
huérfanos, simula y muestra el reporte; si la persona confirma, respalda la base (`antes-de-cargar-4-13`) y carga en una
transacción. Equivale a:

```bash
java -jar app/sice-demo.jar --servidor --cargar-413 <estatus.db> --huerfanos omitir|cuenta-migracion [--adjuntos <carpeta>] [--mapa-cuentas <csv>] [--ejecutar]
```

Diferencias con este script, porque la base es la del servidor del equipo:

- El usuario de la 4.13 queda como usuario de SICE (no hay Directorio Activo); el mapa es opcional. Las cuentas llegan sin
  contraseña y no quedan pendientes por no estar en el mapa: el jefe les da una temporal con «Restablecer contraseña».
- Lee una copia del `estatus.db` hecha por el propio lanzador; la 4.13 puede seguir abierta.
- Una copia ya cargada (misma huella SHA-256) se rechaza antes de respaldar: duplicaría sus proyectos.
- Los archivos van a `datos-servidor/nfs/SICE/EQUIPO/<tipo>/`, comprobados con SHA-256 antes del commit.
- Tampoco carga los parámetros que solo usaba la app de la 4.13 en la PC (`humo_ultimo`, `outlook_modo`, `metodo_envio`, `modo_prueba`).

Probado el 29/12/2026 en Linux con la base de demostración de la 4.13 (datos ficticios): simulación sin cambios; carga real con
6 cuentas, 6 proyectos, 20 tareas, 17 envíos, 41 estatus semanales, 31 elementos de TFS, 12 integrantes, 6 contactos, 18 frases y
5 capturas con el mismo SHA-256 que el original; la segunda carga de la misma copia se rechazó sin respaldar.
