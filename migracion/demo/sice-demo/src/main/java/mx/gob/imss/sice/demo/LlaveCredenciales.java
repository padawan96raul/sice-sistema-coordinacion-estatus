package mx.gob.imss.sice.demo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.UserPrincipal;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;

/**
 * Llave AES-256 con que los micros cifran la contraseña del Instituto de cada persona (decisión del 22/12/2026: «se guarda cifrada con
 * una llave que solo está en la PC del jefe»). La genera este programa al azar la primera vez, en la carpeta de datos (nunca en el
 * repositorio ni en el paquete), y la pasa a los micros por su ambiente. Se lee solo con el usuario de Windows que abre SICE.
 * Si se pierde, las contraseñas guardadas ya no se pueden leer y SICE se las vuelve a pedir a cada quien: no se pierde nada más.
 */
final class LlaveCredenciales {

    static final String ARCHIVO = "llave-credenciales.key";

    private LlaveCredenciales() {
    }

    static String obtener(Path datos) throws IOException {
        Path archivo = datos.resolve(ARCHIVO);
        if (Files.exists(archivo)) {
            String guardada = Files.readString(archivo, StandardCharsets.US_ASCII).trim();
            try {
                if (Base64.getDecoder().decode(guardada).length == 32) return guardada;
            } catch (IllegalArgumentException e) {
                // Se reemplaza abajo.
            }
            Consola.paso("La llave de " + archivo + " no es válida: se genera otra (cada quien volverá a capturar su contraseña del Instituto).");
            Path anterior = datos.resolve("_to_delete");
            Files.createDirectories(anterior);
            Files.move(archivo, anterior.resolve(ARCHIVO + "." + System.currentTimeMillis()));
        }
        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        String llave = Base64.getEncoder().encodeToString(b);
        Files.writeString(archivo, llave, StandardCharsets.US_ASCII);
        soloPropietario(archivo);
        return llave;
    }

    /** Solo el usuario que corre SICE la puede leer (ACL en Windows, 600 en Linux). Si el sistema no lo permite, se deja como está. */
    private static void soloPropietario(Path archivo) {
        try {
            AclFileAttributeView acl = Files.getFileAttributeView(archivo, AclFileAttributeView.class);
            if (acl != null) {
                UserPrincipal yo = Files.getOwner(archivo);
                acl.setAcl(List.of(AclEntry.newBuilder().setType(AclEntryType.ALLOW).setPrincipal(yo)
                        .setPermissions(EnumSet.allOf(AclEntryPermission.class)).build()));
            } else {
                Files.setPosixFilePermissions(archivo, PosixFilePermissions.fromString("rw-------"));
            }
        } catch (IOException | UnsupportedOperationException e) {
            Consola.paso("No se pudieron restringir los permisos de " + archivo + "; queda con los de la carpeta.");
        }
    }
}
