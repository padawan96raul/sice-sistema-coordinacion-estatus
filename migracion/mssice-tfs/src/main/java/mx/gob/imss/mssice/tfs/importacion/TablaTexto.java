package mx.gob.imss.mssice.tfs.importacion;

import java.util.ArrayList;
import java.util.List;

/** CSV, TSV o la tabla copiada de TFS o Excel (leer_texto de importacion.py). */
final class TablaTexto {

    private TablaTexto() {
    }

    static List<List<String>> leer(String texto) {
        String t = texto.replace("\r\n", "\n").replace('\r', '\n');
        t = t.replaceAll("^\n+|\n+$", "");
        if (t.isBlank()) return List.of();
        String muestra = t.substring(0, Math.min(t.length(), 5000));
        return parsear(t, delimitador(muestra));
    }

    /** Tabulador si lo hay (texto pegado); si no, el separador que más se repite fuera de comillas en la primera línea. */
    static char delimitador(String muestra) {
        if (muestra.indexOf('\t') >= 0) return '\t';
        String primera = muestra.split("\n", 2)[0];
        char mejor = ',';
        int max = -1;
        for (char c : new char[]{',', ';', '|'}) {
            int n = contarFueraDeComillas(primera, c);
            if (n > max) {
                max = n;
                mejor = c;
            }
        }
        return mejor;
    }

    private static int contarFueraDeComillas(String linea, char c) {
        int n = 0;
        boolean comillas = false;
        for (char x : linea.toCharArray()) {
            if (x == '"') comillas = !comillas;
            else if (x == c && !comillas) n++;
        }
        return n;
    }

    /** RFC 4180: comillas dobles, comillas escapadas ("") y saltos de línea dentro de un campo. */
    static List<List<String>> parsear(String t, char d) {
        List<List<String>> filas = new ArrayList<>();
        List<String> fila = new ArrayList<>();
        StringBuilder campo = new StringBuilder();
        boolean comillas = false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (comillas) {
                if (c == '"') {
                    if (i + 1 < t.length() && t.charAt(i + 1) == '"') {
                        campo.append('"');
                        i++;
                    } else {
                        comillas = false;
                    }
                } else {
                    campo.append(c);
                }
            } else if (c == '"' && campo.isEmpty()) {
                comillas = true;
            } else if (c == d) {
                fila.add(campo.toString());
                campo.setLength(0);
            } else if (c == '\n') {
                fila.add(campo.toString());
                campo.setLength(0);
                filas.add(fila);
                fila = new ArrayList<>();
            } else {
                campo.append(c);
            }
        }
        fila.add(campo.toString());
        filas.add(fila);
        return filas;
    }
}
