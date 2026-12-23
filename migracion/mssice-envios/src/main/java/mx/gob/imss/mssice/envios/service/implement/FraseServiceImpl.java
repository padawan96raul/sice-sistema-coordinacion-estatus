package mx.gob.imss.mssice.envios.service.implement;

import static mx.gob.imss.mssice.envios.constants.ConstantsResponseService.MSG_ERROR_CONSULTA;
import static mx.gob.imss.mssice.envios.constants.ConstantsResponseService.MSG_ERROR_REGISTRO;
import static mx.gob.imss.mssice.envios.constants.ConstantsResponseService.MSG_EXITO_CONSULTA;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.envios.dto.FrasesDto;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;
import mx.gob.imss.mssice.envios.exception.IntentionalException;
import mx.gob.imss.mssice.envios.helpers.HelpersResponseService;
import mx.gob.imss.mssice.envios.repository.CorreoRepository;
import mx.gob.imss.mssice.envios.security.CodigoRol;
import mx.gob.imss.mssice.envios.service.FraseService;
import mx.gob.imss.mssice.envios.util.TokenUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * frases_vista de la 4.13. En la 4.13 cada PC tenía las suyas; aquí sicet_frase es una sola lista para el equipo y la administra el
 * jefe (decisión del 21/12/2026). Guardar un tipo da de baja sus frases e inserta las nuevas, solo si cambiaron.
 */
@Slf4j
@Service
public class FraseServiceImpl implements FraseService {

    static final int MAX_FRASES = 100;
    static final int MAX_LARGO = 1000;
    static final String CODIGO = "FRASES_INVALIDAS";
    static final String MSG_GUARDADAS = "Frases guardadas.";
    private static final Map<String, String> NOMBRES = Map.of(FrasesSugeridas.TAREA, "Tareas", FrasesSugeridas.OBSERVACION,
            "Observaciones", FrasesSugeridas.NOTA, "Nota");

    private final CorreoRepository repositorio;
    private final HelpersResponseService helpers;
    private final Clock reloj;

    @Autowired
    public FraseServiceImpl(CorreoRepository repositorio, HelpersResponseService helpers) {
        this(repositorio, helpers, Clock.systemUTC());
    }

    FraseServiceImpl(CorreoRepository repositorio, HelpersResponseService helpers, Clock reloj) {
        this.repositorio = repositorio;
        this.helpers = helpers;
        this.reloj = reloj;
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto consultar() {
        try {
            return helpers.buildExito(MSG_EXITO_CONSULTA, dto(FrasesSugeridas.vigentes(repositorio)));
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_CONSULTA);
        }
    }

    @Override
    @Transactional
    public ResponseServiceDto guardar(FrasesDto solicitud) {
        try {
            if (solicitud == null) throw invalido("Faltan las frases a guardar.");
            Map<String, List<String>> nuevas = new java.util.LinkedHashMap<>();
            nuevas.put(FrasesSugeridas.TAREA, limpiar(FrasesSugeridas.TAREA, solicitud.tarea()));
            nuevas.put(FrasesSugeridas.OBSERVACION, limpiar(FrasesSugeridas.OBSERVACION, solicitud.observacion()));
            nuevas.put(FrasesSugeridas.NOTA, limpiar(FrasesSugeridas.NOTA, solicitud.nota()));

            String usuario = TokenUtil.obtenerUsuarioDelToken();
            Instant ahora = reloj.instant();
            repositorio.bloquearFrases();
            // La primera vez se guardan los tres tipos: en cuanto sicet_frase tiene filas dejan de usarse las de la 4.13, y un tipo
            // que no vino se quedaría vacío.
            boolean primeraVez = !repositorio.hayFrasesGuardadas();
            Map<String, List<String>> actuales = FrasesSugeridas.guardadas(repositorio);
            for (String tipo : FrasesSugeridas.TIPOS) {
                List<String> lista = nuevas.get(tipo);
                if (lista == null) {
                    if (!primeraVez) continue;
                    lista = FrasesSugeridas.PREDETERMINADAS.get(tipo);
                } else if (!primeraVez && lista.equals(actuales.get(tipo))) {
                    continue; // igual que lo guardado: no se da de baja ni se vuelve a insertar
                }
                repositorio.darDeBajaFrases(tipo, ahora, usuario);
                for (int i = 0; i < lista.size(); i++) {
                    if (repositorio.insertarFrase(tipo, i, lista.get(i), usuario, ahora) != 1)
                        throw new IllegalStateException("Falta el tipo de frase " + tipo + " en sicec_tipo_frase");
                }
            }
            return helpers.buildExito(MSG_GUARDADAS, dto(FrasesSugeridas.vigentes(repositorio)));
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_REGISTRO);
        }
    }

    /** Como la 4.13: sin espacios a los lados y sin renglones vacíos. Además, sin repetidas y con topes. Nula = no tocar. */
    static List<String> limpiar(String tipo, List<String> frases) throws IntentionalException {
        if (frases == null) return null;
        Set<String> salida = new LinkedHashSet<>();
        int n = 0;
        for (String f : frases) {
            n++;
            String t = f == null ? "" : f.strip();
            if (t.isEmpty()) continue;
            if (t.length() > MAX_LARGO) throw invalido(NOMBRES.get(tipo) + ", frase " + n + ": admite hasta " + MAX_LARGO + " caracteres.");
            salida.add(t);
        }
        if (salida.size() > MAX_FRASES) throw invalido(NOMBRES.get(tipo) + ": admite hasta " + MAX_FRASES + " frases.");
        return List.copyOf(new ArrayList<>(salida));
    }

    private static FrasesDto dto(FrasesSugeridas.Vigentes v) {
        boolean jefe = TokenUtil.obtenerRoles().contains(CodigoRol.JEFE);
        return new FrasesDto(v.de(FrasesSugeridas.TAREA), v.de(FrasesSugeridas.OBSERVACION), v.de(FrasesSugeridas.NOTA), jefe,
                v.predeterminadas());
    }

    private static IntentionalException invalido(String mensaje) {
        return new IntentionalException(mensaje, HttpStatus.BAD_REQUEST, CODIGO);
    }
}
