package mx.gob.imss.mssice.proyectos.exception;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.proyectos.helpers.HelpersResponseService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Frontera MVC: cubre errores anteriores al service y excepciones no traducidas por él. */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    private final HelpersResponseService helpers;

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                              HttpStatusCode status, WebRequest request) {
        if (request instanceof ServletWebRequest servlet) {
            HttpServletResponse response = servlet.getResponse();
            if (response != null && response.isCommitted()) return null;
        }
        // No se devuelven rejectedValue, SQL, stack trace ni mensajes internos de Spring.
        return new ResponseEntity<>(helpers.buildError(status, mensaje(status.value()), codigo(status.value())), headers, status);
    }

    @ExceptionHandler(IntentionalException.class)
    public ResponseEntity<Object> negocio(IntentionalException ex) {
        return ResponseEntity.status(ex.getStatus()).body(helpers.buildIntentionalException(ex));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Object> denegado(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(helpers.buildError(HttpStatus.FORBIDDEN, mensaje(403), codigo(403)));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Object> autenticacion(AuthenticationException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(helpers.buildError(HttpStatus.UNAUTHORIZED, mensaje(401), codigo(401)));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> inesperado(Exception ex) {
        log.error("Error no controlado en la API", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(helpers.buildError(mensaje(500)));
    }

    private static String codigo(int status) {
        return switch (status) {
            case 400, 422 -> "INVALID_REQUEST";
            case 401 -> "UNAUTHENTICATED";
            case 403 -> "ACCESS_DENIED";
            case 404 -> "RESOURCE_NOT_FOUND";
            case 405 -> "METHOD_NOT_ALLOWED";
            case 406 -> "NOT_ACCEPTABLE";
            case 409 -> "CONFLICT";
            case 415 -> "UNSUPPORTED_MEDIA_TYPE";
            case 429 -> "TOO_MANY_REQUESTS";
            default -> status >= 500 ? "INTERNAL_ERROR" : "HTTP_ERROR";
        };
    }

    private static String mensaje(int status) {
        return switch (status) {
            case 400, 422 -> "La solicitud contiene datos inválidos o incompletos.";
            case 401 -> "Se requiere una sesión válida para continuar.";
            case 403 -> "No tienes permiso para realizar esta acción.";
            case 404 -> "No se encontró el recurso solicitado.";
            case 405 -> "El método no está permitido para este recurso.";
            case 406 -> "El formato de respuesta solicitado no está disponible.";
            case 409 -> "La operación entra en conflicto con el estado actual del recurso.";
            case 415 -> "El formato de la solicitud no está soportado.";
            case 429 -> "Se recibieron demasiadas solicitudes. Intenta más tarde.";
            default -> status >= 500 ? "No fue posible completar la operación. Intenta más tarde." : "No fue posible procesar la solicitud.";
        };
    }
}
