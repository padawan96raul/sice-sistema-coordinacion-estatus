package mx.gob.imss.sice.demo;

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Ventana propia de SICE (opción {@code --ventana}, con {@code javaw.exe}). En algunas PC del Instituto Windows no deja abrir una consola
 * desde un acceso directo («Memoria insuficiente para ejecutar este programa», visto el 22/12/2026 con el .cmd y con cmd.exe): esta
 * ventana reemplaza a la consola. Muestra los mismos mensajes, hace las preguntas en cuadros de diálogo y, al cerrarla, detiene SICE.
 */
final class Ventana {

    private static volatile Ventana actual;

    private final JFrame marco;
    private final JTextArea texto;
    private final JButton abrir;
    private volatile String url;

    private Ventana(String titulo, String aviso) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            // Se queda con el aspecto de Java.
        }
        marco = new JFrame(titulo);
        texto = new JTextArea();
        texto.setEditable(false);
        texto.setLineWrap(true);
        texto.setWrapStyleWord(true);
        texto.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        texto.setMargin(new java.awt.Insets(8, 8, 8, 8));
        abrir = new JButton("Abrir SICE en el navegador");
        abrir.setEnabled(false);
        abrir.addActionListener(e -> {
            if (url != null) SiceDemo.abrirNavegador(url);
        });
        JButton detener = new JButton("Detener SICE");
        detener.addActionListener(e -> confirmarCierre());
        JPanel abajo = new JPanel(new BorderLayout(8, 8));
        abajo.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        abajo.add(new JLabel(aviso), BorderLayout.CENTER);
        JPanel botones = new JPanel();
        botones.add(abrir);
        botones.add(detener);
        abajo.add(botones, BorderLayout.EAST);
        marco.getContentPane().add(new JScrollPane(texto), BorderLayout.CENTER);
        marco.getContentPane().add(abajo, BorderLayout.SOUTH);
        marco.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        marco.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                confirmarCierre();
            }
        });
        marco.setSize(900, 600);
        marco.setLocationRelativeTo(null);
        marco.setVisible(true);
        marco.toFront();
    }

    static void abrir(String titulo, String aviso) throws Exception {
        SwingUtilities.invokeAndWait(() -> actual = new Ventana(titulo, aviso));
    }

    static boolean activa() {
        return actual != null;
    }

    static void escribir(String linea) {
        Ventana v = actual;
        if (v == null) return;
        SwingUtilities.invokeLater(() -> {
            v.texto.append(linea + "\n");
            v.texto.setCaretPosition(v.texto.getDocument().getLength());
        });
    }

    /** @return lo que escribió la persona, o {@code null} si canceló. */
    static String preguntar(String pregunta) throws Exception {
        AtomicReference<String> r = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> r.set(JOptionPane.showInputDialog(actual.marco, pregunta.trim(), "SICE", JOptionPane.QUESTION_MESSAGE)));
        return r.get();
    }

    /** La contraseña temporal en un campo que se puede seleccionar y copiar. Solo en pantalla: no se escribe en ningún lado. */
    static void mostrarTemporal(String usuario, String temporal) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JTextField campo = new JTextField(temporal);
            campo.setEditable(false);
            campo.setFont(new Font(Font.MONOSPACED, Font.BOLD, 18));
            Object[] contenido = {"Cuenta del jefe: " + usuario, "Contraseña temporal (anótala; no se guarda en ningún archivo):", campo,
                    "Al entrar, SICE te pide cambiarla."};
            JOptionPane.showMessageDialog(actual.marco, contenido, "SICE · contraseña temporal", JOptionPane.INFORMATION_MESSAGE);
        });
    }

    static void listo(String direccion) {
        Ventana v = actual;
        if (v == null) return;
        v.url = direccion;
        SwingUtilities.invokeLater(() -> v.abrir.setEnabled(true));
    }

    static void error(String mensaje) {
        Ventana v = actual;
        if (v == null) return;
        try {
            SwingUtilities.invokeAndWait(() -> JOptionPane.showMessageDialog(v.marco, mensaje, "SICE · error", JOptionPane.ERROR_MESSAGE));
        } catch (Exception e) {
            // Igual se cierra.
        }
    }

    private void confirmarCierre() {
        int r = JOptionPane.showConfirmDialog(marco, "Si cierras esta ventana, SICE se detiene y nadie podrá entrar hasta que lo vuelvas a abrir.\n¿Detener SICE?",
                "SICE", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (r != JOptionPane.YES_OPTION) return;
        texto.append("\nDeteniendo SICE…\n");
        // System.exit corre el gancho de cierre (micros y base) fuera del hilo de la ventana.
        new Thread(() -> System.exit(0), "cierre-ventana").start();
    }
}
