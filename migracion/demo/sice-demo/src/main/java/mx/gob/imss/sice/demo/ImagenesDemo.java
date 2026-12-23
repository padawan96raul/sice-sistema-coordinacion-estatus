package mx.gob.imss.sice.demo;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Imágenes de ejemplo para el anexo del correo: una «consulta de TFS» y un «dashboard» dibujados aquí, con datos «(demo)».
 * En la 4.13 eran capturas de pantalla reales de TFS; la demo no consulta TFS (RN-22), así que se dibujan.
 */
final class ImagenesDemo {

    private static final Color AZUL = new Color(0x00, 0x5a, 0x9e);
    private static final Color GRIS = new Color(0xf3, 0xf3, 0xf3);
    private static final Color LINEA = new Color(0xdd, 0xdd, 0xdd);
    private static final Color TEXTO = new Color(0x20, 0x20, 0x20);

    private ImagenesDemo() {
    }

    /** Tabla con columnas ID, Título, Estado y Asignado a, como el resultado de una consulta de work items. */
    static byte[] consulta(String proyecto, List<String[]> filas) {
        int ancho = 900;
        int alto = 96 + 30 * (filas.size() + 1) + 24;
        BufferedImage img = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = lienzo(img);
        g.setColor(AZUL);
        g.fillRect(0, 0, ancho, 44);
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
        g.drawString("Consulta de TFS · Hallazgos abiertos · " + proyecto, 16, 28);
        g.setColor(TEXTO);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        g.drawString("Resultados: " + filas.size() + " elementos de trabajo (imagen de demostración)", 16, 74);
        int[] x = {16, 86, 600, 720};
        String[] cab = {"ID", "Título", "Estado", "Asignado a"};
        int y = 96;
        g.setColor(GRIS);
        g.fillRect(8, y, ancho - 16, 30);
        g.setColor(TEXTO);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        for (int i = 0; i < cab.length; i++) g.drawString(cab[i], x[i], y + 20);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        for (String[] f : filas) {
            y += 30;
            g.setColor(LINEA);
            g.drawLine(8, y, ancho - 8, y);
            g.setColor(AZUL);
            g.drawString(f[0], x[0], y + 20);
            g.setColor(TEXTO);
            g.drawString(recortar(f[1], 64), x[1], y + 20);
            g.drawString(f[2], x[2], y + 20);
            g.drawString(f[3].isBlank() ? "Sin asignar" : f[3], x[3], y + 20);
        }
        g.dispose();
        return png(img);
    }

    /** Barras de casos ejecutados por día contra la meta, como un widget de dashboard. */
    static byte[] dashboard(String titulo, String[] dias, int[] valores, int meta) {
        int ancho = 640;
        int alto = 340;
        BufferedImage img = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = lienzo(img);
        g.setColor(TEXTO);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        g.drawString(titulo, 16, 28);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        g.drawString("Casos ejecutados acumulados (imagen de demostración)", 16, 48);
        int base = alto - 40;
        int tope = 70;
        int x0 = 60;
        int paso = (ancho - x0 - 30) / dias.length;
        g.setColor(LINEA);
        for (int i = 0; i <= 4; i++) {
            int y = base - (base - tope) * i / 4;
            g.drawLine(x0, y, ancho - 20, y);
            g.setColor(new Color(0x60, 0x60, 0x60));
            g.drawString(Integer.toString(meta * i / 4), 24, y + 4);
            g.setColor(LINEA);
        }
        for (int i = 0; i < dias.length; i++) {
            int h = (base - tope) * valores[i] / meta;
            int bx = x0 + i * paso + paso / 4;
            g.setColor(AZUL);
            g.fillRoundRect(bx, base - h, paso / 2, h, 6, 6);
            g.fillRect(bx, base - Math.min(h, 4), paso / 2, Math.min(h, 4));
            g.setColor(TEXTO);
            g.drawString(dias[i], bx + paso / 4 - 10, base + 18);
            g.drawString(Integer.toString(valores[i]), bx + paso / 4 - 8, base - h - 6);
        }
        g.setColor(new Color(0x9a, 0x4d, 0x00));
        g.setStroke(new BasicStroke(2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[]{6, 4}, 0));
        g.drawLine(x0, tope, ancho - 20, tope);
        g.drawString("Meta: " + meta, ancho - 90, tope - 6);
        g.dispose();
        return png(img);
    }

    private static Graphics2D lienzo(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        return g;
    }

    private static String recortar(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private static byte[] png(BufferedImage img) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(img, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
