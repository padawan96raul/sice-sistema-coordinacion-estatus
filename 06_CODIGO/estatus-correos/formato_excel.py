"""
Formato de Excel para la ejecución de casos de prueba: se descarga con los criterios de aceptación,
se llena y se vuelve a cargar al sistema. Se genera y se lee solo con la biblioteca estándar.

Hojas del libro:
  1. «Criterios de aceptación»: cómo se llena y qué reglas debe cumplir cada columna.
  2. «Resumen por HU»: una fila por HU / CU / módulo con Total CP, Exitosos, Fallidos, Pendientes.
  3. «Casos de prueba»: (opcional) una fila por caso con su criterio de aceptación y su resultado;
     si se llena, el sistema calcula el resumen por HU a partir de aquí.
"""
import io
import re
import zipfile
from datetime import datetime
from xml.sax.saxutils import escape

import importacion

HOJA_CRITERIOS = "Criterios de aceptación"
HOJA_RESUMEN = "Resumen por HU"
HOJA_DETALLE = "Casos de prueba"
FILAS_FORMATO = 200            # filas preparadas con validaciones
FILA_INICIO = 4                # primera fila de datos (1: título, 2: totales, 3: encabezados)
RESULTADOS = ["Exitoso", "Fallido", "Pendiente", "No aplica"]
MAX_TEXTO = 500

CRITERIOS = [
    # hoja, columna, obligatorio, tipo, regla, ejemplo
    (HOJA_RESUMEN, "HU / CU / Módulo / Funcionalidad", "Sí", "Texto",
     "De 1 a 150 caracteres. No se puede repetir en otra fila.", "Agendar cita (Sprint 2)"),
    (HOJA_RESUMEN, "Total CP", "Sí", "Número entero",
     "Mayor que 0. Es el total de casos de prueba de la HU.", "40"),
    (HOJA_RESUMEN, "Exitosos", "Sí", "Número entero",
     "0 o más. Exitosos + Fallidos no puede ser mayor que Total CP.", "30"),
    (HOJA_RESUMEN, "Fallidos", "Sí", "Número entero",
     "0 o más. Exitosos + Fallidos no puede ser mayor que Total CP.", "4"),
    (HOJA_RESUMEN, "Pendientes", "No", "Número entero",
     "Si se deja vacío se calcula como Total − Exitosos − Fallidos. Si se captura, "
     "Exitosos + Fallidos + Pendientes debe ser igual a Total CP.", "6"),
    (HOJA_RESUMEN, "% Ejecución", "—", "Fórmula",
     "Se calcula sola: (Exitosos + Fallidos) ÷ Total CP. No se captura.", "85%"),
    (HOJA_RESUMEN, "Observaciones", "No", "Texto", f"Hasta {MAX_TEXTO} caracteres.", "Issues abiertos"),
    (HOJA_DETALLE, "ID del caso", "Sí", "Texto", "Único en toda la hoja.", "CP-001"),
    (HOJA_DETALLE, "HU / CU / Módulo / Funcionalidad", "Sí", "Texto",
     "A qué HU pertenece el caso. Los casos con el mismo nombre se suman en una fila del resumen.", "Agendar cita"),
    (HOJA_DETALLE, "Nombre del caso de prueba", "Sí", "Texto", "De 1 a 200 caracteres.",
     "Agendar cita en horario matutino"),
    (HOJA_DETALLE, "Criterio de aceptación", "Sí", "Texto",
     "Qué debe pasar para que el caso se considere aprobado.",
     "La cita se guarda y se envía la confirmación al correo"),
    (HOJA_DETALLE, "Resultado", "Sí", "Lista", "Uno de: " + ", ".join(RESULTADOS) +
     ". «No aplica» no cuenta en el total.", "Exitoso"),
    (HOJA_DETALLE, "Observaciones", "No", "Texto", f"Hasta {MAX_TEXTO} caracteres.", "Falla en el mensaje"),
]
HOJA_SGMP = "Formato SGMP (Diseño y Ejecución)"
CRITERIOS += [
    (HOJA_SGMP, "Caso de prueba", "Sí", "Texto",
     "Empieza con el ID del caso (CP001-…, CP 12 –…). La celda puede estar combinada en varias filas "
     "(una por paso); el caso termina donde empieza el siguiente. Un ID sin descripción ni estatus "
     "(ej. «CP033-») cuenta como CP identificado por diseñar: no entra en la ejecución pero baja el % de Diseño.", "CP001-Verificar que permita visualizar la solicitud"),
    (HOJA_SGMP, "Estatus", "Sí", "Lista",
     "Uno de: Exitoso, Fallido, Pendiente, No aplica (sin importar mayúsculas, acentos o punto final). "
     "Vacío o «[Selecciona]» cuenta como Pendiente. Si el caso tiene estatus por paso: algún Fallido → Fallido; "
     "si no, algún Pendiente → Pendiente; si todos son No aplica → No aplica; si no, Exitoso. "
     "«No aplica» no cuenta en el Total CP.", "Exitoso"),
    (HOJA_SGMP, "Observaciones", "No", "Texto",
     "Si contiene la HU (HU001, HU 10, HU010 BIS) el caso se agrupa en esa HU; si no, va a «Sin HU».",
     "HU001"),
    (HOJA_SGMP, "Encabezados", "Sí", "Texto",
     "En las primeras 15 filas de la hoja debe estar la fila con «Caso de prueba» y «Estatus». "
     "Se leen todas las hojas que la tengan (por ejemplo, una por ciclo); las demás se ignoran.", "—"),
]
REGLAS_GENERALES = [
    "También puedes cargar directamente el formato institucional «SGMP_PC_DA_DisEjePbaQA» "
    "(Diseño y Ejecución de Pruebas): ver las reglas de la sección «Formato SGMP».",
    "Llena la hoja «Resumen por HU» o la hoja «Casos de prueba» (si llenas las dos, manda «Casos de prueba»).",
    "No cambies los nombres de las hojas ni de los encabezados (fila 3).",
    "Empieza a capturar en la fila 4; las filas vacías se ignoran.",
    "Si alguna fila no cumple los criterios, el archivo completo se rechaza y el sistema te dice qué fila "
    "y qué columna corregir; no se guarda nada a medias.",
    "Al cargarlo, la tabla «Ejecución de casos de prueba» del estatus se reemplaza con lo del archivo.",
    "Guarda el archivo como .xlsx (Libro de Excel).",
]


class ErrorFormato(Exception):
    def __init__(self, errores):
        super().__init__("; ".join(errores))
        self.errores = errores


# --------------------------------------------------------------------------
# Generar el libro
# --------------------------------------------------------------------------
def _col(n):
    s = ""
    n += 1
    while n:
        n, r = divmod(n - 1, 26)
        s = chr(65 + r) + s
    return s


# estilos (índices de cellXfs)
E_NORMAL, E_TITULO, E_ENCAB, E_ENTRADA, E_FORMULA, E_PCT, E_TOTAL, E_TOTAL_PCT, E_TEXTO, E_SUBT, E_NUM = range(11)

ESTILOS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<numFmts count="1"><numFmt numFmtId="164" formatCode="0%"/></numFmts>
<fonts count="5">
<font><sz val="11"/><name val="Calibri"/></font>
<font><b/><sz val="14"/><color rgb="FF006657"/><name val="Calibri"/></font>
<font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
<font><b/><sz val="11"/><name val="Calibri"/></font>
<font><i/><sz val="10"/><color rgb="FF5F6866"/><name val="Calibri"/></font>
</fonts>
<fills count="5">
<fill><patternFill patternType="none"/></fill>
<fill><patternFill patternType="gray125"/></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FF002060"/><bgColor indexed="64"/></patternFill></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FFF2F2F2"/><bgColor indexed="64"/></patternFill></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FFE6F2EE"/><bgColor indexed="64"/></patternFill></fill>
</fills>
<borders count="2">
<border><left/><right/><top/><bottom/><diagonal/></border>
<border><left style="thin"><color rgb="FFBFBFBF"/></left><right style="thin"><color rgb="FFBFBFBF"/></right><top style="thin"><color rgb="FFBFBFBF"/></top><bottom style="thin"><color rgb="FFBFBFBF"/></bottom><diagonal/></border>
</borders>
<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
<cellXfs count="11">
<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
<xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
<xf numFmtId="0" fontId="2" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1" applyProtection="1"><alignment vertical="top" wrapText="1"/><protection locked="0"/></xf>
<xf numFmtId="0" fontId="0" fillId="3" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center"/></xf>
<xf numFmtId="164" fontId="0" fillId="3" borderId="1" xfId="0" applyNumberFormat="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center"/></xf>
<xf numFmtId="0" fontId="3" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center"/></xf>
<xf numFmtId="164" fontId="3" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center"/></xf>
<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf>
<xf numFmtId="0" fontId="4" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment wrapText="1" vertical="top"/></xf>
<xf numFmtId="1" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1" applyProtection="1"><alignment horizontal="center" vertical="top"/><protection locked="0"/></xf>
</cellXfs>
<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>
</styleSheet>"""


def _celda(ref, valor=None, estilo=0, formula=None):
    s = f' s="{estilo}"' if estilo else ""
    if formula is not None:
        return f'<c r="{ref}"{s}><f>{escape(formula)}</f></c>'
    if valor is None or valor == "":
        return f'<c r="{ref}"{s}/>'
    if isinstance(valor, (int, float)) and not isinstance(valor, bool):
        return f'<c r="{ref}"{s}><v>{valor}</v></c>'
    return f'<c r="{ref}"{s} t="inlineStr"><is><t xml:space="preserve">{escape(str(valor))}</t></is></c>'


def _hoja(filas, anchos, congelar=None, validaciones="", combinar=(), alturas=None):
    """filas: {num_fila: [xml de celdas]}."""
    cols = "".join(f'<col min="{i + 1}" max="{i + 1}" width="{w}" customWidth="1"/>' for i, w in enumerate(anchos))
    vista = ""
    if congelar:
        vista = (f'<sheetViews><sheetView workbookViewId="0"><pane ySplit="{congelar - 1}" '
                 f'topLeftCell="A{congelar}" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>')
    else:
        vista = '<sheetViews><sheetView workbookViewId="0"/></sheetViews>'
    cuerpo = "".join(
        f'<row r="{n}"{f" ht={chr(34)}{alturas[n]}{chr(34)} customHeight={chr(34)}1{chr(34)}" if alturas and n in alturas else ""}>'
        f'{"".join(c)}</row>' for n, c in sorted(filas.items()))
    merges = (f'<mergeCells count="{len(combinar)}">' + "".join(f'<mergeCell ref="{m}"/>' for m in combinar)
              + "</mergeCells>") if combinar else ""
    return ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
            '<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" '
            'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">'
            '<sheetPr><pageSetUpPr fitToPage="1"/></sheetPr>'
            f'{vista}<sheetFormatPr defaultRowHeight="15"/><cols>{cols}</cols><sheetData>{cuerpo}</sheetData>'
            f'{merges}{validaciones}<pageMargins left="0.5" right="0.5" top="0.6" bottom="0.6" header="0.3" footer="0.3"/>'
            '<pageSetup orientation="landscape" fitToWidth="1" fitToHeight="0"/></worksheet>')


def _validacion(rango, tipo, operador=None, f1=None, f2=None, titulo="", error="", aviso=""):
    op = f' operator="{operador}"' if operador else ""
    partes = [f'<dataValidation type="{tipo}"{op} allowBlank="1" showInputMessage="1" showErrorMessage="1" '
              f'errorTitle="{escape(titulo)}" error="{escape(error)}" promptTitle="{escape(titulo)}" '
              f'prompt="{escape(aviso)}" sqref="{rango}">']
    if f1 is not None:
        partes.append(f"<formula1>{escape(f1)}</formula1>")
    if f2 is not None:
        partes.append(f"<formula2>{escape(f2)}</formula2>")
    partes.append("</dataValidation>")
    return "".join(partes)


def generar(proyecto, titulo, filas):
    """Libro .xlsx (bytes) con los criterios y la tabla de ejecución actual del proyecto."""
    fin = FILA_INICIO + FILAS_FORMATO - 1

    # 1. Criterios de aceptación
    c = {1: [_celda("A1", "Formato de ejecución de casos de prueba · criterios de aceptación", E_TITULO)],
         2: [_celda("A2", f"Proyecto: {proyecto}" + (f" · {titulo}" if titulo else "") +
                    f" · descargado {datetime.now():%d/%m/%Y %H:%M}", E_SUBT)],
         4: [_celda("A4", "Cómo se llena", E_TITULO)]}
    n = 5
    for regla in REGLAS_GENERALES:
        c[n] = [_celda(f"A{n}", f"{n - 4}. {regla}", E_TEXTO)]
        n += 1
    n += 1
    c[n] = [_celda(f"A{n}", "Criterios por columna", E_TITULO)]
    n += 1
    c[n] = [_celda(f"{_col(i)}{n}", t, E_ENCAB) for i, t in
            enumerate(["Hoja", "Columna", "Obligatorio", "Tipo", "Criterio de aceptación", "Ejemplo"])]
    n += 1
    for fila in CRITERIOS:
        c[n] = [_celda(f"{_col(i)}{n}", v, E_TEXTO) for i, v in enumerate(fila)]
        n += 1
    combinar = ["A1:F1", "A2:F2", "A4:F4"] + [f"A{k}:F{k}" for k in range(5, 5 + len(REGLAS_GENERALES))]
    h1 = _hoja(c, [18, 30, 12, 14, 62, 30], combinar=combinar)

    # 2. Resumen por HU
    enc = ["HU / CU / Módulo / Funcionalidad", "Total CP", "Exitosos", "Fallidos", "Pendientes",
           "% Ejecución", "Observaciones"]
    r = {1: [_celda("A1", f"Ejecución de casos de prueba · {proyecto}" + (f" · {titulo}" if titulo else ""), E_TITULO)],
         2: [_celda("A2", "Total", E_TOTAL),
             _celda("B2", None, E_TOTAL, f"SUM(B{FILA_INICIO}:B{fin})"),
             _celda("C2", None, E_TOTAL, f"SUM(C{FILA_INICIO}:C{fin})"),
             _celda("D2", None, E_TOTAL, f"SUM(D{FILA_INICIO}:D{fin})"),
             _celda("E2", None, E_TOTAL, "B2-C2-D2"),
             _celda("F2", None, E_TOTAL_PCT, f"IF(B2=0,0,(C2+D2)/B2)")],
         3: [_celda(f"{_col(i)}3", t, E_ENCAB) for i, t in enumerate(enc)]}
    for k in range(FILAS_FORMATO):
        num = FILA_INICIO + k
        f = filas[k] if k < len(filas) else {}
        pend = f.get("pendientes", "")
        r[num] = [_celda(f"A{num}", f.get("nombre") or None, E_ENTRADA),
                  _celda(f"B{num}", f.get("total") if f else None, E_NUM),
                  _celda(f"C{num}", f.get("exitosos") if f else None, E_NUM),
                  _celda(f"D{num}", f.get("fallidos") if f else None, E_NUM),
                  _celda(f"E{num}", pend if str(pend).strip() != "" else None, E_NUM),
                  _celda(f"F{num}", None, E_PCT, f'IF(OR(B{num}="",B{num}=0),"",(C{num}+D{num})/B{num})'),
                  _celda(f"G{num}", f.get("obs") or None, E_ENTRADA)]
    rng = lambda col: f"{col}{FILA_INICIO}:{col}{fin}"  # noqa: E731
    val = ("<dataValidations count=\"7\">" +
           _validacion(rng("A"), "textLength", "between", "1", "150", "HU / CU / Módulo",
                       "Escribe de 1 a 150 caracteres.", "Nombre de la HU, CU, módulo o funcionalidad.") +
           _validacion(rng("B"), "whole", "between", "1", "100000", "Total CP",
                       "Debe ser un número entero mayor que 0.", "Total de casos de prueba de la HU.") +
           _validacion(rng("C"), "custom", None, f"AND(ISNUMBER(C{FILA_INICIO}),C{FILA_INICIO}>=0,"
                       f"INT(C{FILA_INICIO})=C{FILA_INICIO},C{FILA_INICIO}+N(D{FILA_INICIO})<=B{FILA_INICIO})",
                       titulo="Exitosos", error="Entero de 0 o más; Exitosos + Fallidos no puede ser mayor que Total CP.",
                       aviso="Casos ejecutados con resultado exitoso.") +
           _validacion(rng("D"), "custom", None, f"AND(ISNUMBER(D{FILA_INICIO}),D{FILA_INICIO}>=0,"
                       f"INT(D{FILA_INICIO})=D{FILA_INICIO},N(C{FILA_INICIO})+D{FILA_INICIO}<=B{FILA_INICIO})",
                       titulo="Fallidos", error="Entero de 0 o más; Exitosos + Fallidos no puede ser mayor que Total CP.",
                       aviso="Casos ejecutados con resultado fallido.") +
           _validacion(rng("E"), "custom", None, f"AND(ISNUMBER(E{FILA_INICIO}),INT(E{FILA_INICIO})=E{FILA_INICIO},"
                       f"N(C{FILA_INICIO})+N(D{FILA_INICIO})+E{FILA_INICIO}=B{FILA_INICIO})",
                       titulo="Pendientes", error="Exitosos + Fallidos + Pendientes debe ser igual a Total CP. "
                       "Déjalo vacío para que se calcule solo.", aviso="Opcional: vacío = Total − Exitosos − Fallidos.") +
           _validacion(rng("G"), "textLength", "lessThanOrEqual", str(MAX_TEXTO), None, "Observaciones",
                       f"Máximo {MAX_TEXTO} caracteres.", "Opcional.") +
           _validacion(f"F{FILA_INICIO}:F{fin}", "custom", None, "FALSE", None, "% Ejecución",
                       "Esta columna se calcula sola; no la captures.", "Se calcula sola.") +
           "</dataValidations>")
    h2 = _hoja(r, [42, 11, 11, 11, 12, 12, 46], congelar=FILA_INICIO, validaciones=val, combinar=["A1:G1"],
               alturas={3: 30})

    # 3. Casos de prueba (detalle, opcional)
    enc_d = ["ID del caso", "HU / CU / Módulo / Funcionalidad", "Nombre del caso de prueba",
             "Criterio de aceptación", "Resultado", "Observaciones"]
    d = {1: [_celda("A1", "Casos de prueba (opcional): una fila por caso; el resumen por HU se calcula solo", E_TITULO)],
         2: [_celda("A2", "Resultado: " + " · ".join(RESULTADOS) + ". «No aplica» no cuenta en el total.", E_SUBT)],
         3: [_celda(f"{_col(i)}3", t, E_ENCAB) for i, t in enumerate(enc_d)]}
    for k in range(FILAS_FORMATO):
        num = FILA_INICIO + k
        d[num] = [_celda(f"{_col(i)}{num}", None, E_ENTRADA) for i in range(len(enc_d))]
    val_d = ("<dataValidations count=\"4\">" +
             _validacion(rng("A"), "textLength", "between", "1", "40", "ID del caso",
                         "De 1 a 40 caracteres; no se puede repetir.", "Ej. CP-001") +
             _validacion(rng("C"), "textLength", "between", "1", "200", "Nombre del caso",
                         "De 1 a 200 caracteres.", "Qué se prueba.") +
             _validacion(rng("E"), "list", None, '"' + ",".join(RESULTADOS) + '"', None, "Resultado",
                         "Elige un valor de la lista.", "Exitoso, Fallido, Pendiente o No aplica.") +
             _validacion(rng("F"), "textLength", "lessThanOrEqual", str(MAX_TEXTO), None, "Observaciones",
                         f"Máximo {MAX_TEXTO} caracteres.", "Opcional.") +
             "</dataValidations>")
    h3 = _hoja(d, [14, 34, 40, 48, 14, 40], congelar=FILA_INICIO, validaciones=val_d, combinar=["A1:F1", "A2:F2"],
               alturas={3: 30})

    hojas = [(HOJA_CRITERIOS, h1), (HOJA_RESUMEN, h2), (HOJA_DETALLE, h3)]
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("[Content_Types].xml",
                   '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
                   '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
                   '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
                   '<Default Extension="xml" ContentType="application/xml"/>'
                   '<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>'
                   '<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>'
                   + "".join(f'<Override PartName="/xl/worksheets/sheet{i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>'
                             for i in range(len(hojas))) + "</Types>")
        z.writestr("_rels/.rels",
                   '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
                   '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
                   '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>'
                   '</Relationships>')
        z.writestr("xl/workbook.xml",
                   '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
                   '<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" '
                   'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">'
                   '<bookViews><workbookView activeTab="1"/></bookViews><sheets>'
                   + "".join(f'<sheet name="{escape(n)}" sheetId="{i + 1}" r:id="rId{i + 1}"/>' for i, (n, _) in enumerate(hojas))
                   + '</sheets><calcPr calcId="191029" fullCalcOnLoad="1"/></workbook>')
        z.writestr("xl/_rels/workbook.xml.rels",
                   '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
                   '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
                   + "".join(f'<Relationship Id="rId{i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet{i + 1}.xml"/>'
                             for i in range(len(hojas)))
                   + f'<Relationship Id="rId{len(hojas) + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>'
                   '</Relationships>')
        z.writestr("xl/styles.xml", ESTILOS)
        for i, (_, xml) in enumerate(hojas):
            z.writestr(f"xl/worksheets/sheet{i + 1}.xml", xml)
    return buf.getvalue()


# --------------------------------------------------------------------------
# Leer y validar el libro lleno
# --------------------------------------------------------------------------
def _n(v):
    return importacion._norm(v)


def _entero(v):
    t = str(v if v is not None else "").strip().replace(",", "")
    if t == "":
        return None
    try:
        f = float(t)
    except ValueError:
        return "error"
    return int(f) if f == int(f) else "error"


def _buscar_hoja(hojas, nombre, encabezado):
    for k, filas in hojas.items():
        if _n(k) == _n(nombre):
            return filas
    for filas in hojas.values():  # por si cambiaron el nombre de la hoja: buscar por encabezados
        for fila in filas[:6]:
            if fila and _n(fila[0]) == _n(encabezado):
                return filas
    return None


def _inicio(filas, primer_encabezado):
    for i, fila in enumerate(filas[:10]):
        if fila and _n(fila[0]) == _n(primer_encabezado):
            return i + 1
    return FILA_INICIO - 1


RESULTADO_SINONIMOS = {
    "exitoso": "Exitoso", "exitosa": "Exitoso", "exito": "Exitoso", "aprobado": "Exitoso", "passed": "Exitoso",
    "pass": "Exitoso", "ok": "Exitoso", "fallido": "Fallido", "fallida": "Fallido", "fallo": "Fallido",  # «pass» es el estado de un caso de prueba, no una contraseña [MARCADOR-SECRETO]
    "failed": "Fallido", "fail": "Fallido", "rechazado": "Fallido", "pendiente": "Pendiente",
    "no ejecutado": "Pendiente", "not run": "Pendiente", "bloqueado": "Pendiente", "blocked": "Pendiente",
    "no aplica": "No aplica", "n/a": "No aplica", "na": "No aplica",
}



# --------------------------------------------------------------------------
# Formato institucional SGMP_PC_DA_DisEjePbaQA (Diseño y Ejecución de Pruebas)
# --------------------------------------------------------------------------
ESTATUS_SGMP = ["Exitoso", "Fallido", "Pendiente", "No aplica"]
CP_RE = re.compile(r"^\s*(CP[\s_-]*\d+)\s*[-–—:.)]*\s*(.*)$", re.I | re.S)
HU_RE = re.compile(r"\bHU\s*[-_]?\s*(\d+)(\s+BIS)?", re.I)


def _encabezado_sgmp(filas):
    """(índice de la fila de encabezados, {campo: columna}) o None."""
    for i, fila in enumerate(filas[:15]):
        normal = [_n(c) for c in fila]
        if "caso de prueba" in normal and "estatus" in normal:
            col = {"caso": normal.index("caso de prueba"), "estatus": normal.index("estatus")}
            for campo, nombres in (("obs", ("observaciones", "observacion")), ("paso", ("paso",)),
                                   ("idpaso", ("id paso",))):
                for k, h in enumerate(normal):
                    if h in nombres:
                        col[campo] = k
                        break
            return i, col
    return None


def _estatus_sgmp(v):
    t = _n(v).strip(" .;,")
    if not t or t in ("[selecciona]", "selecciona", "-"):
        return ""
    return RESULTADO_SINONIMOS.get(t) or RESULTADO_SINONIMOS.get(t.replace(".", "")) or None


def _ciclo(filas, hasta):
    for i in range(min(hasta, len(filas) - 1)):
        for k, c in enumerate(filas[i]):
            if _n(c).startswith("sprint/ciclo") and i + 1 < len(filas) and k < len(filas[i + 1]):
                return str(filas[i + 1][k]).strip()
    return ""


def leer_sgmp(hojas, info=None):
    """Lee el formato institucional. Devuelve (filas, origen), None si no es ese formato, o lanza ErrorFormato."""
    encontradas = [(n, f, _encabezado_sgmp(f)) for n, f in hojas.items()]
    encontradas = [(n, f, e) for n, f, e in encontradas if e]
    if not encontradas:
        return None
    errores, casos, omitidos = [], [], 0
    for hoja, filas, (ini, col) in encontradas:
        ciclo = _ciclo(filas, ini) or hoja
        ids, actual = {}, None

        def cerrar(c):
            nonlocal omitidos
            if c is None:
                return
            if not c["desc"] and not c["estatus"] and not c["pasos"]:
                omitidos += 1
                return
            casos.append(c)

        for r, fila in enumerate(filas[ini + 1:], start=ini + 2):
            fila = [str(x).strip() for x in fila] + [""] * 4
            celda = fila[col["caso"]] if col["caso"] < len(fila) else ""
            if celda:
                cerrar(actual)
                m = CP_RE.match(celda)
                if not m:
                    errores.append(f"«{hoja}» fila {r}, Caso de prueba: «{celda[:40]}» debe empezar con el ID "
                                   "del caso (CP001-…).")
                    actual = None
                    continue
                cid = re.sub(r"[\s_-]+", "", m.group(1)).upper()
                if cid in ids:
                    errores.append(f"«{hoja}» fila {r}, Caso de prueba: «{cid}» está repetido en la hoja "
                                   f"(también en la fila {ids[cid]}).")
                ids[cid] = r
                actual = {"id": cid, "desc": m.group(2).strip(), "hoja": hoja, "ciclo": ciclo, "fila": r,
                          "estatus": [], "hu": "", "pasos": 0}
            if actual is None:
                continue
            est = fila[col["estatus"]] if col["estatus"] < len(fila) else ""
            e = _estatus_sgmp(est)
            if e is None:
                errores.append(f"«{hoja}» fila {r}, Estatus: «{est}» no es válido; usa "
                               + ", ".join(ESTATUS_SGMP) + ".")
            elif e:
                actual["estatus"].append(e)
            if "paso" in col and col["paso"] < len(fila) and fila[col["paso"]]:
                actual["pasos"] += 1
            if not actual["hu"] and "obs" in col and col["obs"] < len(fila):
                h = HU_RE.search(fila[col["obs"]])
                if h:
                    actual["hu"] = f"HU{int(h.group(1)):03d}" + (" BIS" if h.group(2) else "")
        cerrar(actual)
    if errores:
        raise ErrorFormato(errores)
    if not casos:
        raise ErrorFormato(["Encontré la hoja de Diseño y Ejecución, pero no tiene casos de prueba capturados."])
    grupos = {}
    for c in casos:
        st = c["estatus"]
        if "Fallido" in st:
            r = "Fallido"
        elif "Pendiente" in st or not st:
            r = "Pendiente"
        elif all(x == "No aplica" for x in st):
            r = "No aplica"
        else:
            r = "Exitoso"
        g = grupos.setdefault(c["hu"] or "Sin HU", {"total": 0, "exitosos": 0, "fallidos": 0, "pendientes": 0,
                                                     "fallidos_ids": [], "pendientes_ids": [], "na": 0})
        if r == "No aplica":
            g["na"] += 1
            continue
        g["total"] += 1
        g[{"Exitoso": "exitosos", "Fallido": "fallidos", "Pendiente": "pendientes"}[r]] += 1
        if r in ("Fallido", "Pendiente"):
            g[r.lower() + "s_ids"].append(c["id"])
    filas = []
    for hu, g in sorted(grupos.items(), key=lambda kv: (kv[0] == "Sin HU", kv[0])):
        if not g["total"]:
            continue
        obs = []
        if g["fallidos_ids"]:
            obs.append("Fallidos: " + ", ".join(g["fallidos_ids"]))
        if g["pendientes_ids"]:
            obs.append("Pendientes: " + ", ".join(g["pendientes_ids"]))
        if g["na"]:
            obs.append(f"No aplica: {g['na']}")
        filas.append({"nombre": hu, "total": g["total"], "exitosos": g["exitosos"], "fallidos": g["fallidos"],
                      "pendientes": g["pendientes"], "obs": "; ".join(obs)})
    if not filas:
        raise ErrorFormato(["Todos los casos están como «No aplica»; no hay nada que cargar."])
    if info is not None:  # CP identificados = casos que cuentan + ID reservados sin diseñar
        info["identificados"] = sum(g["total"] for g in grupos.values()) + omitidos
    ciclos = sorted({c["ciclo"] for c in casos})
    origen = (f"{len(casos)} casos de prueba del formato SGMP de Diseño y Ejecución "
              f"({', '.join(ciclos)})")
    if omitidos:
        origen += f"; {omitidos} ID sin descripción ni estatus cuentan como identificados por diseñar"
    return filas, origen


def leer(datos, nombre_archivo="formato.xlsx", info=None):
    """Devuelve (filas_de_ejecucion, origen) o lanza ErrorFormato con la lista de errores."""
    try:
        hojas = importacion.leer_archivo(nombre_archivo, datos)
    except importacion.ErrorImportacion as e:
        raise ErrorFormato([str(e)]) from None
    sgmp = leer_sgmp(hojas, info)
    if sgmp:
        return sgmp
    errores = []
    detalle = _buscar_hoja(hojas, HOJA_DETALLE, "ID del caso")
    if detalle:
        ini = _inicio(detalle, "ID del caso")
        casos, ids = [], {}
        for i, fila in enumerate(detalle[ini:], start=ini + 1):
            fila = [str(x).strip() for x in fila] + [""] * 6
            if not any(fila[:6]):
                continue
            cid, hu, nombre, criterio, res, obs = fila[:6]
            def err(col, msg):
                errores.append(f"«{HOJA_DETALLE}» fila {i}, {col}: {msg}")
            if not cid:
                err("ID del caso", "es obligatorio.")
            elif cid.lower() in ids:
                err("ID del caso", f"«{cid}» está repetido (también en la fila {ids[cid.lower()]}).")
            else:
                ids[cid.lower()] = i
            if not hu:
                err("HU / CU / Módulo", "es obligatorio.")
            if not nombre:
                err("Nombre del caso", "es obligatorio.")
            elif len(nombre) > 200:
                err("Nombre del caso", "tiene más de 200 caracteres.")
            if not criterio:
                err("Criterio de aceptación", "es obligatorio.")
            r = RESULTADO_SINONIMOS.get(_n(res))
            if not r:
                err("Resultado", f"«{res or 'vacío'}» no es válido; usa {', '.join(RESULTADOS)}.")
            if len(obs) > MAX_TEXTO:
                err("Observaciones", f"tiene más de {MAX_TEXTO} caracteres.")
            casos.append((cid, hu, r, obs))
        if casos and not errores:
            res = {}
            for cid, hu, r, obs in casos:
                d = res.setdefault(hu, {"nombre": hu, "total": 0, "exitosos": 0, "fallidos": 0, "pendientes": 0,
                                        "fallidos_ids": []})
                if r == "No aplica":
                    continue
                d["total"] += 1
                d[{"Exitoso": "exitosos", "Fallido": "fallidos", "Pendiente": "pendientes"}[r]] += 1
                if r == "Fallido":
                    d["fallidos_ids"].append(cid)
            filas = [{"nombre": d["nombre"], "total": d["total"], "exitosos": d["exitosos"],
                      "fallidos": d["fallidos"], "pendientes": d["pendientes"],
                      "obs": ("Fallidos: " + ", ".join(d["fallidos_ids"])) if d["fallidos_ids"] else ""}
                     for d in res.values() if d["total"]]
            if not filas:
                raise ErrorFormato(["Todos los casos están como «No aplica»; no hay nada que cargar."])
            return filas, f"{len(casos)} casos de prueba de la hoja «{HOJA_DETALLE}»"
        if errores:
            raise ErrorFormato(errores)

    resumen = _buscar_hoja(hojas, HOJA_RESUMEN, "HU / CU / Módulo / Funcionalidad")
    if resumen is None:
        if len(hojas) == 1:
            resumen = next(iter(hojas.values()))
        else:
            raise ErrorFormato([f"No encontré la hoja «{HOJA_RESUMEN}». Descarga el formato del sistema y "
                                "captura ahí la información."])
    ini = _inicio(resumen, "HU / CU / Módulo / Funcionalidad")
    filas, vistos = [], {}
    for i, fila in enumerate(resumen[ini:], start=ini + 1):
        fila = [str(x).strip() for x in fila] + [""] * 7
        nombre, tot, exi, fal, pen, _pct, obs = fila[:7]
        if not any([nombre, tot, exi, fal, pen, obs]):
            continue
        def err(col, msg):
            errores.append(f"«{HOJA_RESUMEN}» fila {i}, {col}: {msg}")
        if _n(nombre) == "total":
            continue
        t, e, f, p = _entero(tot), _entero(exi), _entero(fal), _entero(pen)
        if not nombre:
            err("HU / CU / Módulo", "es obligatorio.")
        elif len(nombre) > 150:
            err("HU / CU / Módulo", "tiene más de 150 caracteres.")
        elif _n(nombre) in vistos:
            err("HU / CU / Módulo", f"«{nombre}» está repetido (también en la fila {vistos[_n(nombre)]}).")
        else:
            vistos[_n(nombre)] = i
        for col, v, minimo in (("Total CP", t, 1), ("Exitosos", e, 0), ("Fallidos", f, 0)):
            if v is None:
                err(col, "es obligatorio.")
            elif v == "error" or v < minimo:
                err(col, f"«{({'Total CP': tot, 'Exitosos': exi, 'Fallidos': fal})[col]}» debe ser un número entero"
                         f"{' mayor que 0' if minimo else ' de 0 o más'}.")
        if p == "error" or (isinstance(p, int) and p < 0):
            err("Pendientes", f"«{pen}» debe ser un número entero de 0 o más (o déjalo vacío).")
        if all(isinstance(x, int) for x in (t, e, f)):
            if e + f > t:
                err("Exitosos + Fallidos", f"suman {e + f} y no pueden ser más que Total CP ({t}).")
            elif isinstance(p, int) and e + f + p != t:
                err("Pendientes", f"Exitosos + Fallidos + Pendientes = {e + f + p}, debe ser igual a Total CP ({t}).")
        if len(obs) > MAX_TEXTO:
            err("Observaciones", f"tiene más de {MAX_TEXTO} caracteres.")
        filas.append({"nombre": nombre, "total": t, "exitosos": e, "fallidos": f,
                      "pendientes": p if isinstance(p, int) else "", "obs": obs})
    if errores:
        raise ErrorFormato(errores)
    if not filas:
        raise ErrorFormato([f"El archivo no tiene filas capturadas en «{HOJA_RESUMEN}» ni en «{HOJA_DETALLE}»."])
    return filas, f"{len(filas)} fila(s) de la hoja «{HOJA_RESUMEN}»"
