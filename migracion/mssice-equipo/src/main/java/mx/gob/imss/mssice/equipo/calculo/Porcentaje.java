package mx.gob.imss.mssice.equipo.calculo;

/** round() de Python redondea los .5 al par; se conserva para que las cifras sean las mismas que en la 4.13 y en el correo. */
public final class Porcentaje {

    private Porcentaje() {
    }

    public static int de(int parte, int total) {
        return total == 0 ? 0 : (int) Math.rint(parte * 100.0 / total);
    }

    public static int redondear(double valor) {
        return (int) Math.rint(valor);
    }
}
