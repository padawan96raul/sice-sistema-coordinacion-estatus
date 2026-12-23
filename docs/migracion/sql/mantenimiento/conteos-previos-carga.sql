-- SICE: conteos previos a la carga, sobre una copia de cada estatus.db de la 4.13 (H-10, H-15 y R-03).
-- Es SQLite y de solo lectura:  sqlite3 -readonly copia-estatus.db < conteos-previos-carga.sql
-- Se corre sobre una COPIA, nunca sobre la base en uso. El resultado decide qué hacer con cada grupo
-- antes de cargar (ver docs/migracion/mapeo-carga-4.13.md).
.mode list
.separator ' | '

-- H-10: huérfanos
SELECT 'usuarios sin cuenta', count(*) FROM usuarios u WHERE NOT EXISTS (SELECT 1 FROM cuentas c WHERE c.usuario_id = u.id);
-- Una cuenta sin usuario_id NO es huérfana: es una cuenta sin perfil de remitente (p. ej. el jefe). Se carga sin firma.
SELECT 'cuentas sin usuario_id (no es huerfano: sin firma)', count(*) FROM cuentas WHERE usuario_id IS NULL;
SELECT 'proyectos sin usuario', count(*) FROM proyectos p WHERE NOT EXISTS (SELECT 1 FROM usuarios u WHERE u.id = p.usuario_id);
SELECT 'respaldos sin proyecto', count(*) FROM respaldos r WHERE NOT EXISTS (SELECT 1 FROM proyectos p WHERE p.id = r.proyecto_id);
SELECT 'historial con proyecto borrado', count(*) FROM historial h WHERE h.proyecto_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM proyectos p WHERE p.id = h.proyecto_id);
SELECT 'historial resumen del equipo', count(*) FROM historial WHERE proyecto_id IS NULL;
SELECT 'evaluaciones sin cuenta', count(*) FROM evaluaciones e WHERE NOT EXISTS (SELECT 1 FROM cuentas c WHERE lower(c.usuario) = lower(e.cuenta));
SELECT 'integrantes sin proyecto', count(*) FROM integrantes i WHERE NOT EXISTS (SELECT 1 FROM proyectos p WHERE p.id = i.proyecto_id);

-- R-10: valores que no tienen cve en los catálogos (deben salir 0 filas o decidirse antes)
SELECT 'tareas.estado sin catalogo', coalesce(estado, '(nulo)'), count(*) FROM tareas
 WHERE estado IS NULL OR estado NOT IN ('Concluido', 'En proceso', 'Pendiente', 'Bloqueado', 'Cancelado') GROUP BY estado;
SELECT 'tareas.origen sin catalogo', coalesce(origen, '(nulo)'), count(*) FROM tareas
 WHERE origen IS NULL OR origen NOT IN ('manual', 'tfs') GROUP BY origen;
SELECT 'casos.origen sin catalogo', coalesce(origen, '(nulo)'), count(*) FROM casos
 WHERE origen IS NULL OR origen NOT IN ('manual', 'tfs') GROUP BY origen;
SELECT 'historial.origen sin catalogo', coalesce(origen, '(nulo)'), count(*) FROM historial
 WHERE origen IS NULL OR origen NOT IN ('manual', 'programado', 'prueba a mí') GROUP BY origen;
SELECT 'historial.estado sin catalogo', coalesce(estado, '(nulo)'), count(*) FROM historial
 WHERE estado IS NULL OR estado NOT IN ('enviado', 'borrador', 'modo prueba', 'error') GROUP BY estado;
SELECT 'proyectos.saludo sin catalogo', coalesce(saludo, '(nulo)'), count(*) FROM proyectos
 WHERE saludo IS NULL OR saludo NOT IN ('auto', 'Buenos días', 'Buenas tardes', 'Buenas noches') GROUP BY saludo;
SELECT 'hora_envio con formato invalido', count(*) FROM proyectos
 WHERE hora_envio IS NULL OR hora_envio NOT GLOB '[0-2][0-9]:[0-5][0-9]' OR CAST(substr(hora_envio, 1, 2) AS INTEGER) > 23;

-- H-15: longitudes máximas contra el DDL
SELECT 'max historial.destinatarios (DDL 4100)', max(length(destinatarios)) FROM historial;
SELECT 'max proyectos.para', max(length(para)) FROM proyectos;
SELECT 'max proyectos.cc', max(length(cc)) FROM proyectos;
SELECT 'max proyectos.intro (DDL 4000)', max(length(intro)) FROM proyectos;
SELECT 'max proyectos.nota (DDL 4000)', max(length(nota)) FROM proyectos;
SELECT 'max tareas.descripcion (DDL 1000)', max(length(descripcion)) FROM tareas;
SELECT 'max tareas.observaciones (DDL 2000)', max(length(observaciones)) FROM tareas;
SELECT 'max historial.detalle (DDL 4000)', max(length(detalle)) FROM historial;

-- Login institucional: cuentas que hay que vincular a un usuario de red (archivo --mapa-cuentas del script de carga)
SELECT 'cuentas a vincular con el Directorio Activo', usuario, nombre FROM cuentas WHERE activo = 1 ORDER BY usuario;

-- R-03: duplicados que impedirían un índice único por correo
SELECT 'correo repetido en cuentas', lower(correo), count(*) FROM cuentas WHERE coalesce(correo, '') <> '' GROUP BY lower(correo) HAVING count(*) > 1;
SELECT 'correo repetido en integrantes del mismo proyecto', proyecto_id, lower(correo), count(*) FROM integrantes GROUP BY proyecto_id, lower(correo) HAVING count(*) > 1;
