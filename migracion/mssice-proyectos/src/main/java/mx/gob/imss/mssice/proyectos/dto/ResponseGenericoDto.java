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
public class ResponseGenericoDto<T> {
    private String businessMessage;
    private T data;
    private boolean success;
    private int code;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String errorCode;
}
