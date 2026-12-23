package mx.gob.imss.mssice.envios.correo;

import java.util.List;

/**
 * El correo listo: asunto, cuerpo HTML (ASCII con entidades), texto plano, las cifras para la foto semanal y las imágenes que el
 * HTML cita como {@code cid:}. La vista previa las cambia por {@code data:}; el .eml y el relay las incrustan.
 */
public record CorreoArmado(String asunto, String html, String texto, Metricas metricas, List<Imagen> imagenes) {

    public CorreoArmado {
        imagenes = imagenes == null ? List.of() : List.copyOf(imagenes);
    }

    public CorreoArmado(String asunto, String html, String texto, Metricas metricas) {
        this(asunto, html, texto, metricas, List.of());
    }

    public record Metricas(int cpIdentificados, int cpDisenados, int avanceCp, int hallazgosTotal, int hallazgosAbiertos,
                           int hallazgosCerrados) {
    }

    /** {@code adjunto}: además de verse en el cuerpo, Outlook la lista como archivo (las capturas de TFS, como en la 4.13). */
    public record Imagen(String cid, String nombre, String mime, byte[] contenido, boolean adjunto) {
    }

    /** El HTML con cada {@code cid:} cambiado por la imagen en base64, para mostrarlo en el navegador. */
    public String htmlEnLinea() {
        String h = html;
        for (Imagen i : imagenes)
            h = h.replace("\"cid:" + i.cid() + "\"", "\"data:" + i.mime() + ";base64," + java.util.Base64.getEncoder().encodeToString(i.contenido()) + "\"");
        return h;
    }
}
