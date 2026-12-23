import {existsSync,readFileSync} from 'node:fs';
import {dirname,resolve} from 'node:path';
import {fileURLToPath} from 'node:url';

const ROOT=resolve(dirname(fileURLToPath(import.meta.url)),'..');
const read=path=>JSON.parse(readFileSync(path,'utf8'));
export function angularMajor(version){
  const match=/^[~^]?(\d+)\.\d+\.\d+(?:$|[-+])/.exec(version||'');
  if(!match)throw new Error('La versión de @angular/core requiere un perfil explícito compatible.');
  return Number(match[1]);
}
export function validateNode(version,profile){
  const match=/^v?(\d+)\.(\d+)\.(\d+)$/.exec(version);
  const minimum=match&&profile.minimumNodeByMajor[match[1]];
  if(!minimum)throw new Error('Node no es compatible con este perfil de Angular.');
  const actual=match.slice(1).map(Number);const expected=minimum.split('.').map(Number);
  for(let i=0;i<3;i++){
    if(actual[i]>expected[i])return;
    if(actual[i]<expected[i])throw new Error('La imagen requiere Node '+minimum+' o superior dentro de esa versión mayor.');
  }
}
export function inspect(project=ROOT){
  const pkg=read(resolve(project,'package.json'));
  const declared=angularMajor(pkg.dependencies?.['@angular/core']);
  const policies=read(resolve(ROOT,'config/imagenes-contenedor.json'));
  const profile=policies.profiles[declared];
  if(!profile)throw new Error('Angular '+declared+' no tiene un perfil revisado. Actualiza la matriz antes de construir.');
  const installed=resolve(project,'node_modules/@angular/core/package.json');
  if(existsSync(installed)&&angularMajor(read(installed).version)!==declared)throw new Error('Angular instalado no coincide con el declarado; ejecuta npm ci.');
  return {angular:declared,profile,nodeImage:policies.images.node[profile.recommendedNode]??null,nginxImage:policies.images.nginx};
}
if(process.argv[1]&&resolve(process.argv[1])===fileURLToPath(import.meta.url)){
  try{
    const args=process.argv.slice(2);let project=ROOT;let plan=false;
    for(let i=0;i<args.length;i++){
      if(args[i]==='--plan')plan=true;
      else if(args[i]==='--project'&&args[i+1])project=resolve(args[++i]);
      else throw new Error('Uso: verificar-build.mjs [--plan] [--project ruta]');
    }
    const result=inspect(project);
    if(!plan)validateNode(process.versions.node,result.profile);
    console.log(JSON.stringify({...result,node:process.versions.node,imageReferencesVerified:false},null,2));
  }catch(error){console.error(error.message);process.exitCode=1;}
}
