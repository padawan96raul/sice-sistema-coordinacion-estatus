import os, sys, tempfile, sqlite3, shutil
d=tempfile.mkdtemp(); db=os.path.join(d,"e.db"); os.environ["ESTATUS_DB"]=db
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import app as A, humo
c=A.cliente_interno()
c.post("/usuarios/nuevo",data={"nombre":"Usuario Demo","correo":"demo@ejemplo.mx"})
base={"nombre":"SIREP","usuario_id":"1","para":"jefa@ejemplo.mx","destinatario_nombre":"Jefa","dias_envio":["3"],"hora_envio":"16:00","activo":"1",
  "t_desc":["Dailys"],"t_estado":["Concluido"],"t_obs":[""],"t_origen":["manual"],"t_tfsid":[""],"t_rec":["1"]}
c.post("/proyectos/nuevo",data=base)
# caso del usuario: enlace pegado en la carpeta (datos existentes) -> migración al arrancar
con=A.conectar(); con.execute("update proyectos set import_carpeta='http://tfs.ejemplo.mx:8080/tfs/PM/SIREP', tfs_enlace=NULL, tfs_error='no existe' where id=1"); con.commit(); con.close()
A.inicializar_db()
con=A.conectar(); p=con.execute("select * from proyectos where id=1").fetchone(); con.close()
assert p["tfs_enlace"]=="http://tfs.ejemplo.mx:8080/tfs/PM/SIREP" and p["import_carpeta"]=="" and p["tfs_error"] is None
inf=humo.ejecutar(A); assert inf["resumen"]["falla"]==0, humo.texto(inf)
for u in ["/dashboard","/proyectos/1/dashboard","/proyectos/1/importar","/proyectos/1/editar"]:
    r=c.get(u).get_data(as_text=True); assert "Abrir en TFS" in r and "http://tfs.ejemplo.mx:8080/tfs/PM/SIREP" in r, u
# formulario: pegar URL en carpeta otra vez -> se mueve; sin http -> se agrega
c.post("/proyectos/1/editar",data=dict(base, tfs_enlace="", import_carpeta="https://tfs.x/PM/AT"))
con=A.conectar(); p=con.execute("select * from proyectos where id=1").fetchone(); con.close()
assert p["tfs_enlace"]=="https://tfs.x/PM/AT" and p["import_carpeta"]==""
c.post("/proyectos/1/editar",data=dict(base, tfs_enlace="tfs.x/PM/OTRO", import_carpeta=""))
con=A.conectar(); p=con.execute("select * from proyectos where id=1").fetchone(); con.close()
assert p["tfs_enlace"]=="http://tfs.x/PM/OTRO"
# sin enlace: no aparece botón en el dashboard
c.post("/proyectos/1/editar",data=dict(base, tfs_enlace=""))
assert "Abrir en TFS" not in c.get("/dashboard").get_data(as_text=True)
print("V283 OK")
