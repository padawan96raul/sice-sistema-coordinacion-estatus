package mx.gob.imss.mssice.proyectos.exception;

import org.springframework.http.HttpStatus;

import java.io.Serial;

public class IntentionalException extends Exception {

	@Serial
	private static final long serialVersionUID = 3088432090693089273L;

	private final HttpStatus status;
	private final String errorCode;

	public IntentionalException(String message, HttpStatus status) {
		this(message, null, status, "BUSINESS_RULE_VIOLATION");
	}

	public IntentionalException(String message, Throwable cause, HttpStatus status) {
		this(message, cause, status, "BUSINESS_RULE_VIOLATION");
	}

	public IntentionalException(String message, HttpStatus status, String errorCode) {
		this(message, null, status, errorCode);
	}

	public IntentionalException(String message, Throwable cause, HttpStatus status, String errorCode) {
		super(message, cause);
		if (status == null || !status.isError()) throw new IllegalArgumentException("El estado debe ser 4xx o 5xx.");
		if (errorCode == null || !errorCode.matches("[A-Z][A-Z0-9_]*")) throw new IllegalArgumentException("El código de error no es válido.");
		this.status = status;
		this.errorCode = errorCode;
	}

	public String getErrorCode() { return errorCode; }

	public HttpStatus getStatus() {
		return status;
	}

	public static IntentionalException badRequest(String message) {
		return new IntentionalException(message, HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
	}

	public static IntentionalException notFound(String message) {
		return new IntentionalException(message, HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
	}

	public static IntentionalException forbidden(String message) {
		return new IntentionalException(message, HttpStatus.FORBIDDEN, "ACCESS_DENIED");
	}

	public static IntentionalException conflict(String message) {
		return new IntentionalException(message, HttpStatus.CONFLICT, "CONFLICT");
	}

}
