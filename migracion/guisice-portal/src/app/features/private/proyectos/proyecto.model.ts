/**
 * Proyectos de SICE tal como los manda mssice-proyectos (snake_case) y como los usa la pantalla.
 * Contrato: ProyectoDto, DestinatarioDto y ProyectoSolicitudDto del micro.
 */

export type TipoDestinatario = 'para' | 'cc';

export interface Destinatario {
    tipo: TipoDestinatario;
    nombre: string | null;
    correo: string;
}

export interface Proyecto {
    idProyecto: number;
    nombre: string;
    cveCuenta: string;
    nombreCuenta: string;
    nombreDestinatario: string | null;
    asunto: string | null;
    cveSaludo: string;
    intro: string | null;
    cierre: string | null;
    horaEnvio: string;
    isPausado: boolean;
    cveAgrupacionCaso: string;
    numDestinatarios: number;
    /** Días del envío semanal, claves 0 (lunes) a 6 (domingo). */
    diasEnvio: string[];
    /** Solo en el detalle; el listado no los trae. */
    destinatarios: Destinatario[];
    /** Integrantes del equipo en copia; solo en el detalle. */
    integrantes: Integrante[];
}

export interface Integrante {
    nombre: string | null;
    correo: string;
}

export interface IntegranteApi {
    nom_integrante: string | null;
    ref_correo: string;
}

/** Lo que se captura en el formulario. */
export interface SolicitudProyecto {
    nombre: string;
    nombreDestinatario: string | null;
    asunto: string | null;
    cveSaludo: string;
    intro: string | null;
    cierre: string | null;
    horaEnvio: string;
    cveAgrupacionCaso: string;
    diasEnvio: string[];
    destinatarios: Destinatario[];
    integrantes: Integrante[];
}

export interface DestinatarioApi {
    cve_tipo_destinatario: string;
    nom_destinatario: string | null;
    ref_correo: string;
}

export interface ProyectoApi {
    id_proyecto: number;
    nom_proyecto: string;
    cve_cuenta: string;
    nom_cuenta: string;
    nom_destinatario?: string | null;
    des_asunto?: string | null;
    cve_saludo: string;
    des_intro?: string | null;
    des_cierre?: string | null;
    ref_hora_envio: string;
    ind_pausado: boolean;
    cve_agrupacion_caso: string;
    num_destinatarios: number;
    dias_envio?: string[];
    destinatarios?: DestinatarioApi[];
    integrantes?: IntegranteApi[];
}

/** sicec_dia_semana: 0 = lunes, como la 4.13. */
export const DIAS_SEMANA = [
    { cve: '0', nombre: 'Lunes', corto: 'Lun' },
    { cve: '1', nombre: 'Martes', corto: 'Mar' },
    { cve: '2', nombre: 'Miércoles', corto: 'Mié' },
    { cve: '3', nombre: 'Jueves', corto: 'Jue' },
    { cve: '4', nombre: 'Viernes', corto: 'Vie' },
    { cve: '5', nombre: 'Sábado', corto: 'Sáb' },
    { cve: '6', nombre: 'Domingo', corto: 'Dom' },
] as const;

/** «Lun, Jue» para la tabla; «Sin día» si no tiene (no sale solo). */
export function diasLegibles(claves: string[]): string {
    const nombres = DIAS_SEMANA.filter(d => claves.includes(d.cve)).map(d => d.corto);
    return nombres.length ? nombres.join(', ') : 'Sin día';
}

export function aIntegrante(api: IntegranteApi): Integrante {
    return { nombre: api.nom_integrante, correo: api.ref_correo };
}

/** Opciones de los catalogos fijos (sicec_saludo, sicec_agrupacion_caso). Las claves son texto. */
export const SALUDOS = [
    { cve: 'auto', nombre: 'Automático según la hora' },
    { cve: 'buenos_dias', nombre: 'Buenos días' },
    { cve: 'buenas_tardes', nombre: 'Buenas tardes' },
    { cve: 'buenas_noches', nombre: 'Buenas noches' },
] as const;

export const AGRUPACIONES = [
    { cve: 'area', nombre: 'Por área' },
    { cve: 'tag', nombre: 'Por etiqueta' },
    { cve: 'titulo', nombre: 'Por título' },
] as const;

export function aDestinatario(api: DestinatarioApi): Destinatario {
    return { tipo: api.cve_tipo_destinatario === 'cc' ? 'cc' : 'para', nombre: api.nom_destinatario, correo: api.ref_correo };
}

export function aProyecto(api: ProyectoApi): Proyecto {
    return {
        idProyecto: api.id_proyecto,
        nombre: api.nom_proyecto,
        cveCuenta: api.cve_cuenta,
        nombreCuenta: api.nom_cuenta,
        nombreDestinatario: api.nom_destinatario ?? null,
        asunto: api.des_asunto ?? null,
        cveSaludo: api.cve_saludo,
        intro: api.des_intro ?? null,
        cierre: api.des_cierre ?? null,
        horaEnvio: api.ref_hora_envio,
        isPausado: api.ind_pausado,
        cveAgrupacionCaso: api.cve_agrupacion_caso,
        numDestinatarios: api.num_destinatarios,
        diasEnvio: api.dias_envio ?? [],
        destinatarios: (api.destinatarios ?? []).map(aDestinatario),
        integrantes: (api.integrantes ?? []).map(aIntegrante),
    };
}

/** Del formulario al cuerpo que espera el micro. Los vacios viajan como null. */
export function aSolicitudApi(s: SolicitudProyecto): Record<string, unknown> {
    const texto = (v: string | null) => (v && v.trim() ? v.trim() : null);
    return {
        nom_proyecto: s.nombre.trim(),
        nom_destinatario: texto(s.nombreDestinatario),
        des_asunto: texto(s.asunto),
        cve_saludo: s.cveSaludo,
        des_intro: texto(s.intro),
        des_cierre: texto(s.cierre),
        ref_hora_envio: s.horaEnvio,
        cve_agrupacion_caso: s.cveAgrupacionCaso,
        dias_envio: s.diasEnvio,
        destinatarios: s.destinatarios.map(d => ({ cve_tipo_destinatario: d.tipo, nom_destinatario: texto(d.nombre), ref_correo: d.correo.trim() })),
        integrantes: s.integrantes.map(i => ({ nom_integrante: texto(i.nombre), ref_correo: i.correo })),
    };
}
