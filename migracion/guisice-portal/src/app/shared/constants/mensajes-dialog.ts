import { ModalDialogModel, TIPO_MODAL } from "../components/modal-dialog/modal-dialog.model";

export const MODAL_DIALOG_ERROR_LOGIN = new ModalDialogModel({
    tipoModal: TIPO_MODAL.INFORMATIVO,
    titulo: 'Atención',
    mensajeModel: {
        mensaje: 'No fue posible iniciar sesión. Verifica tu usuario y contraseña de red.'
    }
});

export const MODAL_DIALOG_SESION_EXPIRADA = new ModalDialogModel({
    tipoModal: TIPO_MODAL.INFORMATIVO,
    titulo: 'Su sesión ha expirado',
    mensajeModel: {
        mensaje: 'Por razones de seguridad, su sesión expiró.'
    }
});

export const MODAL_DIALOG_CERRAR_SESION = new ModalDialogModel({
    tipoModal: TIPO_MODAL.CONFIRMACION,
    titulo: 'Su sesión va a terminar',
    mensajeModel: {
        subtitulo: 'La pantalla volverá al inicio',
        mensaje: '¿Está seguro de cerrar su sesión?'
    }
});



