package mx.gob.imss.mssice.tfs.service.implement;

import static mx.gob.imss.mssice.tfs.constants.ConstantsResponseService.MSG_ERROR_ACTUALIZACION;
import static mx.gob.imss.mssice.tfs.constants.ConstantsResponseService.MSG_ERROR_CONSULTA;
import static mx.gob.imss.mssice.tfs.constants.ConstantsResponseService.MSG_EXITO_CONSULTA;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.tfs.config.TfsPropiedades;
import mx.gob.imss.mssice.tfs.dto.ResponseServiceDto;
import mx.gob.imss.mssice.tfs.dto.SincronizacionTfsDto;
import mx.gob.imss.mssice.tfs.dto.SolicitudSincronizacionTfsDto;
import mx.gob.imss.mssice.tfs.exception.IntentionalException;
import mx.gob.imss.mssice.tfs.helpers.HelpersResponseService;
import mx.gob.imss.mssice.tfs.repository.ProyectoTfsRepository;
import mx.gob.imss.mssice.tfs.service.SincronizacionTfsService;
import mx.gob.imss.mssice.tfs.util.TokenUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

@Slf4j
@Service
public class SincronizacionTfsServiceImpl implements SincronizacionTfsService {

    static final String PARAMETRO = "tfs_sync_minutos";
    /** Sin fila o con un valor que no es número: el periodo que proponía la pantalla de configuración de la 4.13. */
    public static final int MINUTOS_POR_OMISION = 60;
    /** Un día. Más largo dejaría a la persona con datos viejos sin saberlo. */
    public static final int MINUTOS_MAXIMO = 1440;

    private final ProyectoTfsRepository repo;
    private final HelpersResponseService helpers;
    private final TfsPropiedades propiedades;
    private final boolean programador;

    public SincronizacionTfsServiceImpl(ProyectoTfsRepository repo, HelpersResponseService helpers, TfsPropiedades propiedades,
                                        @Value("${app.programador.habilitado}") boolean programador) {
        this.repo = repo;
        this.helpers = helpers;
        this.propiedades = propiedades;
        this.programador = programador;
    }

    /** Valor de tfs_sync_minutos: sin fila, vacío o no numérico, 60; negativo, 0 (apagado). Lo usa también ProgramadorTfs. */
    public static int interpretarMinutos(Optional<String> valor) {
        if (valor == null || valor.isEmpty() || valor.get() == null || valor.get().isBlank()) return MINUTOS_POR_OMISION;
        try {
            return Math.max(0, Integer.parseInt(valor.get().trim()));
        } catch (NumberFormatException e) {
            return MINUTOS_POR_OMISION;
        }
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
    public ResponseServiceDto guardar(SolicitudSincronizacionTfsDto solicitud) {
        try {
            String usuario = TokenUtil.obtenerUsuarioDelToken();
            Integer minutos = entero(solicitud == null ? null : solicitud.getNumMinutos());
            if (minutos == null || minutos < 0 || minutos > MINUTOS_MAXIMO) {
                throw new IntentionalException("Los minutos deben ser un número entero de 0 a " + MINUTOS_MAXIMO
                        + ". Con 0 solo se sincroniza antes de cada envío.", HttpStatus.BAD_REQUEST, "MINUTOS_INVALIDOS");
            }
            repo.guardarParametro(PARAMETRO, String.valueOf(minutos), usuario, Instant.now());
            String msg = minutos == 0 ? "Guardado. La sincronización periódica queda apagada; se sigue sincronizando antes de cada envío."
                    : "Guardado. Los proyectos se sincronizan con TFS cada " + minutos + " minutos.";
            return helpers.buildExito(msg, vista());
        } catch (IntentionalException ie) {
            return helpers.buildIntentionalException(ie);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return helpers.buildError(MSG_ERROR_ACTUALIZACION);
        }
    }

    /** El número si es entero (2.0 vale como 2); nulo si falta, trae decimales o no cabe. */
    static Integer entero(BigDecimal n) {
        if (n == null) return null;
        try {
            return n.stripTrailingZeros().scale() > 0 ? null : n.intValueExact();
        } catch (ArithmeticException e) {
            return null;
        }
    }

    private SincronizacionTfsDto vista() {
        Optional<String> valor = repo.minutosSincronizacion();
        return SincronizacionTfsDto.builder()
                .numMinutos(interpretarMinutos(valor))
                .indConfigurado(valor.isPresent() && valor.get() != null && !valor.get().isBlank())
                .indProgramador(programador)
                .indTfsHabilitado(propiedades.habilitado())
                .numMinutosOmision(MINUTOS_POR_OMISION)
                .numMinutosMaximo(MINUTOS_MAXIMO)
                .build();
    }
}
