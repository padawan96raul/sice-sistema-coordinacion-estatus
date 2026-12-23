package mx.gob.imss.mssice.proyectos.helpers;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import mx.gob.imss.mssice.proyectos.dto.ResponseServiceDto;
import mx.gob.imss.mssice.proyectos.exception.IntentionalException;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatusCode;

import static mx.gob.imss.mssice.proyectos.constants.ConstantsResponseService.HTTP_ERROR_CODE;
import static mx.gob.imss.mssice.proyectos.constants.ConstantsResponseService.HTTP_SUCCESS_CODE;

@Slf4j
@Component
@AllArgsConstructor
public class HelpersResponseService {

    public ResponseServiceDto buildExito(String message, Object respuesta) {
        ResponseServiceDto dto = new ResponseServiceDto();
        dto.setBusinessMessage(message);
        dto.setSuccess(true);
        dto.setCode(HTTP_SUCCESS_CODE);
        dto.setData(respuesta);
        return dto;
    }

    public ResponseServiceDto buildError(String message) {
        ResponseServiceDto dto = new ResponseServiceDto();
        dto.setBusinessMessage(message);
        dto.setSuccess(false);
        dto.setCode(HTTP_ERROR_CODE);
        dto.setErrorCode("INTERNAL_ERROR");
        dto.setData(null);
        return dto;
    }

    public ResponseServiceDto buildIntentionalException(IntentionalException ie) {
        ResponseServiceDto dto = new ResponseServiceDto();
        dto.setBusinessMessage(ie.getMessage());
        dto.setSuccess(false);
        dto.setCode(ie.getStatus().value());
        dto.setErrorCode(ie.getErrorCode());
        dto.setData(null);
        return dto;
    }

    public ResponseServiceDto buildError(HttpStatusCode status, String message, String errorCode) {
        if (!status.isError()) throw new IllegalArgumentException("El estado de error debe ser 4xx o 5xx.");
        return ResponseServiceDto.builder().businessMessage(message).data(null).success(false)
                .code(status.value()).errorCode(errorCode).build();
    }
}
