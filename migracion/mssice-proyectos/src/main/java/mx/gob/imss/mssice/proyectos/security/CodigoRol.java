package mx.gob.imss.mssice.proyectos.security;

/**
 * Codigos de rol de SICE que emite mssice-cuentas en el claim {@code roles}, ya con el prefijo ROLE_.
 * Salen del catalogo sicec_rol (operativo, jefe). El Directorio Activo solo autentica; el rol es de SICE.
 *
 * Las expresiones se centralizan aqui a proposito: nunca escribir hasAnyAuthority(...)
 * suelto en un controller, porque despues nadie sabe donde esta cada permiso.
 */
public final class CodigoRol {

    /** Analista QA: registra sus proyectos, captura el estatus y envia su correo. */
    public static final String OPERATIVO = "ROLE_OPERATIVO";
    /** Jefe de area: ve los proyectos del equipo y administra cuentas. */
    public static final String JEFE = "ROLE_JEFE";

    /** Expresiones para @PreAuthorize. */
    public static final String LECTURA = "hasAnyAuthority('ROLE_OPERATIVO','ROLE_JEFE')";
    /** Solo el operativo escribe sus proyectos (en la 4.13 el jefe los ve, no los edita). */
    public static final String ESCRITURA = "hasAuthority('ROLE_OPERATIVO')";
    public static final String ADMINISTRACION = "hasAuthority('ROLE_JEFE')";

    private CodigoRol() {
    }
}
