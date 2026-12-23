package mx.gob.imss.mssice.tfs.importacion;

import java.util.List;
import java.util.Map;

/**
 * Lo leído y cómo se leyó (el resumen de importar() en la 4.13).
 *
 * @param columnas campo interno → encabezado del archivo, para que la persona vea qué columna se tomó.
 */
public record ResultadoImportacion(List<ElementoTfs> elementos, String hoja, int filaEncabezado, Map<String, String> columnas) {
}
