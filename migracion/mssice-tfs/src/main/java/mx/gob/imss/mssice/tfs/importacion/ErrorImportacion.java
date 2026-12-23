package mx.gob.imss.mssice.tfs.importacion;

/** El archivo o el texto pegado no se puede leer. El mensaje es para la persona (textos de importacion.py). */
public class ErrorImportacion extends RuntimeException {

    public ErrorImportacion(String mensaje) {
        super(mensaje);
    }
}
