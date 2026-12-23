-- Esquema SQLite de estatus.db (copiado de app.py, ESQUEMA). Versión 4.13.
-- Las columnas smtp_usuario, smtp_password y tfs_pat se eliminaron en la 4.13 (COLUMNAS_RETIRADAS en app.py).
CREATE TABLE IF NOT EXISTS config (clave TEXT PRIMARY KEY, valor TEXT);
CREATE TABLE IF NOT EXISTS usuarios (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nombre TEXT NOT NULL, correo TEXT NOT NULL, firma TEXT
);
CREATE TABLE IF NOT EXISTS proyectos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    usuario_id INTEGER NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
    nombre TEXT NOT NULL, destinatario_nombre TEXT, para TEXT NOT NULL, cc TEXT,
    asunto TEXT, saludo TEXT DEFAULT 'auto', intro TEXT, horario TEXT, dias_daily TEXT DEFAULT '0,1,2,3,4', huella_envio TEXT, titulo_cp TEXT,
    nota TEXT, cierre TEXT, dias_envio TEXT DEFAULT '3', hora_envio TEXT DEFAULT '18:00',
    activo INTEGER DEFAULT 1, ultimo_envio TEXT,
    tfs_proyecto TEXT, tfs_q_hallazgos TEXT, tfs_q_tareas TEXT, tfs_q_casos TEXT,
    tfs_casos_agrupar TEXT DEFAULT 'area', tfs_estados_disenado TEXT,
    tfs_sync_antes INTEGER DEFAULT 1, incluir_hallazgos INTEGER DEFAULT 1,
    limpiar_concluidas INTEGER DEFAULT 0, tfs_ultima_sync TEXT, tfs_error TEXT,
    import_carpeta TEXT, import_pat_hallazgo TEXT, import_pat_tarea TEXT, import_pat_caso TEXT,
    import_pat_hu TEXT,
    tfs_importaciones TEXT, tfs_imagen TEXT, tfs_imagen_fecha TEXT, avance_json TEXT, tfs_enlace TEXT,
    tfs_dashboards TEXT, tfs_consulta_url TEXT, tfs_dash_fecha TEXT, sprint_actual TEXT
);
CREATE TABLE IF NOT EXISTS tareas (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    proyecto_id INTEGER NOT NULL REFERENCES proyectos(id) ON DELETE CASCADE,
    orden INTEGER, descripcion TEXT, estado TEXT, observaciones TEXT,
    origen TEXT DEFAULT 'manual', tfs_id INTEGER, recurrente INTEGER DEFAULT 0
);
CREATE TABLE IF NOT EXISTS casos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    proyecto_id INTEGER NOT NULL REFERENCES proyectos(id) ON DELETE CASCADE,
    orden INTEGER, nombre TEXT, identificados INTEGER DEFAULT 0, disenados INTEGER DEFAULT 0,
    origen TEXT DEFAULT 'manual'
);
CREATE TABLE IF NOT EXISTS historial (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    proyecto_id INTEGER, proyecto_nombre TEXT, fecha TEXT, origen TEXT,
    destinatarios TEXT, asunto TEXT, estado TEXT, detalle TEXT, sin_cambios INTEGER DEFAULT 0
);
CREATE TABLE IF NOT EXISTS tfs_items (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    proyecto_id INTEGER NOT NULL REFERENCES proyectos(id) ON DELETE CASCADE,
    tipo TEXT, tfs_id INTEGER, titulo TEXT, tipo_wi TEXT, estado TEXT, asignado TEXT,
    severidad TEXT, prioridad TEXT, area TEXT, etiquetas TEXT, creado TEXT,
    modificado TEXT, url TEXT, iteracion TEXT
);
CREATE TABLE IF NOT EXISTS estatus_semanal (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    proyecto_id INTEGER NOT NULL REFERENCES proyectos(id) ON DELETE CASCADE,
    semana TEXT, fecha TEXT, cp_identificados INTEGER, cp_disenados INTEGER,
    avance_cp INTEGER, hallazgos_abiertos INTEGER, hallazgos_total INTEGER,
    tareas_json TEXT, casos_json TEXT, nota TEXT,
    UNIQUE(proyecto_id, semana)
);
CREATE TABLE IF NOT EXISTS cuentas (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    usuario TEXT NOT NULL UNIQUE COLLATE NOCASE, nombre TEXT NOT NULL, correo TEXT,
    rol TEXT NOT NULL DEFAULT 'operativo', hash TEXT NOT NULL, activo INTEGER DEFAULT 1,
    creado TEXT, ultimo_acceso TEXT, intentos INTEGER DEFAULT 0, bloqueado_hasta TEXT,
    cambiar_clave INTEGER DEFAULT 0, usuario_id INTEGER, pendiente INTEGER DEFAULT 0
);
CREATE TABLE IF NOT EXISTS restablecimientos (
    id INTEGER PRIMARY KEY AUTOINCREMENT, cuenta_id INTEGER NOT NULL, token_hash TEXT NOT NULL,
    creado TEXT, expira TEXT, usado INTEGER DEFAULT 0
);
CREATE TABLE IF NOT EXISTS respaldos (
    id INTEGER PRIMARY KEY AUTOINCREMENT, proyecto_id INTEGER, tipo TEXT, fecha TEXT, datos TEXT
);
CREATE TABLE IF NOT EXISTS evaluaciones (
    id INTEGER PRIMARY KEY AUTOINCREMENT, pantalla TEXT, opinion TEXT, comentario TEXT,
    cuenta TEXT, fecha TEXT
);
CREATE TABLE IF NOT EXISTS frases (
    id INTEGER PRIMARY KEY AUTOINCREMENT, tipo TEXT, texto TEXT, orden INTEGER
);
CREATE TABLE IF NOT EXISTS agenda (
    id INTEGER PRIMARY KEY AUTOINCREMENT, nombre TEXT NOT NULL, correo TEXT NOT NULL, puesto TEXT, creado TEXT
);
CREATE UNIQUE INDEX IF NOT EXISTS agenda_correo ON agenda(correo COLLATE NOCASE);
CREATE TABLE IF NOT EXISTS integrantes (
    id INTEGER PRIMARY KEY AUTOINCREMENT, proyecto_id INTEGER NOT NULL, nombre TEXT, correo TEXT NOT NULL,
    lider INTEGER DEFAULT 0, copia INTEGER DEFAULT 1
);
