package mx.gob.imss.mssice.envios.dto;

/** Un archivo para descargar (el .eml o el formato de Excel), o el sobre de error si no se pudo armar (el controller decide cuál responde). */
public record ArchivoDescarga(String nombre, byte[] datos, ResponseServiceDto error) {

    public static ArchivoDescarga de(String nombre, byte[] datos) {
        return new ArchivoDescarga(nombre, datos, null);
    }

    public static ArchivoDescarga conError(ResponseServiceDto error) {
        return new ArchivoDescarga(null, null, error);
    }
}
