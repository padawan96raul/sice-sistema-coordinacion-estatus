"""
Catálogo de componentes del Sistema de Estatus (método «insumos-estilos-desarrollo»).
Cada componente se dibuja en vivo con los CSS del sistema y documenta: clases, tokens,
ubicación del CSS (archivo y sección) y su HTML.
"""
import os
import re

import graficas

CSS_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "static", "css")
ARCHIVOS = ["tokens.css", "fuentes.css", "componentes.css", "pantallas.css"]


def _envolver(pagina, html):
    return f'<div class="pagina-{pagina}">{html}</div>'


def componentes():
    dona = graficas.dona([{"etiqueta": "Concluidas", "valor": 7, "color": graficas.VERDE},
                          {"etiqueta": "No concluidas", "valor": 3, "color": graficas.PISTA}],
                         centro="70%", subcentro="7 de 10", tam=150, grosor=22)
    barras = graficas.barras([("Funcionalidad", 8), ("Diseño", 5), ("Dato", 1)])
    columnas = graficas.columnas([("sep 26", 4), ("oct 26", 9), ("nov 26", 6)])
    return [
        # --- Estructura
        dict(sec="Estructura", nombre="Encabezado y menú", donde="Todas las pantallas", ancho=True,
             desc="Franja superior con el nombre del sistema, la versión y el menú. La opción activa se muestra en blanco.",
             html='<header><div class="barra"><div class="marca">✉ Sistema de estatus <span style="font-weight:400;font-size:12px;opacity:.7">v2.6</span></div>'
                  '<nav><a href="#" class="activo">Dashboard</a><a href="#">Actualización rápida</a><a href="#">Proyectos</a></nav></div></header>'),
        dict(sec="Estructura", nombre="Título de página", donde="Todas las pantallas",
             desc="Título (h1) y descripción breve de la pantalla.",
             html='<h1>Dashboard de estatus</h1><p class="sub">Avance de casos de prueba, tareas y hallazgos de TFS por proyecto.</p>'),
        dict(sec="Estructura", nombre="Cabecera con acciones", donde="Dashboard, Proyectos, Importar, Pruebas",
             desc="Título a la izquierda y botones a la derecha; en pantallas angostas las acciones bajan.",
             html='<div class="grupo-cab"><h2>Hallazgos (39)</h2><div class="acciones"><a class="btn sec peq" href="#">Importar TFS</a><a class="btn peq" href="#">Ver correo</a></div></div>'),
        # --- Tarjetas
        dict(sec="Tarjetas", nombre="Tarjeta", donde="Todas las pantallas",
             desc="Contenedor blanco con borde y esquinas redondeadas para agrupar contenido.",
             html='<div class="tarjeta"><h2>Envío de correos</h2><p class="muted" style="margin:6px 0 0">Cómo se envían los correos del estatus.</p></div>'),
        dict(sec="Tarjetas", nombre="Indicador (KPI)", donde="Dashboard general y del proyecto", pagina="proyecto-dashboard",
             desc="Cifra principal con etiqueta y detalle. En el dashboard general la cifra es más grande (30 px).",
             html='<div class="kpis" style="grid-template-columns:repeat(2,minmax(0,1fr))"><div class="kpi"><div class="et">Hallazgos abiertos</div><div class="val" style="color:var(--error)">4</div><div class="det">90% cerrados o resueltos</div></div>'
                  '<div class="kpi"><div class="et">Avance</div><div class="val" style="color:var(--ok)">70%</div><div class="det">Historias de usuario (HU)</div></div></div>'),
        # --- Botones
        dict(sec="Botones", nombre="Botón principal", donde="Formularios y acciones principales",
             desc="Acción principal de la pantalla o del grupo. Solo uno por grupo de acciones.",
             html='<button class="btn">Guardar</button>'),
        dict(sec="Botones", nombre="Botón secundario", donde="Acciones complementarias",
             desc="Acciones de apoyo: ver, importar, editar, cancelar.",
             html='<button class="btn sec">Vista previa</button>'),
        dict(sec="Botones", nombre="Botón de peligro", donde="Eliminar usuario o proyecto",
             desc="Acciones destructivas; siempre piden confirmación.",
             html='<button class="btn peligro">Eliminar proyecto</button>'),
        dict(sec="Botones", nombre="Botones pequeños en grupo", donde="Tarjetas de proyecto y tablas",
             desc="Variante compacta (.peq) dentro de un grupo de acciones (.acciones).",
             html='<div class="acciones"><a class="btn peq" href="#">Dashboard del proyecto</a><a class="btn sec peq" href="#">Editar</a><a class="btn sec peq" href="#">⟳ Carpeta</a></div>'),
        # --- Avisos
        dict(sec="Avisos", nombre="Mensaje de éxito", donde="Después de guardar, cargar o enviar",
             desc="Confirma que la acción se realizó.", html='<div class="flash ok">Se cargaron 39 hallazgos desde texto pegado.</div>'),
        dict(sec="Avisos", nombre="Mensaje de error", donde="Validaciones y fallas de envío o carga",
             desc="Explica qué falló y qué hacer.", html='<div class="flash error">No existe la carpeta de importación: C:\\TFS</div>'),
        dict(sec="Avisos", nombre="Aviso", donde="Panel (modo prueba activo)",
             desc="Situación que requiere atención pero no es error.",
             html='<div class="aviso"><b>Modo prueba activo:</b> los correos se generan como archivos .eml y no se envían.</div>'),
        # --- Formularios
        dict(sec="Formularios", nombre="Campo de texto con ayuda", donde="Usuarios, proyectos, configuración",
             desc="Etiqueta, campo y texto de ayuda debajo.",
             html='<div class="campo"><label>Correo institucional (remitente)</label><input type="email" value="usuario@ejemplo.mx"><div class="ayuda">Debe ser una cuenta de Outlook de este equipo.</div></div>'),
        dict(sec="Formularios", nombre="Fila de campos", donde="Formularios de proyecto y configuración",
             desc="Varios campos en una fila que se acomodan hacia abajo en pantallas angostas.",
             html='<div class="fila"><div class="campo"><label>Hora de envío</label><input type="time" value="16:00"></div>'
                  '<div class="campo"><label>Saludo</label><select><option>Automático según la hora</option></select></div>'
                  '<div class="campo"><label>Proyecto de TFS</label><input type="text" value="DEMO"></div></div>'),
        dict(sec="Formularios", nombre="Área de texto", donde="Observaciones, nota, cierre",
             desc="Texto de varias líneas; se puede agrandar verticalmente.",
             html='<div class="campo"><label>Nota</label><textarea rows="2">Avance de casos prueba {avance_cp}%.</textarea></div>'),
        dict(sec="Formularios", nombre="Días de envío", donde="Proyecto · Envío automático",
             desc="Casillas agrupadas como botones para elegir uno o varios días.",
             html='<div class="dias"><label><input type="checkbox">Lunes</label><label><input type="checkbox" checked>Jueves</label><label><input type="checkbox">Viernes</label></div>'),
        dict(sec="Formularios", nombre="Estado en un clic", donde="Actualización rápida", pagina="rapido",
             desc="Opciones de estado como píldoras; la elegida se rellena en marino.",
             html='<div class="estados-r"><label><input type="radio" name="e1" checked><span>Concluido</span></label><label><input type="radio" name="e1"><span>En proceso</span></label><label><input type="radio" name="e1"><span>Pendiente</span></label></div>'),
        dict(sec="Formularios", nombre="Opción de método", donde="Configuración · Envío de correos", pagina="configuracion",
             desc="Opción grande con explicación; la seleccionada se resalta.",
             html='<label class="opcion"><input type="radio" name="m1" checked><span>Por Outlook de este equipo <span class="chip ok">Recomendado</span><small>La copia queda en Elementos enviados.</small></span></label>'),
        dict(sec="Formularios", nombre="Zona para soltar archivo", donde="Importar datos de TFS", pagina="proyecto-importar",
             desc="Área punteada para arrastrar o elegir un CSV o Excel exportado de TFS.",
             html='<label class="zona"><input type="file">📄 Arrastra o elige el archivo (.csv, .xlsx)<div class="nombre">hallazgos_DEMO.csv</div></label>'),
        # --- Tablas
        dict(sec="Tablas", nombre="Tabla de lista", donde="Proyectos, historial, hallazgos, pruebas", ancho=True,
             desc="Encabezados en mayúsculas pequeñas y filas separadas por línea fina.",
             html='<table class="lista"><tr><th>ID</th><th>Título</th><th>Estado</th><th>Asignado</th></tr>'
                  '<tr><td><a href="#">9001</a></td><td>PF - Registro/No valida el campo obligatorio</td><td><span class="chip ok">Closed</span></td><td>Persona A</td></tr>'
                  '<tr><td><a href="#">9002</a></td><td>UAT - Consulta/Formato de fecha invertido</td><td><span class="chip error">Active</span></td><td>Persona B</td></tr></table>'),
        dict(sec="Tablas", nombre="Filtro de tabla", donde="Dashboard del proyecto · Hallazgos", pagina="proyecto-dashboard",
             desc="Píldoras para filtrar filas por estado; la activa en marino.",
             html='<div class="tabla-filtro"><button class="activo">Todos</button><button>Abiertos (4)</button><button>Closed (33)</button></div>'),
        # --- Chips
        dict(sec="Chips y etiquetas", nombre="Chips de estado", donde="Tablas, tarjetas y resultados",
             desc="Estado en texto con fondo suave. Nunca solo color: siempre llevan la palabra.",
             html='<span class="chip">Pausado</span> <span class="chip ok">Enviado</span> <span class="chip aviso">Modo prueba</span> <span class="chip error">Error</span>'),
        dict(sec="Chips y etiquetas", nombre="Etiqueta TFS", donde="Tareas y casos que vienen de TFS",
             desc="Indica que el dato se cargó de TFS y se reemplaza en cada carga.", html='<span class="tag-origen">TFS #10344</span>'),
        dict(sec="Chips y etiquetas", nombre="Frases rápidas", donde="Editar proyecto y Actualización rápida",
             desc="Botones con textos frecuentes que se insertan en el campo enfocado.",
             html='<div class="frases"><button class="frase" type="button">Sin bloqueos</button><button class="frase" type="button">{avance_cp}</button><button class="frase" type="button">En espera de liberación</button></div>'),
        # --- Indicadores y gráficas
        dict(sec="Indicadores y gráficas", nombre="Barra de progreso", donde="Dashboard general",
             desc="Avance de un total (casos de prueba).", html='<div class="progreso"><span style="width:70%"></span></div>'),
        dict(sec="Indicadores y gráficas", nombre="Dona con leyenda", donde="Dashboard del proyecto, Importar TFS",
             desc="Parte de un total (HU concluidas, hallazgos por estado) con cifra central y leyenda con cantidades y %. Se genera en graficas.dona().",
             html=f'<div class="dona-caja">{dona}<div class="leyenda-dona"><div class="ley"><i style="background:#008a17"></i><span>Concluidas</span><b>7</b><small>70%</small></div>'
                  f'<div class="ley"><i style="background:#dfe3ea"></i><span>No concluidas</span><b>3</b><small>30%</small></div></div></div>'),
        dict(sec="Indicadores y gráficas", nombre="Barras horizontales", donde="Hallazgos por categoría, responsable, etapa",
             desc="Comparación de cantidades por categoría; nombre, barra y cifra con %. Se genera en graficas.barras().", html=str(barras)),
        dict(sec="Indicadores y gráficas", nombre="Columnas por periodo", donde="Hallazgos por mes, evolución semanal",
             desc="Cantidades a lo largo del tiempo. Se genera en graficas.columnas().", html=str(columnas)),
    ]


def leer_css():
    """Devuelve {archivo: texto} y la lista de tokens (nombre, valor, descripción, grupo)."""
    textos = {a: open(os.path.join(CSS_DIR, a), encoding="utf-8").read() for a in ARCHIVOS}
    tokens, grupo = [], ""
    for a in ("tokens.css", "fuentes.css"):
        for linea in textos[a].splitlines():
            g = re.match(r"\s*/\*\s*(.+?)\s*\*/\s*$", linea)
            if g and ":" not in g.group(1)[:3]:
                grupo = g.group(1)
            m = re.match(r"\s*(--[\w-]+):(.+?);\s*(?:/\*\s*(.*?)\s*\*/)?\s*$", linea)
            if m:
                tokens.append({"nombre": m.group(1), "valor": m.group(2).strip(), "desc": m.group(3) or "",
                               "grupo": grupo if a == "tokens.css" else "Fuentes", "archivo": a})
    return textos, tokens


def _reglas_con_seccion(texto):
    seccion, salida = "", []
    for linea in texto.splitlines():
        s = re.match(r"/\*\s*=====\s*(.+?)\s*=====\s*\*/", linea)
        if s:
            seccion = s.group(1)
            continue
        if "{" in linea and not linea.startswith("/*"):
            salida.append((seccion, linea))
    return salida


def documentar():
    textos, tokens = leer_css()
    reglas = [(a, sec, r) for a in ("componentes.css", "pantallas.css") for sec, r in _reglas_con_seccion(textos[a])]
    salida = []
    for i, c in enumerate(componentes()):
        clases = []
        for grupo in re.findall(r'class="([^"]+)"', c["html"]):
            for cl in grupo.split():
                if cl not in clases and not cl.startswith("pagina-"):
                    clases.append(cl)
        etiquetas = set(re.findall(r"<(\w+)", c["html"]))
        usadas, ubic = [], []
        for archivo, sec, regla in reglas:
            selector = regla.split("{", 1)[0]
            partes = [x for x in selector.split(",") if x.strip()]
            if archivo == "pantallas.css" and c.get("pagina") and f"pagina-{c['pagina']}" not in selector:
                continue
            if archivo == "pantallas.css" and not c.get("pagina"):
                continue
            aplica = False
            for parte in partes:
                limpio = re.sub(r":where\([^)]*\)", "", parte)
                limpio = re.sub(r":(?:has|not)\([^)]*\)", "", limpio)
                nombres = set(re.findall(r"\.([\w-]+)", limpio))
                tags = set(re.findall(r"(?:^|[\s>])([a-z][a-z0-9]*)(?=[\s.:\[>]|$)", limpio.strip()))
                # aplica si el componente tiene TODAS las clases del selector (o, sin clases, sus etiquetas)
                if (nombres and nombres <= set(clases) and tags <= etiquetas) or (not nombres and tags and tags <= etiquetas and archivo == "componentes.css"):
                    aplica = True
            if aplica:
                for t in re.findall(r"var\((--[\w-]+)\)", regla):
                    if t not in usadas:
                        usadas.append(t)
                lugar = f"{archivo} · {sec}"
                if lugar not in ubic:
                    ubic.append(lugar)
        html = c["html"]
        vivo = _envolver(c["pagina"], html) if c.get("pagina") else html
        salida.append(dict(c, id=f"c{i + 1}", clases=clases, tokens=usadas, ubicacion=ubic, vivo=vivo, codigo=html))
    secciones = []
    for c in salida:
        if c["sec"] not in secciones:
            secciones.append(c["sec"])
    return {"componentes": salida, "secciones": secciones, "tokens": tokens,
            "tamanos": {a: len(t.encode("utf-8")) for a, t in textos.items()}}
