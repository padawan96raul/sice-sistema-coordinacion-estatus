package mx.gob.imss.mssice.envios.correo;

import java.util.Locale;

/** Un destinatario: correo en minúsculas para comparar, nombre opcional para mostrar. */
public record Direccion(String nombre, String correo) {

    public Direccion {
        correo = correo == null ? "" : correo.strip().toLowerCase(Locale.ROOT);
        nombre = nombre == null || nombre.isBlank() ? null : nombre.strip();
    }

    public String dominio() {
        int i = correo.lastIndexOf('@');
        return i < 0 ? "" : correo.substring(i + 1);
    }

    /** «Nombre <correo>» o solo el correo, como en el historial de la 4.13. */
    public String texto() {
        return nombre == null ? correo : nombre + " <" + correo + ">";
    }
}
