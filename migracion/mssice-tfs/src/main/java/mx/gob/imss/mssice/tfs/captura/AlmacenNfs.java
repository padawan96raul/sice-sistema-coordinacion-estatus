package mx.gob.imss.mssice.tfs.captura;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.UUID;
import mx.gob.imss.mssice.tfs.config.NfsPropiedades;
import org.springframework.stereotype.Component;

/**
 * Escribe y lee archivos del NFS. La ruta que se guarda en sicet_archivo es relativa a NFS_RUTA
 * ({@code SICE/<ambiente>/<tipo>/<idProyecto>/<uuid>.<ext>}) y nunca sale de esa carpeta (CHECK del DDL y validación aquí).
 * No borra: un archivo dado de baja se queda en el NFS para el respaldo, como en GPIA.
 */
@Component
public class AlmacenNfs {

    private final Path base;
    private final String ambiente;

    public AlmacenNfs(NfsPropiedades propiedades) {
        this.base = Path.of(propiedades.ruta()).toAbsolutePath().normalize();
        this.ambiente = propiedades.ambiente().strip().toUpperCase(Locale.ROOT);
        if (!ambiente.matches("[A-Z0-9]{2,10}"))
            throw new IllegalStateException("NFS_AMBIENTE debe ser DS, QA, PR u otra clave corta en mayúsculas");
    }

    /** @return la ruta relativa que se guarda en sicet_archivo */
    public String guardar(String tipo, Long idProyecto, String extension, byte[] contenido) throws IOException {
        String relativa = "SICE/" + ambiente + "/" + tipo + "/" + idProyecto + "/" + UUID.randomUUID() + "." + extension;
        Path destino = resolver(relativa);
        Files.createDirectories(destino.getParent());
        Files.write(destino, contenido, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        return relativa;
    }

    public byte[] leer(String relativa) throws IOException {
        return Files.readAllBytes(resolver(relativa));
    }

    Path resolver(String relativa) {
        if (relativa == null || relativa.startsWith("/") || relativa.contains("..") || relativa.contains("\\"))
            throw new IllegalArgumentException("Ruta de archivo no válida");
        Path p = base.resolve(relativa).normalize();
        if (!p.startsWith(base)) throw new IllegalArgumentException("Ruta de archivo fuera del NFS");
        return p;
    }
}
