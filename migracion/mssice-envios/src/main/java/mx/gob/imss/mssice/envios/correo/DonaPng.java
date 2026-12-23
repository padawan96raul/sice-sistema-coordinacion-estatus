package mx.gob.imss.mssice.envios.correo;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * La dona de hallazgos por estado como PNG (dona_png de graficas.py, 4.13): Outlook no muestra SVG. Sin AWT ni fuentes del
 * sistema, para que dibuje igual en una imagen de contenedor mínima: el número del centro sale de las máscaras de Inter Bold
 * que la 4.13 ya traía precalculadas ({@code correo/digitos.txt}).
 */
public final class DonaPng {

    /** Un segmento: su valor y su color «#rrggbb». */
    public record Segmento(int valor, String color) {
    }

    private record Glifo(int ancho, int alto, byte[] opacidad) {
    }

    private static final Map<Character, Glifo> GLIFOS = cargarGlifos();
    private static final int SOBREMUESTREO = 3;

    private DonaPng() {
    }

    public static byte[] dibujar(List<Segmento> segmentos, String centro, int tam, int grosor) {
        int ss = SOBREMUESTREO;
        int w = tam * ss;
        double rExt = w / 2.0 - ss;
        double rInt = w / 2.0 - ss - grosor * ss;
        int total = segmentos.stream().mapToInt(Segmento::valor).sum();
        int[] fondo = {255, 255, 255};
        int[] tinta = rgb("#1f2933");
        List<double[]> cortes = new ArrayList<>();
        List<int[]> colores = new ArrayList<>();
        double acum = 0;
        for (Segmento s : segmentos) {
            if (s.valor() > 0) {
                acum += total == 0 ? 0 : (double) s.valor() / total;
                cortes.add(new double[]{acum});
                colores.add(rgb(s.color()));
            }
        }
        double hueco = ss;                       // 2 px de separación entre segmentos
        int nAng = cortes.size() > 1 ? cortes.size() - 1 : 0;

        // Texto del centro.
        double altoT = w * 0.19;
        List<Glifo> txt = new ArrayList<>();
        for (char c : (centro == null ? "" : centro).toCharArray()) if (GLIFOS.containsKey(c)) txt.add(GLIFOS.get(c));
        double natural = txt.stream().mapToInt(Glifo::ancho).sum() * altoT / 150.0 * 1.04;
        if (natural > rInt * 1.6) altoT *= rInt * 1.6 / natural;
        double esc = altoT / 150.0;
        double sep = altoT * 0.04;
        double[] ox = new double[txt.size()];
        double anchoT = 0;
        for (int i = 0; i < txt.size(); i++) {
            ox[i] = anchoT;
            anchoT += txt.get(i).ancho() * esc + sep;
        }
        if (!txt.isEmpty()) anchoT -= sep;
        double x0 = w / 2.0 - anchoT / 2;
        double y0 = w / 2.0 - altoT / 2;

        long[] suma = new long[tam * tam * 3];
        double c0 = w / 2.0;
        for (int py = 0; py < w; py++) {
            double dy = py + 0.5 - c0;
            for (int px = 0; px < w; px++) {
                double dx = px + 0.5 - c0;
                double r = Math.hypot(dx, dy);
                int[] col = fondo;
                if (r >= rInt && r <= rExt && total > 0) {
                    double frac = ((Math.atan2(dx, -dy) / (2 * Math.PI)) % 1.0 + 1.0) % 1.0;
                    col = colores.get(colores.size() - 1);
                    for (int i = 0; i < cortes.size(); i++) {
                        if (frac <= cortes.get(i)[0]) {
                            col = colores.get(i);
                            break;
                        }
                    }
                    for (int i = 0; i < nAng; i++) {
                        double a = cortes.get(i)[0];
                        double d = Math.abs((((frac - a + 0.5) % 1.0) + 1.0) % 1.0 - 0.5) * 2 * Math.PI * r;
                        if (d < hueco) {
                            col = fondo;
                            break;
                        }
                    }
                } else if (r < rInt && !txt.isEmpty() && py >= y0 && py < y0 + altoT && px >= x0 && px < x0 + anchoT) {
                    int gy = (int) ((py - y0) / esc);
                    for (int i = 0; i < txt.size(); i++) {
                        Glifo g = txt.get(i);
                        int gx = (int) ((px - x0 - ox[i]) / esc);
                        if (gx >= 0 && gx < g.ancho() && gy >= 0 && gy < g.alto()) {
                            double a = (g.opacidad()[gy * g.ancho() + gx] & 0xff) / 255.0;
                            if (a > 0) {
                                col = new int[]{mezcla(fondo[0], tinta[0], a), mezcla(fondo[1], tinta[1], a), mezcla(fondo[2], tinta[2], a)};
                            }
                            break;
                        }
                    }
                }
                int k = ((py / ss) * tam + px / ss) * 3;
                suma[k] += col[0];
                suma[k + 1] += col[1];
                suma[k + 2] += col[2];
            }
        }
        int n = ss * ss;
        byte[] pix = new byte[tam * tam * 3];
        for (int i = 0; i < pix.length; i++) pix[i] = (byte) (suma[i] / n);
        return png(tam, tam, pix);
    }

    private static int mezcla(int f, int t, double a) {
        return (int) Math.round(f * (1 - a) + t * a);
    }

    static int[] rgb(String hex) {
        String h = hex.startsWith("#") ? hex.substring(1) : hex;
        return new int[]{Integer.parseInt(h.substring(0, 2), 16), Integer.parseInt(h.substring(2, 4), 16), Integer.parseInt(h.substring(4, 6), 16)};
    }

    private static byte[] png(int ancho, int alto, byte[] pix) {
        ByteArrayOutputStream filas = new ByteArrayOutputStream();
        for (int y = 0; y < alto; y++) {
            filas.write(0);
            filas.write(pix, y * ancho * 3, ancho * 3);
        }
        Deflater def = new Deflater(9);
        def.setInput(filas.toByteArray());
        def.finish();
        ByteArrayOutputStream z = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        while (!def.finished()) z.write(buf, 0, def.deflate(buf));
        def.end();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'});
        trozo(out, "IHDR", ByteBuffer.allocate(13).putInt(ancho).putInt(alto).put((byte) 8).put((byte) 2).put((byte) 0)
                .put((byte) 0).put((byte) 0).array());
        trozo(out, "IDAT", z.toByteArray());
        trozo(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void trozo(ByteArrayOutputStream out, String tipo, byte[] datos) {
        byte[] t = tipo.getBytes(StandardCharsets.US_ASCII);
        out.writeBytes(ByteBuffer.allocate(4).putInt(datos.length).array());
        out.writeBytes(t);
        out.writeBytes(datos);
        CRC32 crc = new CRC32();
        crc.update(t);
        crc.update(datos);
        out.writeBytes(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }

    private static Map<Character, Glifo> cargarGlifos() {
        Map<Character, Glifo> m = new HashMap<>();
        try (InputStream in = DonaPng.class.getResourceAsStream("/correo/digitos.txt")) {
            if (in == null) throw new IllegalStateException("Falta el recurso correo/digitos.txt");
            for (String linea : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                if (linea.isBlank() || linea.startsWith("#")) continue;
                String[] p = linea.strip().split(" ");
                Inflater inf = new Inflater();
                inf.setInput(Base64.getDecoder().decode(p[3]));
                int ancho = Integer.parseInt(p[1]);
                int alto = Integer.parseInt(p[2]);
                byte[] datos = new byte[ancho * alto];
                int leidos = 0;
                while (leidos < datos.length && !inf.finished()) leidos += inf.inflate(datos, leidos, datos.length - leidos);
                inf.end();
                m.put(p[0].charAt(0), new Glifo(ancho, alto, datos));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (DataFormatException e) {
            throw new IllegalStateException("correo/digitos.txt dañado", e);
        }
        return Map.copyOf(m);
    }
}
