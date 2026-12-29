package mx.gob.imss.sice.demo;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * SICE · demostración en una PC. Levanta, en este orden: PostgreSQL embebido, el directorio de prueba, el buzón simulado, los cinco
 * micros y el portal; la primera vez siembra los datos «(demo)»; y abre el navegador. Todo escucha solo en 127.0.0.1.
 * <p>
 * Lo que no hace, a propósito (RN-22): no envía correos reales (el servidor de correo es el buzón simulado), no consulta un TFS real
 * (el único host permitido es el TFS simulado en 127.0.0.1) y no usa el Directorio Activo (el directorio es de prueba). El TFS y el
 * buzón simulados piden la cuenta de cada persona como los del Instituto, para mostrar «Mi conexión» y qué pasa cuando cambia la
 * contraseña del mes. Las claves (base, token, directorio) se generan en cada arranque y solo viven en memoria; la llave de las
 * contraseñas del Instituto se guarda en la carpeta de datos ({@link LlaveCredenciales}).
 * <p>
 * Con {@code --servidor} es el <b>servidor del equipo</b> (decisión del 22/12/2026): corre en la PC del jefe con sus datos en
 * {@code datos-servidor/} (nunca se mezclan con la demostración), sin datos «(demo)» ni directorio de prueba, con contraseñas propias de
 * SICE ({@code SICE_AUTENTICACION=local}) y con el portal abierto a la red para que el equipo entre desde su navegador. Los micros y la
 * base siguen escuchando solo en 127.0.0.1: lo único que se ve desde otra PC es el portal. TFS y el correo se usan con la cuenta del
 * Instituto de cada persona («Mi conexión», decisión del 22/12/2026) cuando el jefe escribe en {@code sice-servidor.properties} los hosts
 * de TFS y el servidor de correo; sin eso, los datos de TFS se cargan con archivo y el correo se descarga como .eml.
 */
public final class SiceDemo {

    static final int PUERTO_PORTAL = Integer.getInteger("sice.puerto", 8480);
    private static final int PUERTO_BD = 15432;
    private static final int PUERTO_LDAP = 13890;
    private static final int PUERTO_SMTP = 12525;
    static final int PUERTO_TFS = 18480;
    private static final Map<String, Integer> PUERTOS = new LinkedHashMap<>();
    static {
        PUERTOS.put("proyectos", 18091);
        PUERTOS.put("cuentas", 18092);
        PUERTOS.put("tfs", 18093);
        PUERTOS.put("envios", 18094);
        PUERTOS.put("equipo", 18095);
    }

    private SiceDemo() {
    }

    /** El argumento que sigue a {@code nombre}, o null. */
    static String valor(String[] args, String nombre) {
        int i = java.util.Arrays.asList(args).indexOf(nombre);
        return i >= 0 && i + 1 < args.length && !args[i + 1].startsWith("--") ? args[i + 1] : null;
    }

    /**
     * «Cargar datos de la 4.13»: sin {@code --ejecutar} es simulación (reporte, nada se guarda). Con {@code --ejecutar} primero
     * respalda la base («antes-de-cargar-4-13») y después carga en una transacción. La carpeta {@code adjuntos} y el
     * {@code mapa-cuentas.csv} junto al {@code estatus.db} se usan solos si existen.
     */
    private static void cargar413(BaseDatos bd, Rutas rutas, ConfigServidor config, Path sqlite, String huerfanos, String[] args) throws Exception {
        boolean ejecutar = java.util.Arrays.asList(args).contains("--ejecutar");
        Path adjuntos = valor(args, "--adjuntos") != null ? Path.of(valor(args, "--adjuntos")).toAbsolutePath()
                : sqlite.resolveSibling("adjuntos");
        if (!Files.isDirectory(adjuntos)) adjuntos = null;
        Path mapa = valor(args, "--mapa-cuentas") != null ? Path.of(valor(args, "--mapa-cuentas")).toAbsolutePath()
                : sqlite.resolveSibling("mapa-cuentas.csv");
        if (!Files.isRegularFile(mapa)) mapa = null;
        else Consola.paso("Usuarios cambiados según " + mapa.getFileName() + ".");
        Semilla.Conexion conexion = () -> bd.conectar(BaseDatos.BASE, "postgres");
        // Los nativos de SQLite se extraen junto a los datos de SICE y no en la carpeta temporal de Windows.
        Path tmp = rutas.datos().resolve("tmp");
        Files.createDirectories(tmp);
        System.setProperty("org.sqlite.tmpdir", tmp.toString());
        String repetida = Carga413.yaCargada(conexion, sqlite);
        if (repetida != null) throw new IOException(repetida);
        if (ejecutar) {
            Consola.paso("Respaldando la base antes de cargar…");
            Respaldo.Hecho h = Respaldo.respaldar(conexion, config.respaldoCarpeta(), "antes-de-cargar-4-13", config.respaldoConservar());
            Consola.linea("  Respaldo: " + h.archivo());
        }
        Consola.paso((ejecutar ? "Cargando" : "Simulando la carga de") + " " + sqlite.getFileName()
                + (adjuntos == null ? " (sin carpeta adjuntos)" : " con la carpeta " + adjuntos) + "…");
        Carga413.Reporte r = Carga413.cargar(conexion, new Carga413.Opciones(sqlite, adjuntos, rutas.nfs(), "cuenta-migracion".equals(huerfanos),
                Carga413.leerMapa(mapa), ejecutar), tmp);
        Consola.linea("");
        for (String l : r.lineas()) Consola.linea("  " + l);
        Consola.linea("");
        if (ejecutar) {
            Consola.linea("  Datos de la 4.13 cargados. Abre SICE servidor como siempre.");
            Consola.linea("  Las cuentas llegan sin contraseña: en Cuentas, «Restablecer contraseña» le da a cada persona una temporal.");
        } else {
            Consola.linea("  Fue una simulación: no se guardó nada. Si el reporte está bien, carga de verdad.");
        }
        Consola.linea("");
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("--apoyo")) {
            Apoyo.main();
            return;
        }
        boolean servidor = java.util.Arrays.asList(args).contains("--servidor");
        boolean restablecerJefe = java.util.Arrays.asList(args).contains("--restablecer-jefe");
        boolean ventana = java.util.Arrays.asList(args).contains("--ventana");
        int iRestaurar = java.util.Arrays.asList(args).indexOf("--restaurar");
        Path restaurar = iRestaurar >= 0 && iRestaurar + 1 < args.length ? Path.of(args[iRestaurar + 1]).toAbsolutePath() : null;
        if (iRestaurar >= 0 && (restaurar == null || !servidor)) {
            Consola.error("Uso: --servidor --restaurar <archivo sice-respaldo-....zip>");
            System.exit(2);
            return;
        }
        // Carga de la 4.13: los huérfanos (H-10) los decide la persona, sin valor por omisión.
        Path cargar413 = valor(args, "--cargar-413") == null ? null : Path.of(valor(args, "--cargar-413")).toAbsolutePath();
        String huerfanos = valor(args, "--huerfanos");
        if (java.util.Arrays.asList(args).contains("--cargar-413")
                && (cargar413 == null || !servidor || huerfanos == null || !List.of("omitir", "cuenta-migracion").contains(huerfanos))) {
            Consola.error("Uso: --servidor --cargar-413 <estatus.db> --huerfanos omitir|cuenta-migracion [--adjuntos <carpeta>] [--mapa-cuentas <csv>] [--ejecutar]");
            System.exit(2);
            return;
        }
        if (ventana)
            Ventana.abrir(servidor ? "SICE servidor del equipo" : "SICE demo",
                    servidor ? "Mientras esta ventana esté abierta, el equipo puede entrar a SICE." : "Para detener SICE demo, cierra esta ventana.");
        Consola.linea("");
        if (servidor) {
            Consola.linea("  SICE · Sistema de Coordinación de Estatus — servidor del equipo");
            Consola.linea("  El equipo entra desde su navegador a esta PC. Mientras esta ventana esté abierta, SICE está disponible.");
        } else {
            Consola.linea("  SICE · Sistema de Coordinación de Estatus — demostración");
            Consola.linea("  Todo corre en esta PC. No envía correos reales ni consulta un TFS real ni el Directorio Activo:");
            Consola.linea("  el TFS y el servidor de correo son simulados y piden la cuenta de cada persona, como los del Instituto.");
        }
        Consola.linea("");
        Rutas rutas;
        ConfigServidor config;
        int puertoPortal;
        try {
            rutas = Rutas.resolver(servidor ? "datos-servidor" : "datos");
            config = servidor ? ConfigServidor.cargar(rutas.datos()) : null;
            puertoPortal = servidor ? config.puerto() : PUERTO_PORTAL;
            // Restaurar con SICE servidor abierto lo detendría a media jornada: se exige que esté cerrado.
            if (restaurar != null && alguienEscucha(puertoPortal))
                throw new IOException("SICE servidor está abierto. Ciérralo (el equipo deja de poder entrar) y vuelve a restaurar.");
            if (cargar413 != null && alguienEscucha(puertoPortal))
                throw new IOException("SICE servidor está abierto. Ciérralo (el equipo deja de poder entrar) y vuelve a cargar.");
            if (cargar413 != null && !Files.isRegularFile(cargar413)) throw new IOException("No existe " + cargar413 + ".");
            if (restaurar != null && !Files.isRegularFile(restaurar)) throw new IOException("No existe el respaldo " + restaurar + ".");
            if (!ventana) System.setProperty("java.awt.headless", "true");
            Micros.detenerAnteriores(rutas);
            BaseDatos.detenerAnterior(rutas);
            revisarPuertos(puertoPortal, servidor);
        } catch (Exception e) {
            // Sin esto, con la ventana el error se perdería: javaw no tiene consola y la ventana quedaría abierta sin decir nada.
            String motivo = e.getMessage() == null ? e.toString() : e.getMessage();
            Consola.error(motivo);
            Ventana.error(motivo);
            System.exit(1);
            return;
        }

        SecureRandom azar = new SecureRandom();
        Map<String, String> claves = Map.of("sicedsowner", aleatoria(azar, 24), "sicedsapp", aleatoria(azar, 24), "sicedslectura", aleatoria(azar, 24));
        String jwt = aleatoria(azar, 48);
        String claveDemo = "sice-" + (1000 + azar.nextInt(9000));
        String llave;
        try {
            llave = LlaveCredenciales.obtener(rutas.datos());
        } catch (IOException e) {
            Consola.error("No se pudo preparar la llave de las contraseñas: " + e.getMessage());
            Ventana.error("No se pudo preparar la llave de las contraseñas: " + e.getMessage());
            System.exit(1);
            return;
        }
        // Demo: la cuenta del Instituto de las personas «(demo)» es su usuario (solo, con DOMINIO\ o con @ejemplo.mx) y la clave de la sesión.
        java.util.function.BiPredicate<String, String> cuentaDemo = (usuario, clave) -> {
            String u = usuario == null ? "" : usuario.trim().toLowerCase(java.util.Locale.ROOT);
            if (u.contains("\\")) u = u.substring(u.lastIndexOf('\\') + 1);
            if (u.endsWith("@ejemplo.mx")) u = u.substring(0, u.length() - "@ejemplo.mx".length());
            String quien = u;
            return claveDemo.equals(clave) && Semilla.PERSONAS.stream().anyMatch(p -> p.usuario().equals(quien));
        };

        List<AutoCloseable> abiertos = new ArrayList<>();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> cerrar(abiertos), "cierre-sice-demo"));
        try {
            Consola.paso("Arrancando PostgreSQL 16 (la primera vez prepara la base, tarda un poco)…");
            BaseDatos bd = BaseDatos.arrancar(rutas, PUERTO_BD, claves);
            abiertos.add(bd);
            if (restaurar != null) {
                Consola.paso("Comprobando el respaldo y restaurándolo (puede tardar un poco)…");
                Respaldo.Hecho r = Respaldo.restaurar(() -> bd.conectar(BaseDatos.BASE, "postgres"), restaurar, config.respaldoCarpeta(), config.respaldoConservar());
                Consola.linea("");
                Consola.linea("  Respaldo restaurado: " + r.tablas() + " tablas, " + r.renglones() + " renglones.");
                Consola.linea("  Abre SICE servidor como siempre. Si alguien no puede entrar con su contraseña, el jefe la restablece en Cuentas.");
                Consola.linea("");
                cerrar(abiertos);
                System.exit(0);
                return;
            }
            if (cargar413 != null) {
                cargar413(bd, rutas, config, cargar413, huerfanos, args);
                cerrar(abiertos);
                System.exit(0);
                return;
            }
            if (!servidor) {
                Consola.paso("Directorio de prueba y buzón simulado…");
                abiertos.add(Directorio.arrancar(InetAddress.getLoopbackAddress(), PUERTO_LDAP, Semilla.PERSONAS.stream().map(Semilla.Persona::usuario).toList(), claveDemo));
                abiertos.add(BuzonSimulado.arrancar(InetAddress.getLoopbackAddress(), PUERTO_SMTP, rutas.buzon(), cuentaDemo));
                Consola.paso("TFS simulado (pide la cuenta de cada persona, como el del Instituto)…");
                abiertos.add(TfsSimulado.arrancar(InetAddress.getLoopbackAddress(), PUERTO_TFS, cuentaDemo));
            }

            Micros micros = new Micros(rutas);
            abiertos.add(micros);
            Map<String, Micros.Micro> lista = definir(rutas, bd, claves, jwt, llave, config);
            // mssice-proyectos aplica las migraciones; los demás solo las validan (como QA), así que van después.
            Consola.paso("Arrancando mssice-proyectos y creando las tablas…");
            micros.arrancar(lista.get("proyectos"));
            micros.esperar(lista.get("proyectos"), Duration.ofMinutes(4));
            Consola.paso("Arrancando mssice-cuentas, mssice-tfs, mssice-envios y mssice-equipo…");
            ExecutorService pool = Executors.newFixedThreadPool(4);
            List<Future<?>> esperas = new ArrayList<>();
            for (String n : List.of("cuentas", "tfs", "envios", "equipo")) {
                micros.arrancar(lista.get(n));
                esperas.add(pool.submit(() -> {
                    micros.esperar(lista.get(n), Duration.ofMinutes(4));
                    Consola.paso("  mssice-" + n + " listo.");
                    return null;
                }));
            }
            for (Future<?> f : esperas) {
                try {
                    f.get();
                } catch (java.util.concurrent.ExecutionException e) {
                    throw e.getCause() instanceof Exception ex ? ex : e;
                }
            }
            pool.shutdown();

            Semilla.Conexion conexion = () -> bd.conectar(BaseDatos.BASE, "postgres");
            if (servidor) {
                if (restablecerJefe) PrimerJefe.restablecer(conexion);
                else PrimerJefe.asegurar(conexion);
                abiertos.add(Portal.arrancar(new java.net.InetSocketAddress(0).getAddress(), puertoPortal, rutas.portal(), PUERTOS));
                String url = "http://127.0.0.1:" + puertoPortal + "/";
                Consola.linea("");
                Consola.linea("  ===============================================================");
                Consola.linea("   SICE servidor listo.");
                Consola.linea("");
                Consola.linea("   En esta PC:          " + url);
                for (String u : Red.direcciones(puertoPortal)) Consola.linea("   Desde otras PC:      " + u);
                Consola.linea("");
                Consola.linea("   El jefe entra con su cuenta y da de alta al equipo en Cuentas; SICE genera");
                Consola.linea("   la contraseña temporal de cada persona. Si alguien la olvida, el jefe la");
                Consola.linea("   restablece en Cuentas.");
                Consola.linea("   Si desde otra PC no abre, Windows está bloqueando el puerto " + puertoPortal + ": ver LEEME.txt.");
                Consola.linea("   Datos guardados en " + rutas.datos());
                Consola.linea("   Para detener SICE, cierra esta ventana (el equipo deja de poder entrar).");
                Consola.linea("  ===============================================================");
                Consola.linea("");
                programarRespaldo(config, conexion);
                Ventana.listo(url);
                if (!Boolean.getBoolean("sice.sinNavegador")) abrirNavegador(url);
                new CountDownLatch(1).await();
            }
            if (Semilla.haceFalta(conexion))
                new Semilla(jwt, local("proyectos"), local("tfs"), local("envios")).sembrar(conexion);
            Semilla.conectarTfs(conexion, PUERTO_TFS);

            abiertos.add(Portal.arrancar(PUERTO_PORTAL, rutas.portal(), PUERTOS));
            String url = "http://127.0.0.1:" + PUERTO_PORTAL + "/";
            Consola.linea("");
            Consola.linea("  ===============================================================");
            Consola.linea("   SICE demo listo en " + url);
            Consola.linea("");
            Consola.linea("   Usuarios:  ana.demo, luis.demo, sofia.demo (operativos)");
            Consola.linea("              jefa.demo (jefa de área)");
            Consola.linea("   Clave de esta sesión (la misma para todos): " + claveDemo);
            Consola.linea("   Cambia en cada arranque y no se guarda en ningún archivo.");
            Consola.linea("");
            Consola.linea("   Correos «enviados»: carpeta datos\\buzon (no salen de la PC).");
            Consola.linea("   TFS y correo con la cuenta de cada quien: en SICE, «Mi conexión», con la");
            Consola.linea("   clave de esta sesión. Al reabrir SICE demo la clave cambia, como la contraseña");
            Consola.linea("   del Instituto cada mes, y SICE la vuelve a pedir.");
            Consola.linea("   Para detener SICE demo, cierra esta ventana.");
            Consola.linea("  ===============================================================");
            Consola.linea("");
            Ventana.listo(url);
            if (!Boolean.getBoolean("sice.sinNavegador")) abrirNavegador(url);
            new CountDownLatch(1).await();
        } catch (Exception e) {
            String motivo = e.getMessage() == null ? e.toString() : e.getMessage();
            Consola.error(motivo);
            Consola.linea("  Los registros están en " + rutas.registros());
            Ventana.error(motivo + "\n\nLos registros están en " + rutas.registros());
            cerrar(abiertos);
            System.exit(1);
        }
    }

    private static Map<String, Micros.Micro> definir(Rutas rutas, BaseDatos bd, Map<String, String> claves, String jwt, String llave,
                                                     ConfigServidor servidor) {
        Map<String, Micros.Micro> r = new LinkedHashMap<>();
        for (var e : PUERTOS.entrySet()) {
            String n = e.getKey();
            Map<String, String> v = new HashMap<>();
            v.put("PORT", Integer.toString(e.getValue()));
            v.put("SERVER_ADDRESS", "127.0.0.1");
            v.put("TZ", ZoneId.systemDefault().getId());
            v.put("SICE_BD_URL", bd.url());
            v.put("SICE_BD_USER", "sicedsapp");
            v.put("SICE_BD_PASSWORD", claves.get("sicedsapp"));
            v.put("POOL_MIN_IDLE", "1");
            v.put("POOL_MAX_SIZE", "5");
            v.put("POOL_IDLE_TIMEOUT", "600000");
            v.put("POOL_LIFETIME", "1800000");
            v.put("POOL_CONNECTION_TIMEOUT", "30000");
            v.put("JWT_SECRET", jwt);
            v.put("JWT_ISSUER", "mssice-cuentas");
            v.put("JPA_SHOW_SQL", "false");
            v.put("DOCS_ENABLED", "true");
            v.put("SWAGGER_ENABLED", "true");
            v.put("SWAGGER_ROUTE", "/swagger-ui.html");
            v.put("HEALTH_DETAILS", "never");
            boolean migra = n.equals("proyectos");
            v.put("FLYWAY_MODO", migra ? "migrar" : "validar");
            v.put("FLYWAY_BASELINE", "false");
            v.put("FLYWAY_USER", migra ? "sicedsowner" : "sicedsapp");
            v.put("FLYWAY_PASSWORD", claves.get(migra ? "sicedsowner" : "sicedsapp"));
            // Llave de las contraseñas del Instituto («Mi conexión»): cuentas cifra; tfs y envios descifran. Va a los tres.
            if (n.equals("cuentas") || n.equals("tfs") || n.equals("envios")) v.put("SICE_LLAVE_CREDENCIALES", llave);
            boolean smtp = servidor == null || servidor.smtpHabilitado();
            switch (n) {
                case "cuentas" -> {
                    v.put("JWT_MINUTOS_ACCESO", "30");
                    v.put("JWT_MINUTOS_REFRESH", "120");
                    // Servidor: contraseñas propias de SICE. Con «local» el micro no lee AD_*; van solo porque el yaml no admite vacíos.
                    v.put("SICE_AUTENTICACION", servidor == null ? "directorio" : "local");
                    v.put("AD_URL", "ldap://127.0.0.1:" + PUERTO_LDAP);
                    v.put("AD_PRINCIPAL", Directorio.PRINCIPAL);
                    v.put("AD_EXIGIR_TLS", "false");
                    v.put("AD_TIMEOUT_MS", "3000");
                }
                case "tfs" -> {
                    v.put("IMPORTACION_MAX_ARCHIVO", "10MB");
                    // Sin token de cuenta de servicio: TFS se consulta con la cuenta del Instituto de cada persona («Mi conexión»).
                    // Demo (RN-22): el único host permitido es 127.0.0.1, el TFS simulado; nunca llega a un TFS real.
                    // Servidor: los hosts del TFS del Instituto que el jefe escribe en sice-servidor.properties; sin hosts, apagado.
                    boolean tfs = servidor == null || !servidor.tfsHosts().isBlank();
                    v.put("TFS_HABILITADO", Boolean.toString(tfs));
                    v.put("TFS_TOKEN", "");
                    v.put("TFS_API_VERSION", servidor == null ? "5.0" : servidor.tfsApiVersion());
                    v.put("TFS_HOSTS_PERMITIDOS", servidor == null ? "127.0.0.1" : (tfs ? servidor.tfsHosts() : "tfs.ejemplo.mx"));
                    v.put("TFS_TIMEOUT_MS", "15000");
                    // Sincronización periódica y antes del envío semanal, con la cuenta de la persona dueña de cada proyecto.
                    v.put("PROGRAMADOR_HABILITADO", Boolean.toString(tfs));
                    v.put("NFS_RUTA", rutas.nfs().toString());
                    v.put("NFS_AMBIENTE", servidor == null ? "DEMO" : "EQUIPO");
                }
                case "envios", "equipo" -> {
                    if (servidor == null) {
                        v.put("ENVIO_SMTP_HABILITADO", "true");
                        v.put("ENVIO_SMTP_HOST", "127.0.0.1");
                        v.put("ENVIO_SMTP_PUERTO", Integer.toString(PUERTO_SMTP));
                        v.put("ENVIO_SMTP_USUARIO", "");
                        v.put("ENVIO_SMTP_PASSWORD", "");
                        v.put("ENVIO_SMTP_STARTTLS", "false");
                        v.put("ENVIO_REMITENTE", "sice.demo@ejemplo.mx");
                        v.put("ENVIO_DOMINIOS_PERMITIDOS", "ejemplo.mx");
                    } else {
                        v.put("ENVIO_SMTP_HABILITADO", Boolean.toString(servidor.smtpHabilitado()));
                        v.put("ENVIO_SMTP_HOST", servidor.smtpHost());
                        v.put("ENVIO_SMTP_PUERTO", Integer.toString(servidor.smtpPuerto()));
                        v.put("ENVIO_SMTP_USUARIO", servidor.smtpUsuario());
                        // La contraseña del relay nunca va en el archivo (regla 3): si hace falta, la persona define ENVIO_SMTP_PASSWORD
                        // en su ambiente antes de abrir SICE servidor y el micro la hereda. Si no la definió, va vacía.
                        if (!System.getenv().containsKey("ENVIO_SMTP_PASSWORD")) v.put("ENVIO_SMTP_PASSWORD", "");
                        v.put("ENVIO_SMTP_STARTTLS", Boolean.toString(servidor.smtpStarttls()));
                        v.put("ENVIO_REMITENTE", servidor.remitente());
                        v.put("ENVIO_DOMINIOS_PERMITIDOS", servidor.dominios());
                    }
                    v.put("ENVIO_TIMEOUT_MS", "15000");
                    // Envío semanal automático (el día y la hora de cada proyecto) y resumen al jefe: solo con un servidor de correo.
                    v.put("PROGRAMADOR_HABILITADO", Boolean.toString(smtp));
                    if (n.equals("envios")) {
                        v.put("NFS_RUTA", rutas.nfs().toString());
                        v.put("IMPORTACION_MAX_ARCHIVO", "10MB");
                    }
                }
                default -> {
                }
            }
            r.put(n, new Micros.Micro(n, e.getValue(), Map.copyOf(v)));
        }
        return r;
    }

    private static String local(String micro) {
        return "http://127.0.0.1:" + PUERTOS.get(micro);
    }

    private static void revisarPuertos(int puertoPortal, boolean servidor) throws IOException {
        List<Integer> todos = new ArrayList<>(List.of(puertoPortal, PUERTO_BD));
        if (!servidor) todos.addAll(List.of(PUERTO_LDAP, PUERTO_SMTP, PUERTO_TFS));
        todos.addAll(PUERTOS.values());
        for (int p : todos) {
            try (ServerSocket s = new ServerSocket(p, 1, InetAddress.getLoopbackAddress())) {
                s.setReuseAddress(true);
            } catch (IOException e) {
                throw new IOException("El puerto " + p + " ya está en uso. ¿Hay otra ventana de SICE (demo o servidor) abierta? Ciérrala y vuelve a intentar.");
            }
        }
    }

    private static boolean alguienEscucha(int puerto) {
        try (java.net.Socket s = new java.net.Socket()) {
            s.connect(new java.net.InetSocketAddress(InetAddress.getLoopbackAddress(), puerto), 1500);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Un respaldo al día: cada 5 minutos revisa si ya pasó la hora y no hay uno de hoy en la carpeta. Si la PC estaba apagada a esa
     * hora, sale poco después de abrir SICE servidor. Un error se anota y se reintenta en una hora, sin detener SICE.
     */
    private static void programarRespaldo(ConfigServidor config, Semilla.Conexion conexion) {
        if (!config.respaldoActivo()) {
            Consola.paso("Respaldo automático apagado (respaldo.activo=false en sice-servidor.properties).");
            return;
        }
        Consola.paso("Respaldo automático diario a las " + config.respaldoHora() + " en " + config.respaldoCarpeta());
        java.util.concurrent.ScheduledExecutorService reloj = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "respaldo-sice");
            t.setDaemon(true);
            return t;
        });
        java.util.concurrent.atomic.AtomicReference<java.time.Instant> esperarHasta = new java.util.concurrent.atomic.AtomicReference<>(java.time.Instant.EPOCH);
        reloj.scheduleWithFixedDelay(() -> {
            try {
                if (java.time.Instant.now().isBefore(esperarHasta.get())) return;
                if (java.time.LocalTime.now().isBefore(config.respaldoHora()) || Respaldo.hayDeHoy(config.respaldoCarpeta())) return;
                Respaldo.Hecho h = Respaldo.respaldar(conexion, config.respaldoCarpeta(), null, config.respaldoConservar());
                Consola.paso("Respaldo listo: " + h.archivo() + " (" + h.tablas() + " tablas, " + h.renglones() + " renglones, SHA-256 verificado).");
            } catch (Exception e) {
                esperarHasta.set(java.time.Instant.now().plus(Duration.ofHours(1)));
                Consola.error("No se pudo hacer el respaldo automático (se reintenta en una hora): " + e.getMessage());
            }
        }, Long.getLong("sice.respaldo.primeraEspera", 120), 300, java.util.concurrent.TimeUnit.SECONDS);
    }

    static void abrirNavegador(String url) {
        String so = System.getProperty("os.name", "").toLowerCase();
        try {
            if (so.contains("win")) new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
            else if (so.contains("mac")) new ProcessBuilder("open", url).start();
            else new ProcessBuilder("xdg-open", url).start();
        } catch (IOException e) {
            Consola.paso("No se pudo abrir el navegador: abre " + url + " a mano.");
        }
    }

    private static String aleatoria(SecureRandom azar, int largo) {
        String letras = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
        StringBuilder sb = new StringBuilder(largo);
        for (int i = 0; i < largo; i++) sb.append(letras.charAt(azar.nextInt(letras.length())));
        return sb.toString();
    }

    private static synchronized void cerrar(List<AutoCloseable> abiertos) {
        for (int i = abiertos.size() - 1; i >= 0; i--) {
            try {
                abiertos.get(i).close();
            } catch (Exception e) {
                // Se cierra lo demás aunque algo falle.
            }
        }
        abiertos.clear();
    }
}
