"""
Cliente mínimo para TFS / Azure DevOps Server / Azure DevOps Services.
Usa solo la biblioteca estándar (urllib) y autenticación con Token de Acceso
Personal (PAT).

URL de colección, ejemplos:
  TFS / Azure DevOps Server:  https://tfs.institucion.mx/tfs/DefaultCollection
  Azure DevOps (nube):        https://dev.azure.com/mi-organizacion
"""
import base64
import json
import re
import ssl
import urllib.error
import urllib.parse
import urllib.request

GUID = re.compile(r"^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

CAMPOS_BASE = [
    "System.Id", "System.Title", "System.State", "System.WorkItemType",
    "System.AssignedTo", "System.AreaPath", "System.Tags",
    "System.CreatedDate", "System.ChangedDate",
]
CAMPOS_EXTRA = ["Microsoft.VSTS.Common.Severity", "Microsoft.VSTS.Common.Priority"]


class ErrorTFS(Exception):
    pass


def _nombre_persona(valor):
    if not valor:
        return ""
    if isinstance(valor, dict):
        return valor.get("displayName") or valor.get("uniqueName") or ""
    # TFS antiguo: "Nombre Apellido <DOMINIO\\usuario>"
    return re.sub(r"\s*<[^>]*>\s*$", "", str(valor)).strip()


class ClienteTFS:
    def __init__(self, url, pat, api="5.0", verificar_ssl=True, timeout=40):
        if not url:
            raise ErrorTFS("Falta la URL de la colección de TFS (Configuración).")
        self.url = url.rstrip("/")
        self.pat = (pat or "").strip()
        self.api = api or "5.0"
        self.timeout = timeout
        self.ctx = ssl.create_default_context() if verificar_ssl else ssl._create_unverified_context()

    # ------------------------------------------------------------------
    def _req(self, metodo, ruta, cuerpo=None):
        url = ruta if ruta.startswith("http") else self.url + ruta
        datos = json.dumps(cuerpo).encode("utf-8") if cuerpo is not None else None
        r = urllib.request.Request(url, data=datos, method=metodo)
        r.add_header("Accept", "application/json")
        if datos is not None:
            r.add_header("Content-Type", "application/json")
        if self.pat:
            token = base64.b64encode((":" + self.pat).encode()).decode()
            r.add_header("Authorization", "Basic " + token)
        try:
            with urllib.request.urlopen(r, context=self.ctx, timeout=self.timeout) as resp:
                texto = resp.read().decode("utf-8", "replace")
        except urllib.error.HTTPError as e:
            detalle = ""
            try:
                detalle = json.loads(e.read().decode("utf-8", "replace")).get("message", "")
            except Exception:  # noqa: BLE001
                pass
            if e.code in (401, 203):
                raise ErrorTFS("TFS rechazó el acceso (401). Revisa el token PAT del usuario "
                               "y que tenga permiso de lectura de Work Items.") from None
            if e.code == 404:
                raise ErrorTFS(f"No se encontró el recurso (404). Revisa la URL de la colección "
                               f"y el nombre del proyecto. {detalle}") from None
            raise ErrorTFS(f"TFS respondió HTTP {e.code}. {detalle}") from None
        except urllib.error.URLError as e:
            raise ErrorTFS(f"No se pudo conectar con TFS: {e.reason}") from None
        except TimeoutError:
            raise ErrorTFS("TFS tardó demasiado en responder.") from None
        if texto.lstrip().startswith("<"):
            raise ErrorTFS("TFS devolvió una página de inicio de sesión en lugar de datos; "
                           "revisa el token PAT.")
        try:
            return json.loads(texto)
        except ValueError:
            raise ErrorTFS("Respuesta de TFS no válida.") from None

    # ------------------------------------------------------------------
    def ids_consulta(self, proyecto, consulta):
        """Ejecuta una consulta WIQL (texto) o una consulta guardada (GUID)."""
        q = (consulta or "").strip()
        if not q:
            return []
        p = urllib.parse.quote(proyecto or "", safe="")
        base = f"/{p}" if proyecto else ""
        if GUID.match(q):
            res = self._req("GET", f"{base}/_apis/wit/wiql/{q}?api-version={self.api}")
        else:
            res = self._req("POST", f"{base}/_apis/wit/wiql?api-version={self.api}", {"query": q})
        ids = [w["id"] for w in res.get("workItems") or []]
        if not ids:  # consultas de árbol / ligas
            vistos = []
            for rel in res.get("workItemRelations") or []:
                t = (rel.get("target") or {}).get("id")
                if t and t not in vistos:
                    vistos.append(t)
            ids = vistos
        return ids

    def work_items(self, ids):
        salida = []
        for i in range(0, len(ids), 200):
            lote = ",".join(str(x) for x in ids[i:i + 200])
            try:
                campos = ",".join(CAMPOS_BASE + CAMPOS_EXTRA)
                res = self._req("GET", f"/_apis/wit/workitems?ids={lote}&fields={campos}"
                                       f"&errorPolicy=omit&api-version={self.api}")
            except ErrorTFS:
                campos = ",".join(CAMPOS_BASE)  # el proceso no tiene Severity/Priority
                res = self._req("GET", f"/_apis/wit/workitems?ids={lote}&fields={campos}"
                                       f"&api-version={self.api}")
            salida.extend(x for x in res.get("value") or [] if x)
        return salida

    def consultar(self, proyecto, consulta, limite=2000):
        ids = self.ids_consulta(proyecto, consulta)[:limite]
        items = []
        for w in self.work_items(ids):
            f = w.get("fields") or {}
            wid = w.get("id") or f.get("System.Id")
            area = f.get("System.AreaPath") or ""
            items.append({
                "tfs_id": wid,
                "titulo": f.get("System.Title") or "",
                "tipo": f.get("System.WorkItemType") or "",
                "estado": f.get("System.State") or "",
                "asignado": _nombre_persona(f.get("System.AssignedTo")),
                "severidad": str(f.get("Microsoft.VSTS.Common.Severity") or ""),
                "prioridad": str(f.get("Microsoft.VSTS.Common.Priority") or ""),
                "area": area,
                "area_corta": area.split("\\")[-1] if area else "",
                "etiquetas": f.get("System.Tags") or "",
                "creado": (f.get("System.CreatedDate") or "")[:19],
                "modificado": (f.get("System.ChangedDate") or "")[:19],
                "url": f"{self.url}/{urllib.parse.quote(proyecto or '')}/_workitems/edit/{wid}",
            })
        return items

    def url_consulta(self, proyecto, consulta):
        q = (consulta or "").strip()
        if GUID.match(q):
            return f"{self.url}/{urllib.parse.quote(proyecto or '')}/_queries/query/{q}"
        return None
