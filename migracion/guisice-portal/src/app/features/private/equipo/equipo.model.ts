/**
 * Tablero del equipo tal como lo manda mssice-equipo (snake_case). La pantalla lo usa sin renombrar: son lecturas
 * que se pintan tal cual. Contrato: EquipoDtos y EvaluacionDto del micro.
 */

export const ALERTA = {
    POR_ENVIAR: 'por_enviar_sin_cambios',
    SIN_CAMBIOS: 'enviado_sin_cambios',
} as const;

export interface KpiEquipo {
    num_operativos: number;
    num_proyectos_activos: number;
    por_avance: number;
    num_hallazgos_abiertos: number;
    num_hallazgos_cerrados: number;
    por_hallazgos_cerrados: number;
    num_envios_semana: number;
    num_errores: number;
    num_alertas: number;
}

export interface OperativoEquipo {
    cve_cuenta: string;
    nom_cuenta: string;
    ref_correo: string | null;
    num_proyectos: number;
    num_activos: number;
    /** Nulo si no tiene proyectos activos. */
    por_avance: number | null;
    num_hallazgos_abiertos: number;
    stp_ultimo_envio: string | null;
    num_errores: number;
}

export interface ProyectoEquipo {
    id_proyecto: number;
    nom_proyecto: string;
    cve_cuenta: string;
    nom_cuenta: string;
    ind_activo: boolean;
    nom_sprint: string;
    /** hu, cp o tareas: de dónde sale el avance. */
    cve_fuente_avance: string;
    num_avance_hechas: number;
    num_avance_total: number;
    por_avance: number;
    num_hallazgos: number;
    num_hallazgos_abiertos: number;
    stp_ultimo_envio: string | null;
    ind_ultimo_sin_cambios: boolean;
    stp_proximo_envio: string | null;
    ind_sin_actualizar: boolean;
    cve_alerta: string | null;
}

export interface SprintEquipo {
    nom_sprint: string;
    num_proyectos: number;
    por_avance: number;
    num_hallazgos_abiertos: number;
    num_hallazgos_cerrados: number;
}

export interface AlertaEquipo {
    id_proyecto: number;
    nom_proyecto: string;
    cve_cuenta: string;
    nom_cuenta: string;
    stp_envio: string | null;
    des_asunto: string | null;
    stp_proximo_envio: string | null;
    fec_ultimo_envio: string | null;
}

/** Persona con proyectos activos cuya contraseña del Instituto no sirve: su TFS y su envío automático no salen. */
/** Estatus que no salió (29/12/2026): el último intento quedó en error o el programado de hoy no quedó registrado. */
export interface AlertaNoSalio {
    id_proyecto: number;
    nom_proyecto: string;
    cve_cuenta: string;
    nom_cuenta: string;
    cve_motivo: 'error' | 'sin_registro';
    stp_intento: string | null;
    ref_hora_envio: string | null;
    des_detalle: string | null;
}

export interface AlertaConexion {
    cve_cuenta: string;
    nom_cuenta: string;
    cve_estado: 'sin_capturar' | 'rechazada' | 'vencida';
    stp_desde: string | null;
    num_proyectos_activos: number;
}

export interface ResumenEquipo {
    kpi: KpiEquipo;
    operativos: OperativoEquipo[];
    proyectos: ProyectoEquipo[];
    sprints: SprintEquipo[];
    alertas: { sin_cambios: AlertaEquipo[]; por_enviar: AlertaEquipo[]; conexion: AlertaConexion[]; no_salieron: AlertaNoSalio[] };
    num_aviso_horas: number;
}

export interface Incidencia {
    num_item_tfs: number;
    des_titulo: string;
    nom_estado: string | null;
    nom_asignado: string | null;
    nom_severidad: string | null;
    nom_area: string | null;
    stp_creado: string | null;
    ref_url: string | null;
    id_proyecto: number;
    nom_proyecto: string;
    cve_cuenta: string;
    nom_cuenta: string;
}

export interface FiltrosIncidencia {
    severidades: string[];
    estados: string[];
    asignados: string[];
}

export interface FiltroIncidencias {
    cveCuenta?: string;
    idProyecto?: number;
    severidad?: string;
    estado?: string;
    asignado?: string;
}

export interface Semana {
    fec_semana: string;
    por_avance_cp: number | null;
    num_cp_identificados: number | null;
    num_cp_disenados: number | null;
    num_hallazgos_abiertos: number | null;
    num_hallazgos_total: number | null;
}

export type Opinion = 'util' | 'mejorar' | 'descartar';

export interface Evaluacion {
    id_evaluacion: number;
    cve_pantalla: string;
    cve_opinion: string;
    des_opinion: string;
    des_comentario: string | null;
    cve_cuenta: string;
    nom_cuenta: string;
    stp_alta: string;
}

/** Vista previa del resumen al jefe (GET /equipo/resumen-jefe, solo jefe). La configuración vive en sicep_parametro (resumen_*). */
export interface VistaResumenJefe {
    des_asunto: string;
    ref_para: string[];
    des_html: string;
    num_proyectos_activos: number;
    ind_smtp_habilitado: boolean;
    ind_programador_habilitado: boolean;
    ind_resumen_activo: boolean;
    nom_dias: string[];
    /** Los mismos días como número, 0 = lunes. */
    num_dias: number[];
    ref_hora: string;
    ref_ultimo: string | null;
    /** resumen_para guardado; null = el primer jefe vigente con correo. */
    ref_para_configurado: string | null;
    avisos: string[];
}

/** Cuerpo de PUT /equipo/resumen-jefe/configuracion. */
export interface ConfiguracionResumenJefe {
    ind_activo: boolean;
    num_dias: number[];
    ref_hora: string;
    ref_para: string | null;
}

