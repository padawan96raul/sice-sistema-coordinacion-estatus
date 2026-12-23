"""
Lectura de datos exportados de TFS / Azure DevOps (o de cualquier matriz de
QA) sin usar la API: archivos CSV, Excel (.xlsx) o texto pegado desde la
tabla de resultados de una consulta.

Las columnas se detectan por nombre (inglés o español). No requiere librerías
externas.
"""
import csv
import fnmatch
import io
import os
import re
import unicodedata
import zipfile
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta

NS = "{http://schemas.openxmlformats.org/spreadsheetml/2006/main}"
NS_REL = "{http://schemas.openxmlformats.org/officeDocument/2006/relationships}"

# Campo interno -> nombres de columna aceptados (sin acentos, minúsculas)
SINONIMOS = {
    "tfs_id": ["id", "work item id", "id de elemento de trabajo", "identificador", "folio",
               "no", "no.", "num", "numero", "#", "id hallazgo", "id del hallazgo", "id caso",
               "id del caso", "id cp"],
    "titulo": ["title", "titulo", "nombre", "descripcion", "hallazgo", "resumen", "summary",
               "nombre del caso", "caso de prueba", "descripcion del hallazgo", "nombre del caso de prueba"],
    "estado": ["state", "estado", "estatus", "status", "estado actual"],
    "severidad": ["severity", "severidad", "criticidad", "impacto", "gravedad"],
    "prioridad": ["priority", "prioridad"],
    "asignado": ["assigned to", "asignado a", "asignado", "responsable", "owner", "desarrollador",
                 "atiende"],
    "tipo": ["work item type", "tipo de elemento de trabajo", "tipo", "type", "tipo de hallazgo"],
    "area": ["area path", "ruta de area", "ruta de acceso del area", "area", "modulo",
             "funcionalidad", "hu", "historia de usuario", "cu", "componente", "submodulo"],
    "etiquetas": ["tags", "etiquetas", "etiqueta"],
    "iteracion": ["iteration path", "ruta de iteracion", "ruta de acceso de iteracion", "iteracion",
                  "iteration", "sprint", "fase"],
    "creado": ["created date", "fecha de creacion", "fecha creacion", "fecha de registro",
               "fecha registro", "fecha de alta", "fecha deteccion", "fecha de deteccion", "fecha"],
    "modificado": ["changed date", "fecha de cambio", "fecha de modificacion", "fecha modificacion",
                   "fecha de actualizacion", "fecha de cierre"],
}
CAMPOS_FECHA = {"creado", "modificado"}

PATRONES_DEFAULT = {
    "hu": "*hu_*; *hu *; *historia*; *user stor*; *pbi*; *requerimiento*",
    "hallazgo": "*hallazgo*; *bug*; *defecto*; *incidencia*; *issue*",
    "tarea": "*tarea*; *task*; *actividad*",
    "caso": "*caso*; *test case*; *testcase*; *cp_*; *disenoejec*; *diseño*",
}
EXTENSIONES = (".csv", ".xlsx", ".xlsm", ".txt", ".tsv")


class ErrorImportacion(Exception):
    pass


def _norm(texto):
    t = unicodedata.normalize("NFKD", str(texto or "")).encode("ascii", "ignore").decode()
    return re.sub(r"\s+", " ", t.strip().lower().replace("_", " "))


# --------------------------------------------------------------------------
# Lectores
# --------------------------------------------------------------------------
def _col_indice(ref):
    letras = re.match(r"[A-Z]+", ref or "A").group(0)
    n = 0
    for ch in letras:
        n = n * 26 + (ord(ch) - 64)
    return n - 1


def leer_xlsx(datos):
    """Devuelve {nombre_hoja: filas} de un .xlsx usando solo la biblioteca estándar."""
    try:
        z = zipfile.ZipFile(io.BytesIO(datos))
    except zipfile.BadZipFile:
        raise ErrorImportacion("El archivo no es un Excel .xlsx válido. Si es .xls antiguo, "
                               "ábrelo en Excel y guárdalo como .xlsx o .csv.") from None
    nombres = set(z.namelist())
    compartidas = []
    if "xl/sharedStrings.xml" in nombres:
        raiz = ET.fromstring(z.read("xl/sharedStrings.xml"))
        for si in raiz.findall(NS + "si"):
            compartidas.append("".join(t.text or "" for t in si.iter(NS + "t")))
    libro = ET.fromstring(z.read("xl/workbook.xml"))
    rels = ET.fromstring(z.read("xl/_rels/workbook.xml.rels"))
    destinos = {r.get("Id"): r.get("Target") for r in rels}
    hojas = {}
    for hoja in libro.find(NS + "sheets"):
        destino = destinos.get(hoja.get(NS_REL + "id"), "")
        ruta = destino.lstrip("/") if destino.startswith("/") else "xl/" + destino
        if ruta not in nombres:
            continue
        filas = []
        for fila in ET.fromstring(z.read(ruta)).iter(NS + "row"):
            num = fila.get("r")
            if num and num.isdigit():  # Excel omite filas vacías: respetar la numeración real
                while len(filas) < int(num) - 1:
                    filas.append([])
            valores = {}
            for c in fila.findall(NS + "c"):
                t, v = c.get("t"), c.find(NS + "v")
                if t == "s" and v is not None:
                    val = compartidas[int(v.text)]
                elif t == "inlineStr":
                    val = "".join(x.text or "" for x in c.iter(NS + "t"))
                else:
                    val = v.text if v is not None and v.text is not None else ""
                valores[_col_indice(c.get("r"))] = val
            if valores:
                filas.append([valores.get(i, "") for i in range(max(valores) + 1)])
            else:
                filas.append([])
        hojas[hoja.get("name")] = filas
    return hojas


def _decodificar(datos):
    for cod in ("utf-8-sig", "cp1252", "latin-1"):
        try:
            return datos.decode(cod)
        except UnicodeDecodeError:
            continue
    return datos.decode("utf-8", "replace")


def leer_texto(texto):
    """CSV / TSV / texto pegado desde la tabla de TFS o Excel."""
    texto = texto.replace("\r\n", "\n").replace("\r", "\n").strip("\n")
    if not texto.strip():
        return []
    muestra = texto[:5000]
    if "\t" in muestra:
        delim = "\t"
    else:
        try:
            delim = csv.Sniffer().sniff(muestra, delimiters=",;|").delimiter
        except csv.Error:
            delim = ";" if muestra.count(";") > muestra.count(",") else ","
    return [fila for fila in csv.reader(io.StringIO(texto), delimiter=delim)]


def leer_archivo(nombre, datos):
    """Devuelve {hoja: filas} para cualquier formato soportado."""
    ext = os.path.splitext(nombre or "")[1].lower()
    if ext in (".xlsx", ".xlsm") or datos[:2] == b"PK":
        return leer_xlsx(datos)
    if ext == ".xls":
        raise ErrorImportacion("Los archivos .xls (Excel 97-2003) no se pueden leer. Ábrelo en Excel "
                               "y guárdalo como .xlsx o .csv.")
    return {"datos": leer_texto(_decodificar(datos))}


# --------------------------------------------------------------------------
# Detección de columnas
# --------------------------------------------------------------------------
def _mapear_encabezado(fila):
    mapa = {}
    normal = [_norm(c) for c in fila]
    # 1) coincidencia exacta  2) el encabezado empieza con el sinónimo
    for exacta in (True, False):
        for campo, sinonimos in SINONIMOS.items():
            if campo in mapa:
                continue
            for sin in sinonimos:
                for i, h in enumerate(normal):
                    if i in mapa.values() or not h:
                        continue
                    if (h == sin) if exacta else (len(sin) > 3 and h.startswith(sin)):
                        mapa[campo] = i
                        break
                if campo in mapa:
                    break
    return mapa


def _inferir_id(filas, i_enc, mapa):
    """Si no hay encabezado de ID reconocible (p. ej. al copiar de TFS llega "D"
    en lugar de "ID"), toma la columna cuyos valores son números enteros."""
    usadas = set(mapa.values())
    datos = [f for f in filas[i_enc + 1:i_enc + 41] if any(str(c).strip() for c in f)]
    if not datos:
        return
    ancho = max(len(f) for f in datos)
    for i in range(ancho):
        if i in usadas:
            continue
        valores = [str(f[i]).strip() for f in datos if i < len(f) and str(f[i]).strip()]
        if len(valores) >= max(1, int(len(datos) * 0.8)) and \
                all(re.fullmatch(r"\d{1,9}(\.0)?", _separar_enlace(v)[0]) for v in valores) and len(set(valores)) == len(valores):
            mapa["tfs_id"] = i
            return


def detectar(hojas):
    """Elige la hoja y la fila de encabezados con más columnas reconocidas.
    Devuelve (nombre_hoja, filas, indice_encabezado, mapa)."""
    mejor = None
    for nombre, filas in hojas.items():
        for i, fila in enumerate(filas[:25]):
            mapa = _mapear_encabezado(fila)
            puntos = len(mapa) + (2 if "titulo" in mapa else 0) + (1 if "estado" in mapa else 0)
            if mejor is None or puntos > mejor[0]:
                mejor = (puntos, nombre, filas, i, mapa)
    if mejor and "titulo" in mejor[4] and "tfs_id" not in mejor[4]:
        _inferir_id(mejor[2], mejor[3], mejor[4])
    if not mejor or "titulo" not in mejor[4]:
        raise ErrorImportacion(
            "No encontré una columna de título (Title / Título / Nombre / Descripción). "
            "Verifica que el archivo o el texto pegado incluya la fila de encabezados.")
    return mejor[1], mejor[2], mejor[3], mejor[4]


def _fecha(valor):
    v = str(valor or "").strip()
    if not v:
        return ""
    if re.fullmatch(r"\d{4,5}(\.\d+)?", v):  # número de serie de Excel
        try:
            return (datetime(1899, 12, 30) + timedelta(days=float(v))).strftime("%Y-%m-%dT%H:%M:%S")
        except (OverflowError, ValueError):
            return v
    v2 = re.sub(r"\s*(a\.?\s?m\.?|p\.?\s?m\.?)$", lambda m: " AM" if m.group(1)[0].lower() == "a" else " PM",
                v, flags=re.I)
    for fmt in ("%Y-%m-%dT%H:%M:%S", "%Y-%m-%d %H:%M:%S", "%Y-%m-%d",
                "%d/%m/%Y %I:%M:%S %p", "%d/%m/%Y %I:%M %p", "%d/%m/%Y %H:%M:%S", "%d/%m/%Y %H:%M",
                "%d/%m/%Y", "%m/%d/%Y %I:%M:%S %p", "%m/%d/%Y %I:%M %p", "%m/%d/%Y", "%d-%m-%Y"):
        try:
            return datetime.strptime(v2[:26].replace("Z", ""), fmt).strftime("%Y-%m-%dT%H:%M:%S")
        except ValueError:
            continue
    return v


ENLACE_MD = re.compile(r"^\s*\[([^\]]+)\]\((https?://[^)\s]+)\)\s*$")


def _separar_enlace(v):
    """'[11369](http://tfs/...id=11369)' -> ('11369', 'http://tfs/...'). Si no es enlace, (v, '')."""
    m = ENLACE_MD.match(str(v or ""))
    return (m.group(1).strip(), m.group(2)) if m else (str(v or "").strip(), "")


def _limpiar_id(v):
    v = _separar_enlace(v)[0]
    if re.fullmatch(r"\d+\.0", v):
        v = v[:-2]
    return v


def normalizar(filas, i_enc, mapa, url_base="", proyecto=""):
    items = []
    for fila in filas[i_enc + 1:]:
        if not any(str(c).strip() for c in fila):
            continue

        def val(campo):
            i = mapa.get(campo)
            return str(fila[i]).strip() if i is not None and i < len(fila) else ""

        titulo = _separar_enlace(val("titulo"))[0]
        if not titulo:
            continue
        ident = _limpiar_id(val("tfs_id"))
        enlace = _separar_enlace(val("tfs_id"))[1] or _separar_enlace(val("titulo"))[1]
        area = val("area")
        url = enlace
        if not url and url_base and ident.isdigit():
            url = f"{url_base.rstrip('/')}/{proyecto}/_workitems/edit/{ident}" if proyecto else \
                  f"{url_base.rstrip('/')}/_workitems/edit/{ident}"
        items.append({
            "tfs_id": int(ident) if ident.isdigit() else None,
            "ref": ident,
            "titulo": titulo,
            "tipo": val("tipo"),
            "estado": val("estado"),
            "asignado": re.sub(r"\s*<[^>]*>\s*$", "", val("asignado")),
            "severidad": val("severidad"),
            "prioridad": val("prioridad"),
            "area": area,
            "area_corta": re.split(r"[\\/]", area)[-1].strip() if area else "",
            "etiquetas": val("etiquetas"),
            "iteracion": val("iteracion"),
            "creado": _fecha(val("creado"))[:19],
            "modificado": _fecha(val("modificado"))[:19],
            "url": url,
        })
    return items


def importar(nombre, datos=None, texto=None, url_base="", proyecto=""):
    """Lee un archivo (bytes) o texto pegado. Devuelve (items, resumen)."""
    if texto is not None:
        hojas = {"texto pegado": leer_texto(texto)}
    else:
        hojas = leer_archivo(nombre, datos)
    hoja, filas, i_enc, mapa = detectar(hojas)
    items = normalizar(filas, i_enc, mapa, url_base, proyecto)
    encabezados = filas[i_enc]
    columnas = {campo: encabezados[i] for campo, i in mapa.items() if i < len(encabezados)}
    return items, {"hoja": hoja, "fila_encabezado": i_enc + 1, "columnas": columnas,
                   "registros": len(items)}


# --------------------------------------------------------------------------
# Carpeta de importación automática
# --------------------------------------------------------------------------
def buscar_en_carpeta(carpeta, patrones):
    """Devuelve el archivo más reciente de la carpeta cuyo nombre coincide con
    alguno de los patrones (separados por ';' o ','), o None."""
    if not carpeta or not os.path.isdir(carpeta):
        return None
    pats = [p.strip().lower() for p in re.split(r"[;,]", patrones or "") if p.strip()]
    mejor = None
    for nombre in os.listdir(carpeta):
        low = nombre.lower()
        if not low.endswith(EXTENSIONES) or low.startswith("~$"):
            continue
        if any(fnmatch.fnmatch(low, p) for p in pats):
            ruta = os.path.join(carpeta, nombre)
            mt = os.path.getmtime(ruta)
            if mejor is None or mt > mejor[1]:
                mejor = (ruta, mt)
    return mejor
