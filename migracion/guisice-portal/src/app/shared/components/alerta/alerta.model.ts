export enum TIPO_ALERTA{
    ERROR = 'alert-danger',
    EXITO = 'alert-success',
    PRECAUCION = 'alert-warning',
    SUGERENCIA = 'alert-info'
}

export const TITULO_ALERTA: Record<TIPO_ALERTA, string> = {
   [TIPO_ALERTA.ERROR] : '¡Error!',
   [TIPO_ALERTA.EXITO] : '¡Exito!',
   [TIPO_ALERTA.PRECAUCION] : '¡Precaución!',
   [TIPO_ALERTA.SUGERENCIA] : '¡Sugerencia!',
}

export class AlertaModel{
    tipoAlerta?: TIPO_ALERTA;
    mensaje?: string;

    constructor(init?: Partial<AlertaModel>){
        Object.assign(this, init);
    }
}