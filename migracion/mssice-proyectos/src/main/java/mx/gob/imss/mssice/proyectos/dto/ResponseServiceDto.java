package mx.gob.imss.mssice.proyectos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResponseServiceDto {

    private String businessMessage;
    private Object data;
    private boolean success;
    private int code;

    /** Identificador estable para el cliente; code conserva el estado HTTP. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String errorCode;

}
