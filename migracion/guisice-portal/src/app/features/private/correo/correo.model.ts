/**
 * Correo de estatus y su historial tal como los manda mssice-envios (snake_case) y como los usa la pantalla.
 * Contrato: CorreoDto y EnvioDto del micro.
 */

export interface CorreoApi {
    id_proyecto: number;
    nom_proyecto: string;
    des_asunto: string;
    ref_para: string[];
    ref_cc: string[];
    des_html: string;
    des_texto: string;
    ind_sin_cambios: boolean;
    ind_smtp_habilitado: boolean;
    des_avisos: string[] | null;
}

export interface VistaCorreo {
    idProyecto: number;
    nombreProyecto: string;
    asunto: string;
    para: string[];
    cc: string[];
    html: string;
    texto: string;
    isSinCambios: boolean;
    isSmtpHabilitado: boolean;
    avisos: string[];
}

export interface EnvioApi {
    id_envio: number;
    id_proyecto: number | null;
    nom_proyecto: string | null;
    cve_disparo_envio: string | null;
    des_disparo_envio: string | null;
    cve_estado_envio: string | null;
    des_estado_envio: string | null;
    ref_destinatarios: string | null;
    des_asunto: string | null;
    des_detalle: string | null;
    ind_sin_cambios: boolean | null;
    stp_envio: string;
    cve_usuario: string | null;
}

/** Estados de sicec_estado_envio; cualquier otro se pinta como texto. */
export type EstadoEnvio = 'enviado' | 'borrador' | 'error' | string;

export interface Envio {
    idEnvio: number;
    nombreProyecto: string;
    disparo: string;
    cveEstado: EstadoEnvio;
    estado: string;
    destinatarios: string;
    asunto: string;
    detalle: string | null;
    isSinCambios: boolean;
    fecha: string;
    usuario: string;
}

export const aVistaCorreo = (c: CorreoApi): VistaCorreo => ({
    idProyecto: c.id_proyecto,
    nombreProyecto: c.nom_proyecto,
    asunto: c.des_asunto,
    para: c.ref_para ?? [],
    cc: c.ref_cc ?? [],
    html: c.des_html,
    texto: c.des_texto,
    isSinCambios: !!c.ind_sin_cambios,
    isSmtpHabilitado: !!c.ind_smtp_habilitado,
    avisos: c.des_avisos ?? [],
});

export const aEnvio = (e: EnvioApi): Envio => ({
    idEnvio: e.id_envio,
    nombreProyecto: e.nom_proyecto ?? '',
    disparo: e.des_disparo_envio ?? e.cve_disparo_envio ?? '',
    cveEstado: e.cve_estado_envio ?? '',
    estado: e.des_estado_envio ?? e.cve_estado_envio ?? '',
    destinatarios: e.ref_destinatarios ?? '',
    asunto: e.des_asunto ?? '',
    detalle: e.des_detalle,
    isSinCambios: !!e.ind_sin_cambios,
    fecha: e.stp_envio,
    usuario: e.cve_usuario ?? '',
});
