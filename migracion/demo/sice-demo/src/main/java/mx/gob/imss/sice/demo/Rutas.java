package mx.gob.imss.sice.demo;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Carpetas del paquete. La raíz es la carpeta que contiene {@code app/} (donde está este jar); se puede forzar con
 * {@code -Dsice.raiz}. Todo lo que la demo escribe queda en {@code datos/}: base, buzón, NFS y registros.
 */
record Rutas(Path raiz, Path app, Path datos, Path pgDatos, Path pgBinarios, Path buzon, Path nfs, Path registros, Path lib, Path micros,
             Path portal) {

    static Rutas resolver() throws IOException, URISyntaxException {
        return resolver("datos");
    }

    /** @param carpetaDatos «datos» para la demostración, «datos-servidor» para el servidor del equipo: nunca se mezclan. */
    static Rutas resolver(String carpetaDatos) throws IOException, URISyntaxException {
        String forzada = System.getProperty("sice.raiz");
        Path raiz;
        if (forzada != null && !forzada.isBlank()) {
            raiz = Path.of(forzada).toAbsolutePath().normalize();
        } else {
            Path jar = Path.of(SiceDemo.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            raiz = jar.getParent().getParent();
        }
        Path app = raiz.resolve("app");
        Path datos = raiz.resolve(carpetaDatos);
        Rutas r = new Rutas(raiz, app, datos, datos.resolve("base"), datos.resolve("postgres-bin"), datos.resolve("buzon"), datos.resolve("nfs"),
                datos.resolve("registros"), app.resolve("lib"), app.resolve("micros"), app.resolve("portal"));
        for (Path p : new Path[]{datos, r.buzon, r.nfs, r.registros}) Files.createDirectories(p);
        return r;
    }
}
