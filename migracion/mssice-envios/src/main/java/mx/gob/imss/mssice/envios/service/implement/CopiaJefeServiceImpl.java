package mx.gob.imss.mssice.envios.service.implement;

import static mx.gob.imss.mssice.envios.constants.ConstantsResponseService.MSG_ERROR_CONSULTA;
import static mx.gob.imss.mssice.envios.constants.ConstantsResponseService.MSG_ERROR_REGISTRO;
import static mx.gob.imss.mssice.envios.constants.ConstantsResponseService.MSG_EXITO_CONSULTA;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.envios.config.EnvioPropiedades;
import mx.gob.imss.mssice.envios.correo.Direccion;
import mx.gob.imss.mssice.envios.dto.CopiaJefeDto;
import mx.gob.imss.mssice.envios.dto.ResponseServiceDto;
import mx.gob.imss.mssice.envios.exception.IntentionalException;
import mx.gob.imss.mssice.envios.helpers.HelpersResponseService;
import mx.gob.imss.mssice.envios.repository.CorreoRepository;
import mx.gob.imss.mssice.envios.service.CopiaJefeService;
import mx.gob.imss.mssice.envios.util.TokenUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

/** Configuración de la copia al jefe (sección «Correo de mi jefe de área» de la 4.13), en sicep_parametro. Ver {@link CopiaJefe}. */
@Slf4j
@Service
public class CopiaJefeServiceImpl implements CopiaJefeService {

    static final String MSG_GUARDADA = "Se guardó la copia al jefe de área.";

    private final CorreoRepository repositorio;
    private final HelpersResponseService helpers;
    private final EnvioPropiedades propiedades;
    private final Clock reloj;

    @Autowired
    public CopiaJefeServiceImpl(CorreoRepository repositorio, HelpersResponseService helpers, EnvioPropiedades propiedades) {
        this(repositorio, helpers, propiedades, Clock.systemUTC());
    }

    CopiaJefeServiceImpl(CorreoRepository repositorio, HelpersResponseService helpers, EnvioPropiedades propiedades, Clock reloj) {
        this.repositorio = repositorio;
        this.helpers = helpers;
        this.propiedades = propiedades;
        this.reloj = reloj;
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseServiceDto consultar() {
        try {
            return helpers.buildExito(MSG_EXITO_CONSULTA, vista());
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return helpers.buildError(MSG_ERROR_CONSULTA);
        }
    }

    @Override
    @Transactional
    public ResponseServiceDto guardar(CopiaJefeDto solicitud) {
        try {
            if (solicitud == null || solicitud.indActiva() == null)
                throw new IntentionalException("Falta indicar si la copia al jefe va encendida (ind_activa).", HttpStatus.BAD_REQUEST,
                        "COPIA_INVALIDA");
            String para = CopiaJefe.normalizar(solicitud.refPara());
            String usuario = TokenUtil.obtenerUsuarioDelToken();
            Instant ahora = reloj.instant();
            repositorio.guardarParametro(CopiaJefe.ACTIVA, solicitud.indActiva() ? "1" : "0", usuario, ahora);
            repositorio.guardarParametro(CopiaJefe.PARA, para, usuario, ahora);
            return helpers.buildExito(MSG_GUARDADA, vista());
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            // Sin esto quedaría guardado a medias el primer parámetro.
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpers.buildError(MSG_ERROR_REGISTRO);
        }
    }

    private CopiaJefeDto vista() {
        CopiaJefe.Config cfg = CopiaJefe.leer(repositorio);
        List<Direccion> destinos = CopiaJefe.destinatarios(repositorio, cfg);
        List<String> avisos = new ArrayList<>();
        if (destinos.isEmpty())
            avisos.add(cfg.para() == null
                    ? "Ningún jefe tiene correo en su cuenta: captúralo en Cuentas o escribe aquí a quién va la copia."
                    : "No hay correos válidos en la lista.");
        Set<String> permitidos = propiedades.dominios();
        List<String> fuera = destinos.stream().filter(d -> !permitidos.contains(d.dominio())).map(Direccion::correo).toList();
        if (!fuera.isEmpty())
            avisos.add("Fuera de los dominios permitidos en este ambiente (" + String.join(", ", permitidos.stream().sorted().toList())
                    + "): " + String.join(", ", fuera) + ". Con la copia encendida, el envío se detiene.");
        if (!cfg.activa()) avisos.add("La copia está apagada: los correos de estatus salen sin el jefe en CC.");
        return new CopiaJefeDto(cfg.activa(), cfg.para(), destinos.stream().map(Direccion::texto).toList(), List.copyOf(avisos));
    }
}
