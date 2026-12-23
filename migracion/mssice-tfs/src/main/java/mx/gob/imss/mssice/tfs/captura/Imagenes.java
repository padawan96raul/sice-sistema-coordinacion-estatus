package mx.gob.imss.mssice.tfs.captura;

/** Reconoce PNG y JPEG por su firma (no por la extensión ni por el Content-Type que manda el navegador). */
public final class Imagenes {

    private Imagenes() {
    }

    /** «image/png», «image/jpeg» o null si no es ninguna. */
    public static String mime(byte[] b) {
        if (b == null || b.length < 8) return null;
        if ((b[0] & 0xff) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G' && b[4] == '\r' && b[5] == '\n') return "image/png";
        if ((b[0] & 0xff) == 0xFF && (b[1] & 0xff) == 0xD8 && (b[2] & 0xff) == 0xFF) return "image/jpeg";
        return null;
    }

    public static String extension(String mime) {
        return "image/png".equals(mime) ? "png" : "jpg";
    }
}
