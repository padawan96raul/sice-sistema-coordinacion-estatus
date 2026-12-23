# Base de infraestructura y sesión

Este portal conserva Angular 21 zoneless, los encabezados, el footer, las alertas y el diálogo existentes. Las hojas y componentes visuales se complementarán con la entrega de UX; el reloj de actividad y el contrato de sesión no dependen de esos estilos.

## Docker e imágenes

`Dockerfile` es multietapa. Compila con `npm ci`, comprueba la compatibilidad real de Node antes y después de instalar, exige `/dist/browser/index.html` y entrega únicamente los estáticos a Nginx. El proceso final declara `USER 1001:0`, escucha en 8080 y usa `/tmp` para PID y temporales, sin permisos `777`.

```bash
node tools/verificar-build.mjs --plan
docker build --build-arg NODE_IMAGE=<imagen-node-aprobada> --build-arg NGINX_IMAGE=<imagen-nginx-aprobada> -t <imagen-del-portal> .
```

Los valores predeterminados están en el Dockerfile y documentados en `config/imagenes-contenedor.json`; las pruebas comprueban su coincidencia. Son referencias observadas, no una comprobación de existencia en el registro. Para una entrega reproducible sustituirlas por referencias aprobadas por digest.

| Perfil | Node admitido por Angular | Selección del machote |
| --- | --- | --- |
| Angular 21 | 20 desde 20.19.0, 22 desde 22.12.0 o 24 desde 24.0.0 | Node 24 |
| Angular 18.2 heredado | 18 desde 18.19.1, 20 desde 20.11.1 o 22 desde 22.0.0 | Node 22; falta completar su imagen interna aprobada |

El perfil 18 permite analizar un proyecto heredado, no genera otro arquetipo ni migra sus dependencias. Su imagen debe pasarse explícitamente. Nginx se elige según la plataforma y su configuración, de forma independiente de Angular. Un tag como `nginx-124:1-29` no acredita por sí solo la versión del ejecutable; comprobarla en la imagen final.

El proxy de `ng serve` sigue en `proxy.conf.json`. No se distribuye como proxy del navegador en producción: las rutas de API deben estar resueltas por la plataforma o por una configuración de reverse proxy expresamente preparada para ese destino.

## Contrato de sesión

El contrato HTTP de negocio se valida en `core/api/respuesta-api.ts`: `businessMessage`, `data`,
`success`, `code` numérico y `errorCode` opcional. Los nuevos backends hacen coincidir HTTP y code;
el cliente conserva lectura compatible de errores de negocio heredados dentro de HTTP 200.
`ErrorApi` distingue negocio, HTTP, red y formato; no muestra HTML ni detalle interno como mensaje.

`ApiTableroService.get` entrega datos de lectura; `mutar<T>(metodo, API..., cuerpo)` devuelve el sobre
para conservar el mensaje de éxito, admite data nulo e invalida caché solo tras éxito. Las escrituras
no se cachean ni reintentan automáticamente. Los endpoints de autenticación conservan su adaptador
y sobre particular: no se migran con este cambio.

Para snapshots de escucha activa usar `get(..., parametros, { cache: false, spinner: false })` e
invalidar los cortes afectados. Los eventos/heartbeats no cuentan como actividad humana.
El transporte WebSocket/STOMP es opcional y requiere contrato de auth, ciclo de vida y recuperación;
no se añadió una conexión automática al portal. Las guías de frontend/backend del plugin contienen
las lecciones inspeccionadas y las pruebas que requiere cada integración.

- `SesionService` es el punto de acceso al estado. Su clave persistida se deriva del nombre del portal; cerrar sesión elimina únicamente esa clave, no todo `sessionStorage`.
- `ADAPTADOR_SESION` transforma la respuesta normalizada de login a `SesionProps`. El adaptador predeterminado interpreta JWT y valida la vigencia; no valida su firma ni sustituye al servidor. Sustituir el proveedor si cambian los claims o el formato del token y producir los campos comunes que necesita el guard, en particular `access_token` y `exp`.
- Si cambia el sobre o los nombres del contrato HTTP, adaptar `AutenticacionService` para seguir devolviendo `RespuestaServicio<TokenResponse>`. Un nuevo protocolo de autenticación puede requerir también adaptar el transporte; cambiar solo el mapper no implementa ese protocolo.
- `LoginService` es singleton. Una renovación concurrente se comparte entre guard e interceptor; termina con éxito, fallo o timeout. El cliente no registra tokens en consola. Un token de renovación nulo se elimina en lugar de heredar el de otro inicio de sesión.
- La revisión de sesión cambia al entrar/salir. Las respuestas tardías de renovación, login, perfil y logout no pueden reabrir o borrar la siguiente sesión. Una renovación normal conserva esa revisión.
- El interceptor agrega autenticación únicamente a las rutas propias de `PREFIJOS_API` y del mismo origen. Otros destinos requieren una adaptación explícita. Respeta `FormData`, limita el reintento tras 401 y no renueva login, refresh ni operaciones excluidas.
- Las cachés y el perfil local se invalidan al cambiar de sesión. El backend mantiene la autorización, revocación y vigencia reales.

La persistencia cifrada existente se conserva por compatibilidad y tolera datos dañados o almacenamiento bloqueado. Su clave distribuida en el cliente no constituye protección frente a código ejecutado en el navegador. La elección futura entre persistencia, memoria o cookies de servidor requiere el contrato correspondiente; no se cambia automáticamente.

## Inactividad configurable

`InactividadService` observa actividad de teclado, puntero, rueda y toque, y compara tiempos absolutos al volver a una pestaña suspendida. Expone `estado()` (`desactivada`, `activa`, `aviso`, `expirada`) y `restanteMs()` para la presentación que defina UX. No usa las peticiones HTTP ni la renovación del token como actividad del usuario.

Por defecto `inactividadMs` es `null`: no hay temporizador ni cierre por inactividad hasta definir la política del proyecto. Ejemplo de proveedor en `app.config.ts`, con tiempos ilustrativos que el proyecto debe decidir:

```typescript
import { POLITICA_SESION } from './core/auth/politica-sesion';

// Agregar a providers cuando se haya definido la política de este portal.
{ provide: POLITICA_SESION, useValue: {
    inactividadMs: 20 * 60_000,
    avisoAntesMs: 60_000,
    revisionMs: 1000,
    renovacionTimeoutMs: 15_000,
} }
```

`CicloSesionService` se inicia desde `App`. Activa actividad después de autenticar, no reinicia el plazo al renovar el token y limpia temporizadores y listeners al salir o destruirse. Al vencer cierra la sesión local y usa el diálogo existente. El aviso previo está expuesto como estado, sin imponer todavía un diseño visual. La revocación en servidor depende del contrato del backend; un cierre local no la acredita. El comportamiento es por pestaña, sin sincronización entre pestañas.

## Mantenimiento

Docker, Nginx, configuración de imágenes, herramientas, `core/`, `app.ts` y `app.config.ts` forman la base curada. El sync no los reemplaza desde otro portal. Se mejoran en un prototipo real generado, se prueban y después se promueven los archivos revisados. Los endpoints, claims y decisiones de negocio siguen siendo del proyecto.

```bash
npm ci
node tools/verificar-build.mjs
npx ng test --watch=false --browsers=ChromeHeadless
npx ng build --configuration production
```

No se requiere migrar los proyectos que sirvieron de referencia. Si se adapta un portal ya desplegado, planificar expresamente la migración de almacenamiento y tokens; este arquetipo está preparado para nuevos portales.

## Fuentes técnicas

- [Compatibilidad Angular y Node](https://angular.dev/reference/versions).
- [Argumentos de construcción Docker](https://docs.docker.com/build/building/variables/).
- [UID arbitrario y permisos de imágenes OpenShift](https://docs.redhat.com/en/documentation/openshift_container_platform/4.18/html/images/creating-images).
- [Proveedores de dependencias de Angular](https://angular.dev/guide/di/defining-dependency-providers).

Revisión: 23 de noviembre de 2026. Verificar imágenes y ejecución con el UID del ambiente receptor antes de desplegar.
