package mx.gob.imss.mssice.envios.formato;

import java.util.List;

/** El archivo no cumple los criterios del formato (ErrorFormato de formato_excel.py). Cada error dice hoja, fila y columna. */
public class ErrorFormato extends RuntimeException {

    private final transient List<String> errores;

    public ErrorFormato(List<String> errores) {
        super(String.join("; ", errores));
        this.errores = List.copyOf(errores);
    }

    public ErrorFormato(String error) {
        this(List.of(error));
    }

    public List<String> getErrores() {
        return errores;
    }
}
