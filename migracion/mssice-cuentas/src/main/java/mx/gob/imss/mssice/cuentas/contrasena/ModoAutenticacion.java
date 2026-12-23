package mx.gob.imss.mssice.cuentas.contrasena;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Como se autentica SICE. «directorio»: con el Directorio Activo, en OpenShift (decision del 18/12/2026).
 * «local»: contrasenas propias de SICE, para el servidor del equipo en la PC del jefe (decision del 22/12/2026).
 */
@Component
public class ModoAutenticacion {

    public static final String PROPIEDAD = "app.autenticacion.modo";
    public static final String DIRECTORIO = "directorio";
    public static final String LOCAL = "local";

    private final String modo;

    public ModoAutenticacion(@Value("${" + PROPIEDAD + "}") String modo) {
        String m = modo == null ? "" : modo.trim().toLowerCase();
        if (!m.equals(DIRECTORIO) && !m.equals(LOCAL))
            throw new IllegalStateException("SICE_AUTENTICACION debe ser «directorio» o «local».");
        this.modo = m;
    }

    public String valor() {
        return modo;
    }

    public boolean isLocal() {
        return LOCAL.equals(modo);
    }
}
