/** Estado de «Mi conexión» tal como lo manda mssice-cuentas (`GET /v1/mi-conexion`). Nunca trae la contraseña. */
export interface ConexionApi {
    ref_usuario: string;
    ind_capturada: boolean;
    stp_actualizada: string | null;
    num_dias: number | null;
    ind_vencida: boolean;
    stp_rechazo_tfs: string | null;
    stp_rechazo_correo: string | null;
    /** Hay que pedirla: sin capturar, rechazada por TFS o el correo, o de hace 30 días o más. */
    ind_pedir: boolean;
    des_motivo: string | null;
}

/** errorCode con que mssice-tfs y mssice-envios avisan que TFS o el correo rechazaron la contraseña. */
export const CONTRASENA_RECHAZADA = 'CONTRASENA_INSTITUCIONAL_RECHAZADA';
