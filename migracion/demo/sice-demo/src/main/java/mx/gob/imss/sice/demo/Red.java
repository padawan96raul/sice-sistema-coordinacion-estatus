package mx.gob.imss.sice.demo;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Las direcciones con las que las otras PC de la red llegan al servidor del equipo. */
final class Red {

    private Red() {
    }

    static List<String> direcciones(int puerto) {
        List<String> r = new ArrayList<>();
        try {
            String nombre = InetAddress.getLocalHost().getHostName();
            if (nombre != null && !nombre.isBlank() && !nombre.equalsIgnoreCase("localhost")) r.add("http://" + nombre + ":" + puerto + "/");
        } catch (Exception e) {
            // Sin nombre se muestran solo las IP.
        }
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses()))
                    if (a instanceof Inet4Address && !a.isLinkLocalAddress()) r.add("http://" + a.getHostAddress() + ":" + puerto + "/");
            }
        } catch (Exception e) {
            // Igual queda el nombre de la PC.
        }
        if (r.isEmpty()) r.add("(no se encontró una dirección de red: revisa que la PC esté conectada)");
        return r;
    }
}
