export class ModalDialogModel {
    tipoModal?: TIPO_MODAL;
    titulo?: string;
    mensajeModel?: MensajeModel;
    textoAceptar?: string = 'Aceptar';
    imgSrc?: string = '';
    funcionConfirmar?: Function = () => { };
    funcionRechazar?: Function = () => { };
    funcionDescartar?: Function = () => { };
    isAlerta?: boolean = false;

    constructor(init?: Partial<ModalDialogModel>) {
        Object.assign(this, init);
    }
}

class MensajeModel{
    subtitulo?: string;
    mensaje?: string;
}

export enum TIPO_MODAL{
    INFORMATIVO,
    CONFIRMACION,
    TOOLTIP
}

