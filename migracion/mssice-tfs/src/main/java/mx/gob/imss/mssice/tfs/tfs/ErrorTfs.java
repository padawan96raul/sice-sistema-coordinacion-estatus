package mx.gob.imss.mssice.tfs.tfs;

import org.springframework.http.HttpStatus;

/** Falla al hablar con TFS, con el mensaje para la persona (los textos vienen de tfs.py y tfs_windows.py de la 4.13). */
public class ErrorTfs extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;

    public ErrorTfs(String mensaje, HttpStatus status, String errorCode) {
        super(mensaje);
        this.status = status;
        this.errorCode = errorCode;
    }

    /** La URL que escribio la persona no sirve: 400. */
    static ErrorTfs urlInvalida(String mensaje) {
        return new ErrorTfs(mensaje, HttpStatus.BAD_REQUEST, "URL_TFS_INVALIDA");
    }

    /** TFS respondio mal o no respondio: 502 (o 504 si tardo demasiado). */
    static ErrorTfs respuesta(String mensaje) {
        return new ErrorTfs(mensaje, HttpStatus.BAD_GATEWAY, "ERROR_TFS");
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
