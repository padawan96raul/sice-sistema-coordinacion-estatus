package mx.gob.imss.mssice.equipo.calculo;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Próximo envío semanal de un proyecto: port de proximo_envio de la 4.13 (app.py). */
public final class ProximoEnvio {

    private static final Pattern HORA = Pattern.compile("^([01]\\d|2[0-3]):[0-5]\\d$");

    private ProximoEnvio() {
    }

    /**
     * @param dias           días del envío semanal, «0,2,4» con 0 = lunes (sicec_dia_semana)
     * @param hora           HH:MM (ref_hora_envio)
     * @param ultimoEnvio    fecha del último envío completo; ese día ya no se vuelve a enviar
     * @return null si el proyecto no tiene días u hora válida. Si hoy toca y la hora ya pasó sin enviar, «ahora» (está atrasado).
     */
    public static LocalDateTime calcular(String dias, String hora, LocalDate ultimoEnvio, LocalDateTime ahora) {
        Set<Integer> seleccion = dias == null ? Set.of() : Arrays.stream(dias.split(",")).map(String::strip)
                .filter(s -> s.matches("[0-6]")).map(Integer::valueOf).collect(Collectors.toSet());
        if (seleccion.isEmpty() || hora == null || !HORA.matcher(hora).matches()) return null;
        LocalTime t = LocalTime.parse(hora);
        for (int i = 0; i <= 7; i++) {
            LocalDate dia = ahora.toLocalDate().plusDays(i);
            if (!seleccion.contains(dia.getDayOfWeek().getValue() - 1)) continue;
            LocalDateTime cuando = dia.atTime(t);
            if (i == 0 && Objects.equals(ultimoEnvio, dia)) continue;
            if (i == 0 && !cuando.isAfter(ahora)) return ahora;
            return cuando;
        }
        return null;
    }
}
