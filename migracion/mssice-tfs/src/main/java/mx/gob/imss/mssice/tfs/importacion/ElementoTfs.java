package mx.gob.imss.mssice.tfs.importacion;

import java.time.Instant;

/**
 * Un renglón leído de TFS, de un archivo o de texto pegado, ya normalizado (el dict de importacion.py y tfs.py).
 *
 * @param numItem ID numérico de TFS; nulo si el renglón no trae uno (no se puede guardar: num_item_tfs es NOT NULL).
 * @param ref     el ID tal como venía, para avisar qué renglones se omitieron.
 */
public record ElementoTfs(Integer numItem, String ref, String titulo, String tipoWorkItem, String estado, String asignado,
                          String severidad, String prioridad, String area, String etiquetas, String iteracion,
                          Instant creado, Instant modificado, String url) {

    /** Último tramo de la ruta de área (area_corta de la 4.13): "Proyecto\\Módulo\\Login" → "Login". */
    public String areaCorta() {
        if (area == null || area.isBlank()) return "";
        String[] partes = area.split("[\\\\/]");
        return partes[partes.length - 1].trim();
    }
}
