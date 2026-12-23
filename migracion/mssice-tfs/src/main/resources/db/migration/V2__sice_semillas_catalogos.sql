-- SICE: datos iniciales de catalogos (PROPUESTA). Corre despues de V1__sice_ddl.sql.
-- Idempotente: ON CONFLICT DO NOTHING. cve_usuario_alta = 'MIGRACION' marca la carga inicial.
-- Valores tomados del codigo de la 4.13; la carga traduce los textos de la 4.13 a estas cve
-- ('En proceso' -> en_proceso, 'modo prueba' -> modo_prueba, 'prueba a mi' -> prueba_propia).

INSERT INTO estatus.sicec_rol (cve_rol, des_rol, num_orden, cve_usuario_alta) VALUES
    ('operativo', 'Operativo', 1, 'MIGRACION'),
    ('jefe', 'Jefe de área', 2, 'MIGRACION')
ON CONFLICT (cve_rol) DO NOTHING;

INSERT INTO estatus.sicec_estado_tarea (cve_estado_tarea, des_estado_tarea, num_orden, cve_usuario_alta) VALUES
    ('concluido', 'Concluido', 1, 'MIGRACION'),
    ('en_proceso', 'En proceso', 2, 'MIGRACION'),
    ('pendiente', 'Pendiente', 3, 'MIGRACION'),
    ('bloqueado', 'Bloqueado', 4, 'MIGRACION'),
    ('cancelado', 'Cancelado', 5, 'MIGRACION')
ON CONFLICT (cve_estado_tarea) DO NOTHING;

INSERT INTO estatus.sicec_origen_registro (cve_origen_registro, des_origen_registro, num_orden, cve_usuario_alta) VALUES
    ('manual', 'Captura manual', 1, 'MIGRACION'),
    ('tfs', 'Traído de TFS', 2, 'MIGRACION')
ON CONFLICT (cve_origen_registro) DO NOTHING;

INSERT INTO estatus.sicec_tipo_item_tfs (cve_tipo_item_tfs, des_tipo_item_tfs, num_orden, cve_usuario_alta) VALUES
    ('hu', 'Historia de usuario', 1, 'MIGRACION'),
    ('hallazgo', 'Hallazgo', 2, 'MIGRACION'),
    ('tarea', 'Tarea', 3, 'MIGRACION'),
    ('caso', 'Caso de prueba', 4, 'MIGRACION')
ON CONFLICT (cve_tipo_item_tfs) DO NOTHING;

INSERT INTO estatus.sicec_agrupacion_caso (cve_agrupacion_caso, des_agrupacion_caso, num_orden, cve_usuario_alta) VALUES
    ('area', 'Por área', 1, 'MIGRACION'),
    ('tag', 'Por etiqueta', 2, 'MIGRACION'),
    ('titulo', 'Por título', 3, 'MIGRACION')
ON CONFLICT (cve_agrupacion_caso) DO NOTHING;

INSERT INTO estatus.sicec_tipo_frase (cve_tipo_frase, des_tipo_frase, num_orden, cve_usuario_alta) VALUES
    ('tarea', 'Tarea', 1, 'MIGRACION'),
    ('observacion', 'Observación', 2, 'MIGRACION'),
    ('nota', 'Nota', 3, 'MIGRACION')
ON CONFLICT (cve_tipo_frase) DO NOTHING;

INSERT INTO estatus.sicec_tipo_respaldo (cve_tipo_respaldo, des_tipo_respaldo, num_orden, cve_usuario_alta) VALUES
    ('estatus', 'Avance, tareas, casos y nota', 1, 'MIGRACION'),
    ('tfs', 'Datos traídos de TFS', 2, 'MIGRACION')
ON CONFLICT (cve_tipo_respaldo) DO NOTHING;

INSERT INTO estatus.sicec_disparo_envio (cve_disparo_envio, des_disparo_envio, num_orden, cve_usuario_alta) VALUES
    ('manual', 'Manual', 1, 'MIGRACION'),
    ('programado', 'Programado', 2, 'MIGRACION'),
    ('prueba_propia', 'Prueba a mí', 3, 'MIGRACION')
ON CONFLICT (cve_disparo_envio) DO NOTHING;

INSERT INTO estatus.sicec_estado_envio (cve_estado_envio, des_estado_envio, num_orden, cve_usuario_alta) VALUES
    ('enviado', 'Enviado', 1, 'MIGRACION'),
    ('borrador', 'Borrador en Outlook', 2, 'MIGRACION'),
    ('modo_prueba', 'Modo prueba', 3, 'MIGRACION'),
    ('error', 'Error', 4, 'MIGRACION')
ON CONFLICT (cve_estado_envio) DO NOTHING;

INSERT INTO estatus.sicec_opinion (cve_opinion, des_opinion, num_orden, cve_usuario_alta) VALUES
    ('util', 'Útil', 1, 'MIGRACION'),
    ('mejorar', 'Mejorar', 2, 'MIGRACION'),
    ('descartar', 'Descartar', 3, 'MIGRACION')
ON CONFLICT (cve_opinion) DO NOTHING;

INSERT INTO estatus.sicec_dia_semana (cve_dia_semana, des_dia_semana, num_orden, cve_usuario_alta) VALUES
    ('0', 'Lunes', 1, 'MIGRACION'),
    ('1', 'Martes', 2, 'MIGRACION'),
    ('2', 'Miércoles', 3, 'MIGRACION'),
    ('3', 'Jueves', 4, 'MIGRACION'),
    ('4', 'Viernes', 5, 'MIGRACION'),
    ('5', 'Sábado', 6, 'MIGRACION'),
    ('6', 'Domingo', 7, 'MIGRACION')
ON CONFLICT (cve_dia_semana) DO NOTHING;

INSERT INTO estatus.sicec_saludo (cve_saludo, des_saludo, num_orden, cve_usuario_alta) VALUES
    ('auto', 'Automático según la hora', 1, 'MIGRACION'),
    ('buenos_dias', 'Buenos días', 2, 'MIGRACION'),
    ('buenas_tardes', 'Buenas tardes', 3, 'MIGRACION'),
    ('buenas_noches', 'Buenas noches', 4, 'MIGRACION')
ON CONFLICT (cve_saludo) DO NOTHING;

INSERT INTO estatus.sicec_tipo_destinatario (cve_tipo_destinatario, des_tipo_destinatario, num_orden, cve_usuario_alta) VALUES
    ('para', 'Para', 1, 'MIGRACION'),
    ('cc', 'Con copia', 2, 'MIGRACION')
ON CONFLICT (cve_tipo_destinatario) DO NOTHING;

INSERT INTO estatus.sicec_tipo_archivo (cve_tipo_archivo, des_tipo_archivo, num_orden, cve_usuario_alta) VALUES
    ('imagen_tfs', 'Captura de TFS', 1, 'MIGRACION'),
    ('dashboard', 'Captura de dashboard de TFS', 2, 'MIGRACION'),
    ('respaldo_tfs', 'Archivo de TFS respaldado antes de limpiar', 3, 'MIGRACION')
ON CONFLICT (cve_tipo_archivo) DO NOTHING;

INSERT INTO estatus.sicec_tipo_envio (cve_tipo_envio, des_tipo_envio, num_orden, cve_usuario_alta) VALUES
    ('semanal', 'Estatus semanal', 1, 'MIGRACION'),
    ('daily', 'Daily', 2, 'MIGRACION')
ON CONFLICT (cve_tipo_envio) DO NOTHING;

INSERT INTO estatus.sicep_parametro (cve_parametro, ref_valor, cve_usuario_alta) VALUES
    ('estados_disenado_default', 'Ready, Closed, Listo, Cerrado, Diseñado, Design Complete', 'MIGRACION'),
    ('dias_retencion_baja', '[POR DEFINIR]', 'MIGRACION')
ON CONFLICT (cve_parametro) DO NOTHING;
