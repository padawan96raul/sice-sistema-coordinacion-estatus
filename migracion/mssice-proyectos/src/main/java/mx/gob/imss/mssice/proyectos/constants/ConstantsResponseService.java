package mx.gob.imss.mssice.proyectos.constants;

import org.springframework.http.HttpStatus;

public final class ConstantsResponseService {

    // Constantes de respuesta
    public static final String MSG_EXITO_CONSULTA = "Consulta exitosa.";
    public static final String MSG_ERROR_CONSULTA = "Ocurrió un error en la consulta.";

    public static final String MSG_EXITO_REGISTRO = "La información se guardó correctamente.";
    public static final String MSG_ERROR_REGISTRO = "Ocurrió un error en el registro.";

    public static final String MSG_EXITO_ACTUALIZACION = "Actualización exitosa.";
    public static final String MSG_ERROR_ACTUALIZACION = "Ocurrió un error en la actualización.";

    public static final String MSG_EXITO_ELIMINACION = "Eliminación exitosa.";
    public static final String MSG_ERROR_ELIMINACION = "Ocurrió un error en la eliminación.";

    // Constantes HTTP STATUS
    public static final int HTTP_SUCCESS_CODE = HttpStatus.OK.value();
    public static final int HTTP_ERROR_CODE = HttpStatus.INTERNAL_SERVER_ERROR.value();

    private ConstantsResponseService() {
    }
}
