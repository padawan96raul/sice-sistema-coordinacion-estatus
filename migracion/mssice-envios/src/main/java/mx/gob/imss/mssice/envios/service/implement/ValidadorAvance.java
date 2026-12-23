package mx.gob.imss.mssice.envios.service.implement;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import mx.gob.imss.mssice.envios.correo.Avance;
import mx.gob.imss.mssice.envios.dto.AvanceDto;
import mx.gob.imss.mssice.envios.exception.IntentionalException;
import org.springframework.http.HttpStatus;

/**
 * Convierte lo que manda la pantalla en el avance que se guarda, con las reglas del formulario de la 4.13 (proyecto_avance):
 * los renglones sin nombre ni total se ignoran, las actividades sin nombre también, y los enlaces vacíos no se guardan.
 * Lo demás que no cumpla responde 400 AVANCE_INVALIDO con el renglón que falla.
 */
final class ValidadorAvance {

    static final String CODIGO = "AVANCE_INVALIDO";
    static final int MAX_FILAS = 300;
    static final int MAX_ACTIVIDADES = 20;
    static final int MAX_ENLACES = 20;
    static final int MAX_CONTEO = 100_000;
    static final int MAX_NOTA = 4000; // des_nota varchar(4000)

    private ValidadorAvance() {
    }

    record Resultado(Avance avance, String nota) {
    }

    static Resultado validar(AvanceDto dto) throws IntentionalException {
        if (dto == null) throw invalido("Falta el avance a guardar.");
        String titulo = texto(dto.desTitulo(), 200, "El título");
        String nota = texto(dto.desNota(), MAX_NOTA, "La nota").strip();

        AvanceDto.Ejecucion ej = dto.ejecucion() == null ? new AvanceDto.Ejecucion(true, null, null, List.of()) : dto.ejecucion();
        String modo = ej.cveModoTotal() == null || ej.cveModoTotal().isBlank() ? "promedio" : ej.cveModoTotal().strip().toLowerCase(Locale.ROOT);
        if (!Avance.MODOS_TOTAL.contains(modo)) throw invalido("El total de ejecución es «promedio» o «cp».");
        Integer ident = ej.numIdentificados() == null ? null : conteo(ej.numIdentificados(), "Los CP identificados");
        List<AvanceDto.Fila> filasDto = ej.filas() == null ? List.of() : ej.filas();
        if (filasDto.size() > MAX_FILAS) throw invalido("La tabla de ejecución admite hasta " + MAX_FILAS + " renglones.");
        List<Avance.Fila> filas = new ArrayList<>();
        int n = 0;
        for (AvanceDto.Fila f : filasDto) {
            n++;
            if (f == null) continue;
            String r = "Renglón " + n + " de la ejecución: ";
            String nombre = texto(f.nomFila(), 300, r + "el nombre").strip();
            int total = f.numTotal() == null ? 0 : conteo(f.numTotal(), r + "el total de CP");
            int exi = f.numExitosos() == null ? 0 : conteo(f.numExitosos(), r + "los exitosos");
            int fal = f.numFallidos() == null ? 0 : conteo(f.numFallidos(), r + "los fallidos");
            Integer pend = f.numPendientes() == null ? null : conteo(f.numPendientes(), r + "los pendientes");
            String obs = texto(f.desObservacion(), 1000, r + "las observaciones").strip();
            if (nombre.isEmpty() && total == 0) continue; // como la 4.13: el renglón vacío no se guarda
            if (nombre.isEmpty()) throw invalido(r + "escribe la HU, CU, módulo o funcionalidad.");
            filas.add(new Avance.Fila(nombre, total, exi, fal, pend, obs));
        }
        Avance.Ejecucion ejecucion = new Avance.Ejecucion(!Boolean.FALSE.equals(ej.indMostrar()), modo,
                ident == null || ident == 0 ? null : ident, List.copyOf(filas));

        AvanceDto.Resumen re = dto.resumen() == null ? new AvanceDto.Resumen(true, null, List.of()) : dto.resumen();
        String tituloResumen = texto(re.desTitulo(), 200, "El título del resumen").strip();
        List<AvanceDto.Actividad> actsDto = re.actividades() == null ? List.of() : re.actividades();
        if (actsDto.size() > MAX_ACTIVIDADES) throw invalido("El resumen admite hasta " + MAX_ACTIVIDADES + " actividades.");
        List<Avance.Actividad> acts = new ArrayList<>();
        n = 0;
        for (AvanceDto.Actividad a : actsDto) {
            n++;
            if (a == null) continue;
            String r = "Actividad " + n + ": ";
            String nombre = texto(a.nomActividad(), 300, r + "el nombre").strip();
            if (nombre.isEmpty()) continue;
            String fuente = a.cveFuente() == null || a.cveFuente().isBlank() ? "manual" : a.cveFuente().strip().toLowerCase(Locale.ROOT);
            if (!Avance.FUENTES.contains(fuente)) throw invalido(r + "el avance sale de «manual», «ejecucion» o «diseno».");
            double avance = a.porAvance() == null ? 0 : porcentaje(a.porAvance(), r + "el avance");
            double peso = a.numPeso() == null ? 0 : porcentaje(a.numPeso(), r + "el peso");
            acts.add(new Avance.Actividad(nombre, avance, peso, fuente));
        }
        Avance.Resumen resumen = new Avance.Resumen(!Boolean.FALSE.equals(re.indMostrar()), tituloResumen, List.copyOf(acts));

        AvanceDto.Enlaces en = dto.enlaces() == null ? new AvanceDto.Enlaces(false, List.of(), null) : dto.enlaces();
        List<AvanceDto.Enlace> enlDto = en.lista() == null ? List.of() : en.lista();
        if (enlDto.size() > MAX_ENLACES) throw invalido("Se admiten hasta " + MAX_ENLACES + " enlaces.");
        List<Avance.Enlace> lista = new ArrayList<>();
        n = 0;
        for (AvanceDto.Enlace e : enlDto) {
            n++;
            if (e == null) continue;
            String r = "Enlace " + n + ": ";
            String t = texto(e.desTexto(), 500, r + "el texto").strip();
            String url = texto(e.refUrl(), 1000, r + "la dirección").strip();
            if (t.isEmpty() && url.isEmpty()) continue;
            String u = url.toLowerCase(Locale.ROOT);
            // Solo http(s): una dirección «javascript:» en un correo es un riesgo aunque el correo no la haga enlace.
            if (!url.isEmpty() && !(u.startsWith("http://") || u.startsWith("https://")))
                throw invalido(r + "la dirección debe empezar con http:// o https://.");
            lista.add(new Avance.Enlace(t, url));
        }
        String recordatorio = texto(en.desRecordatorio(), 2000, "El recordatorio");
        Avance.Enlaces enlaces = new Avance.Enlaces(Boolean.TRUE.equals(en.indMostrar()), List.copyOf(lista), recordatorio);
        return new Resultado(new Avance(titulo.strip(), ejecucion, resumen, enlaces), nota);
    }

    private static String texto(String v, int max, String campo) throws IntentionalException {
        String s = v == null ? "" : v;
        if (s.length() > max) throw invalido(campo + " admite hasta " + max + " caracteres.");
        return s;
    }

    private static int conteo(BigDecimal v, String campo) throws IntentionalException {
        if (v.signum() < 0 || v.stripTrailingZeros().scale() > 0 || v.compareTo(BigDecimal.valueOf(MAX_CONTEO)) > 0)
            throw invalido(campo + " es un número entero de 0 a " + MAX_CONTEO + ".");
        return v.intValueExact();
    }

    private static double porcentaje(BigDecimal v, String campo) throws IntentionalException {
        if (v.signum() < 0 || v.compareTo(BigDecimal.valueOf(100)) > 0 || v.stripTrailingZeros().scale() > 2)
            throw invalido(campo + " va de 0 a 100, con dos decimales como máximo.");
        return v.doubleValue();
    }

    private static IntentionalException invalido(String mensaje) {
        return new IntentionalException(mensaje, HttpStatus.BAD_REQUEST, CODIGO);
    }
}
