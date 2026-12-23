"""
Pruebas de humo del SICE.

Verifican que lo esencial funciona después de cada instalación o arranque,
SIN enviar correos y SIN modificar datos:
  - Base de datos: integridad y versión del esquema.
  - Pantallas: todas las páginas responden (GET) sin error.
  - Correos: cada proyecto activo genera asunto, cuerpo y destinatarios válidos.
  - Lector de TFS: CSV (inglés), CSV de Excel (español), texto pegado y Excel .xlsx.
  - Carpetas de importación configuradas existen.
  - Programador de envíos activo y próximos envíos calculables.
  - Outlook (opcional): responde y la cuenta del remitente existe.
"""
import io
import json
import os
import re
import sqlite3
import time
import zipfile
from datetime import datetime

OK, AVISO, FALLA = "ok", "aviso", "falla"
CORREO_RE = re.compile(r"[^@\s<>]+@[^@\s<>]+\.[^@\s<>]+")


def _xlsx_muestra():
    """Crea en memoria un .xlsx mínimo (sin librerías) con títulos arriba de la tabla."""
    filas = [["Matriz de hallazgos QA"], [], ["No.", "Descripción del hallazgo", "Estatus", "Severidad"],
             ["H-01", "No valida CURP", "Abierto", "Alta"], ["H-02", "Error en reporte", "Corregido", "Media"]]

    def celda(col, fila, valor):
        ref = f"{chr(65 + col)}{fila}"
        return f'<c r="{ref}" t="inlineStr"><is><t>{valor}</t></is></c>'
    xml_filas = "".join(
        f'<row r="{i + 1}">' + "".join(celda(j, i + 1, v) for j, v in enumerate(f)) + "</row>"
        for i, f in enumerate(filas) if f)
    ns = 'xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"'
    nsr = 'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"'
    b = io.BytesIO()
    with zipfile.ZipFile(b, "w") as z:
        z.writestr("[Content_Types].xml", '<?xml version="1.0"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"/>')
        z.writestr("xl/workbook.xml", f'<?xml version="1.0"?><workbook {ns} {nsr}><sheets>'
                                      f'<sheet name="Hallazgos" sheetId="1" r:id="rId1"/></sheets></workbook>')
        z.writestr("xl/_rels/workbook.xml.rels",
                   '<?xml version="1.0"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
                   '<Relationship Id="rId1" Type="x" Target="worksheets/sheet1.xml"/></Relationships>')
        z.writestr("xl/worksheets/sheet1.xml", f'<?xml version="1.0"?><worksheet {ns}><sheetData>{xml_filas}</sheetData></worksheet>')
    return b.getvalue()


def ejecutar(A, incluir_outlook=False, programador_activo=True):
    """Ejecuta las pruebas. `A` es el módulo app. Devuelve dict con resultados."""
    resultados = []

    def prueba(nombre, fn):
        t0 = time.perf_counter()
        try:
            estado, detalle = fn()
        except Exception as e:  # noqa: BLE001
            estado, detalle = FALLA, f"{type(e).__name__}: {e}"
        resultados.append({"nombre": nombre, "estado": estado, "detalle": detalle,
                           "ms": round((time.perf_counter() - t0) * 1000)})

    # 1. Base de datos -----------------------------------------------------
    def bd():
        con = A.conectar()
        try:
            integ = con.execute("PRAGMA integrity_check").fetchone()[0]
            if integ != "ok":
                return FALLA, f"Integridad: {integ}"
            faltan = []
            for tabla, cols in A.MIGRACIONES.items():
                actuales = {r["name"] for r in con.execute(f"PRAGMA table_info({tabla})")}
                faltan += [f"{tabla}.{c}" for c, _ in cols if c not in actuales]
            if faltan:
                return FALLA, "Faltan columnas: " + ", ".join(faltan)
            n = {t: con.execute(f"SELECT COUNT(*) FROM {t}").fetchone()[0]
                 for t in ("usuarios", "proyectos", "tareas", "historial")}
            return OK, (f"Íntegra, esquema v{A.VERSION}. {n['usuarios']} usuarios, {n['proyectos']} proyectos, "
                        f"{n['tareas']} tareas, {n['historial']} envíos en historial.")
        finally:
            con.close()
    prueba("Base de datos", bd)

    con = A.conectar()
    proyectos = con.execute("SELECT * FROM proyectos ORDER BY id").fetchall()
    usuarios = {u["id"]: u for u in con.execute("SELECT * FROM usuarios")}
    cfg = A.leer_config(con)
    con.close()

    # 2. Pantallas ---------------------------------------------------------
    def pantallas():
        rutas = ["/mis-proyectos", "/proyectos", "/dashboard", "/rapido", "/avance", "/avance?todos=1", "/frases",
                 "/historial", "/configuracion", "/proyectos/nuevo", "/usuarios/nuevo", "/mi-cuenta", "/guia"]
        rutas_jefe = ["/equipo", "/equipo/dashboard", "/equipo/correos", "/equipo/resumen", "/cuentas",
                      "/configuracion"]
        for p in proyectos:
            rutas += [f"/proyectos/{p['id']}/editar", f"/proyectos/{p['id']}/vista-previa",
                      f"/proyectos/{p['id']}/dashboard",
                      f"/proyectos/{p['id']}/importar", f"/proyectos/{p['id']}/correo.html",
                      f"/proyectos/{p['id']}/avance"]
        for u in usuarios:
            rutas.append(f"/usuarios/{u}/editar")
        cliente, jefe = A.cliente_interno("operativo"), A.cliente_interno("jefe")
        errores = []
        for r, cl in [(x, cliente) for x in rutas] + [(x, jefe) for x in rutas_jefe]:
            resp = cl.get(r)
            if resp.status_code != 200 and not (resp.status_code == 302 and not any(
                    x in (resp.location or "") for x in ("/login", "/primera-cuenta", "/mi-cuenta"))):
                errores.append(f"{r} → HTTP {resp.status_code}")
        if errores:
            return FALLA, "; ".join(errores[:6])
        return OK, f"{len(rutas) + len(rutas_jefe)} pantallas responden correctamente."
    prueba("Pantallas", pantallas)

    # 3. Correos de cada proyecto -----------------------------------------
    def correos():
        activos = [p for p in proyectos if p["activo"]]
        if not activos:
            return AVISO, "No hay proyectos activos que revisar."
        problemas, avisos = [], []
        with A.app.app_context():
            con = A.conectar()
            try:
                for p in activos:
                    d = A.datos_correo(con, p["id"], para_envio=True)
                    if not d["asunto"].strip():
                        problemas.append(f"{p['nombre']}: asunto vacío")
                    if "Avance de Tareas" not in d["html"]:
                        problemas.append(f"{p['nombre']}: cuerpo incompleto")
                    validos = [x for x in d["para"] if CORREO_RE.search(x)]
                    if not validos:
                        problemas.append(f"{p['nombre']}: sin destinatario válido")
                    if re.search(r"\{(" + "|".join(A.MARCADORES) + r")\}", d["html"]):
                        avisos.append(f"{p['nombre']}: quedó un marcador sin reemplazar")
                    msg = A.armar_mensaje(d)  # el mensaje MIME se puede construir
                    bytes(msg)
                    cids = {x.get("Content-ID") for x in msg.walk()}
                    faltan = [im["cid"] for im in d.get("incrustadas") or [] if f"<{im['cid']}>" not in cids]
                    if faltan:
                        problemas.append(f"{p['nombre']}: no quedaron en el correo las imágenes {', '.join(faltan)}")
                    if d.get("imagen") and "Anexo: estatus del TFS" not in d["html"]:
                        problemas.append(f"{p['nombre']}: falta el anexo de TFS")
                    if not A.lista_dias(p["dias_envio"]):
                        avisos.append(f"{p['nombre']}: activo pero sin días de envío")
            finally:
                con.close()
        if problemas:
            return FALLA, "; ".join(problemas)
        if avisos:
            return AVISO, "; ".join(avisos)
        return OK, f"{len(activos)} correo(s) se generan bien: " + ", ".join(p["nombre"] for p in activos)
    prueba("Correos de los proyectos", correos)

    # 4. Lector de datos de TFS -------------------------------------------
    def lector():
        imp = A.importar
        casos = [
            ("CSV de TFS (inglés)", dict(nombre="bugs.csv", datos=(
                "﻿ID,Title,State,Severity,Assigned To\n1,Error A,Active,2 - High,Ana\n2,Error B,Closed,3 - Medium,Luis\n"
            ).encode("utf-8")), 2),
            ("CSV de Excel (español)", dict(nombre="casos.csv", datos=(
                "Id;Título;Estado;Módulo\n10;CP alta;Listo;Registro\n11;CP baja;Diseño;Registro\n").encode("cp1252")), 2),
            ("Texto pegado de TFS", dict(nombre=None, texto="ID\tTitle\tState\n5\tTarea X\tDone\n"), 1),
            ("Copia de TFS con encabezado ID cortado", dict(nombre=None, texto=(
                "D\tTitle\tWork Item Type\tAssigned To\tState\tTags\n"
                "10344\tPF - SIREP/Error al confirmar\tIssue\tAna\tClosed\tFuncionalidad\n"
                "10352\tUAT - Edad negativa\tIssue\tLuis\tActive\tDato; SIREP\n")), 2),
            ("Excel .xlsx con títulos arriba", dict(nombre="matriz.xlsx", datos=_xlsx_muestra()), 2),
            ("Consulta con ID como enlace", dict(nombre=None, texto=(
                "ID\tTitle\tWork Item Type\tState\tIteration Path\n"
                "[11369](http://tfs.local/wi.aspx?id=11369)\tError X\tIssue\tClosed\tP\\Fase 2\n")), 1),
        ]
        fallas = []
        for nombre, kw, esperado in casos:
            items, _ = imp(kw.pop("nombre"), **kw)
            if len(items) != esperado or not all(i["titulo"] for i in items) or \
                    ("cortado" in nombre and not all(i["tfs_id"] for i in items)):
                fallas.append(f"{nombre}: {len(items)} de {esperado} registros")
        if fallas:
            return FALLA, "; ".join(fallas)
        return OK, "Lee correctamente " + ", ".join(c[0] for c in casos) + "."
    prueba("Lector de datos de TFS", lector)

    # 4b. Lectura de imagen (reconocimiento de texto) ---------------------
    def lectura_imagen():
        def w(t, x, y):
            return {"t": t, "x": x, "y": y, "w": 8 * len(t), "h": 14}
        palabras = [w("ID", 10, 10), w("Title", 80, 10), w("Assigned", 400, 10), w("To", 470, 10),
                    w("State", 560, 10), w("Work", 660, 10), w("Item", 700, 10), w("Type", 740, 10),
                    w("11369", 10, 40), w("Error", 80, 40), w("al", 130, 40), w("guardar", 150, 40),
                    w("Ana", 400, 40), w("Pérez", 435, 40), w("●", 560, 40), w("Active", 575, 40), w("Issue", 660, 40),
                    w("1137O", 10, 70), w("Fecha", 80, 70), w("inválida...", 130, 70),
                    w("Luis", 400, 70), w("Closed", 575, 70), w("Issue", 660, 70)]
        filas, _ = A.ocr.filas_desde_palabras(palabras)
        ok = (len(filas) == 2 and filas[0].get("tfs_id") == 11369 and filas[1].get("tfs_id") == 11370
              and filas[0].get("asignado") == "Ana Pérez" and filas[1].get("estado") == "Closed")
        if not ok:
            return FALLA, f"La tabla de la imagen no se reconstruyó bien: {filas}"
        if os.name != "nt":
            return OK, "Reconstruye ID, título, asignado y estado (el motor de lectura es el de Windows)."
        try:
            reales = A.ocr.probar_motor()
        except A.ocr.ErrorOCR as e:
            return AVISO, f"El reconocimiento de texto de Windows no respondió ({e}). La imagen sí se anexa; carga los datos pegándolos."
        ids = [f.get("tfs_id") for f in reales]
        if ids != [11369, 11370] or reales[1].get("estado") != "Closed":
            return AVISO, f"El reconocimiento de Windows leyó la muestra con diferencias: {[(f.get('tfs_id'), f.get('asignado'), f.get('estado')) for f in reales]}"
        return OK, "Lectura de imagen probada con el reconocimiento de texto de Windows: muestra leída sin diferencias."
    prueba("Lectura de imagen de TFS", lectura_imagen)

    # 5. Carpetas de importación -----------------------------------------
    def carpetas():
        conf = [(p["nombre"], (p["import_carpeta"] or "").strip()) for p in proyectos
                if (p["import_carpeta"] or "").strip()]
        if not conf:
            return AVISO, "Ningún proyecto tiene carpeta de importación (opcional)."
        malas = [f"{n}: “{c}” no existe" for n, c in conf if not os.path.isdir(c)]
        if malas:
            return FALLA, "; ".join(malas)
        partes = []
        for n, c in conf:
            archivos = [f for f in os.listdir(c) if f.lower().endswith((".csv", ".xlsx", ".xlsm", ".txt", ".tsv"))
                        and not f.startswith("~$")]
            partes.append(f"{n}: {c} ({len(archivos)} archivo(s))")
        return OK, "; ".join(partes)
    prueba("Carpetas de importación", carpetas)

    # 6. Programador ------------------------------------------------------
    def programador():
        if not programador_activo:
            return AVISO, "No aplica (ejecución desde línea de comandos)."
        latido = A.ULTIMO_LATIDO.get("t")
        if not latido:
            return AVISO, "El programador aún no completa su primera revisión (espera 30 s y repite)."
        hace = (datetime.now() - latido).total_seconds()
        if hace > A.INTERVALO_REVISION * 4:
            return FALLA, f"El programador no responde desde hace {int(hace)} s."
        proximos = []
        for p in proyectos:
            if p["activo"]:
                px = A.proximo_envio(p)
                proximos.append(f"{p['nombre']}: {px:%d/%m %H:%M}" if px else f"{p['nombre']}: sin programar")
        txt = f"Activo (última revisión hace {int(hace)} s)."
        if proximos:
            txt += " Próximos envíos → " + "; ".join(proximos)
        return OK, txt
    prueba("Programador de envíos", programador)

    # 7. Modo de envío ----------------------------------------------------
    def modo():
        if cfg.get("modo_prueba") == "1":
            return AVISO, "Modo prueba ACTIVO: los correos no se envían (se guardan en salida/)."
        m = "directo" if cfg.get("outlook_modo") != "borrador" else "a Borradores"
        return OK, f"Envíos reales por Outlook ({m}); copia en Elementos enviados."
    prueba("Modo de envío", modo)

    # 8. Outlook ----------------------------------------------------------
    if incluir_outlook:
        def ol():
            lista = [c.lower() for c in A.outlook.cuentas()]
            remitentes = {usuarios[p["usuario_id"]]["correo"].lower() for p in proyectos
                          if p["activo"] and p["usuario_id"] in usuarios}
            faltan = sorted(r for r in remitentes if r not in lista)
            if faltan:
                return AVISO, (f"Outlook responde (cuentas: {', '.join(lista) or 'ninguna'}), pero no tiene "
                               f"{', '.join(faltan)}; se usaría la cuenta predeterminada.")
            return OK, f"Outlook responde. Cuentas: {', '.join(lista)}."
        prueba("Conexión con Outlook", ol)

    resumen = {e: sum(1 for r in resultados if r["estado"] == e) for e in (OK, AVISO, FALLA)}
    return {"fecha": datetime.now().strftime("%Y-%m-%d %H:%M:%S"), "version": A.VERSION,
            "resultados": resultados, "resumen": resumen,
            "estado": FALLA if resumen[FALLA] else (AVISO if resumen[AVISO] else OK)}


def guardar(A, informe):
    con = A.conectar()
    con.execute("INSERT OR REPLACE INTO config(clave, valor) VALUES ('humo_ultimo', ?)",
                (json.dumps(informe, ensure_ascii=False),))
    con.commit()
    con.close()


def ultimo(A):
    con = A.conectar()
    try:
        fila = con.execute("SELECT valor FROM config WHERE clave='humo_ultimo'").fetchone()
    except sqlite3.Error:
        fila = None
    con.close()
    try:
        return json.loads(fila[0]) if fila else None
    except ValueError:
        return None


def texto(informe):
    marcas = {OK: "OK   ", AVISO: "AVISO", FALLA: "FALLA"}
    lineas = [f"PRUEBAS DE HUMO · SICE v{informe['version']} · {informe['fecha']}", ""]
    for r in informe["resultados"]:
        lineas.append(f"[{marcas[r['estado']]}] {r['nombre']} ({r['ms']} ms)")
        lineas.append(f"        {r['detalle']}")
    s = informe["resumen"]
    lineas += ["", f"Resultado: {s[OK]} OK · {s[AVISO]} avisos · {s[FALLA]} fallas"]
    return "\n".join(lineas)
