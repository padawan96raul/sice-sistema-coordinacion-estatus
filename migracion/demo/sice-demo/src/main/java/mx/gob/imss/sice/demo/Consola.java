package mx.gob.imss.sice.demo;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Mensajes en la ventana de la demo. En Windows la consola se pone en UTF-8 desde el .cmd (chcp 65001). */
final class Consola {

    private static final PrintStream SALIDA = new PrintStream(System.out, true, StandardCharsets.UTF_8);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    private Consola() {
    }

    static void paso(String texto) {
        linea("[" + LocalTime.now().format(HORA) + "] " + texto);
    }

    /** Con {@code --ventana} el mensaje va también a la ventana de SICE (con javaw no hay consola que lo muestre). */
    static void linea(String texto) {
        SALIDA.println(texto);
        Ventana.escribir(texto);
    }

    static void error(String texto) {
        linea("");
        linea("  ERROR: " + texto);
        linea("");
    }
}
