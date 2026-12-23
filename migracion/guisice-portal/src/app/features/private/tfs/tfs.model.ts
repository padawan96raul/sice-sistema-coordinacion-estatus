/**
 * Datos de TFS de un proyecto tal como los manda mssice-tfs (snake_case) y como los usa la pantalla.
 * Contrato: ResumenTfsDto, ConteoTipoDto, ItemTfsDto y ResultadoCargaDto del micro.
 */

export type TipoItemTfs = 'hu' | 'hallazgo' | 'tarea' | 'caso';

/** Mismo orden que devuelve el micro en `conteos`. */
export const TIPOS_TFS: readonly { cve: TipoItemTfs; nombre: string }[] = [
    { cve: 'hu', nombre: 'Historias de usuario' },
    { cve: 'hallazgo', nombre: 'Hallazgos' },
    { cve: 'tarea', nombre: 'Tareas' },
    { cve: 'caso', nombre: 'Casos de prueba' },
];

export interface ConteoTipo {
    cveTipo: TipoItemTfs;
    tipo: string;
    numElementos: number;
    ultimaCarga: string | null;
}

export interface ResumenTfs {
    idProyecto: number;
    nombreProyecto: string;
    consultaUrl: string | null;
    enlaceTfs: string | null;
    ultimaSync: string | null;
    errorSync: string | null;
    isTfsHabilitado: boolean;
    conteos: ConteoTipo[];
}

export interface ItemTfs {
    idItem: number;
    cveTipo: TipoItemTfs;
    numItem: number;
    titulo: string | null;
    tipoWorkItem: string | null;
    estado: string | null;
    asignado: string | null;
    severidad: string | null;
    prioridad: string | null;
    area: string | null;
    etiquetas: string | null;
    iteracion: string | null;
    creado: string | null;
    modificado: string | null;
    url: string | null;
}

export interface ResultadoCarga {
    cveTipo: TipoItemTfs;
    origen: string | null;
    numCargados: number;
    numOmitidos: number;
    omitidos: string[];
    hoja: string | null;
    filaEncabezado: number | null;
    /** campo de SICE → encabezado del archivo. */
    columnas: { campo: string; encabezado: string }[];
    numTareas: number | null;
    numGruposCasos: number | null;
}

/** Lo que devuelve una carga: el resultado y el mensaje que redacto el back. */
export interface Carga {
    resultado: ResultadoCarga | null;
    mensaje: string;
}

export interface ConteoTipoApi {
    cve_tipo_item_tfs: string;
    des_tipo_item_tfs: string;
    num_elementos: number;
    stp_ultima_carga: string | null;
}

export interface ResumenTfsApi {
    id_proyecto: number;
    nom_proyecto: string;
    ref_consulta_url: string | null;
    ref_enlace_tfs: string | null;
    stp_ultima_sync: string | null;
    des_error_sync: string | null;
    ind_tfs_habilitado: boolean;
    conteos: ConteoTipoApi[];
}

export interface ItemTfsApi {
    id_item_tfs: number;
    cve_tipo_item_tfs: string;
    num_item_tfs: number;
    des_titulo: string | null;
    tip_work_item_tfs: string | null;
    nom_estado_tfs: string | null;
    nom_asignado: string | null;
    nom_severidad: string | null;
    nom_prioridad: string | null;
    nom_area: string | null;
    des_etiquetas: string | null;
    nom_iteracion: string | null;
    stp_creado_tfs: string | null;
    stp_modificado_tfs: string | null;
    ref_url: string | null;
}

export interface ResultadoCargaApi {
    cve_tipo_item_tfs: string;
    nom_origen?: string | null;
    num_cargados: number;
    num_omitidos?: number | null;
    ref_omitidos?: string[] | null;
    nom_hoja?: string | null;
    num_fila_encabezado?: number | null;
    columnas?: Record<string, string> | null;
    num_tareas?: number | null;
    num_grupos_casos?: number | null;
}

const aTipo = (cve: string): TipoItemTfs => (TIPOS_TFS.some(t => t.cve === cve) ? (cve as TipoItemTfs) : 'hallazgo');

export function aResumenTfs(api: ResumenTfsApi): ResumenTfs {
    return {
        idProyecto: api.id_proyecto,
        nombreProyecto: api.nom_proyecto,
        consultaUrl: api.ref_consulta_url ?? null,
        enlaceTfs: api.ref_enlace_tfs ?? null,
        ultimaSync: api.stp_ultima_sync ?? null,
        errorSync: api.des_error_sync ?? null,
        isTfsHabilitado: api.ind_tfs_habilitado,
        conteos: (api.conteos ?? []).map(c => ({
            cveTipo: aTipo(c.cve_tipo_item_tfs),
            tipo: c.des_tipo_item_tfs,
            numElementos: c.num_elementos,
            ultimaCarga: c.stp_ultima_carga ?? null,
        })),
    };
}

export function aItemTfs(api: ItemTfsApi): ItemTfs {
    return {
        idItem: api.id_item_tfs,
        cveTipo: aTipo(api.cve_tipo_item_tfs),
        numItem: api.num_item_tfs,
        titulo: api.des_titulo,
        tipoWorkItem: api.tip_work_item_tfs,
        estado: api.nom_estado_tfs,
        asignado: api.nom_asignado,
        severidad: api.nom_severidad,
        prioridad: api.nom_prioridad,
        area: api.nom_area,
        etiquetas: api.des_etiquetas,
        iteracion: api.nom_iteracion,
        creado: api.stp_creado_tfs,
        modificado: api.stp_modificado_tfs,
        url: api.ref_url,
    };
}

export function aResultadoCarga(api: ResultadoCargaApi): ResultadoCarga {
    return {
        cveTipo: aTipo(api.cve_tipo_item_tfs),
        origen: api.nom_origen ?? null,
        numCargados: api.num_cargados,
        numOmitidos: api.num_omitidos ?? 0,
        omitidos: api.ref_omitidos ?? [],
        hoja: api.nom_hoja ?? null,
        filaEncabezado: api.num_fila_encabezado ?? null,
        columnas: Object.entries(api.columnas ?? {}).map(([campo, encabezado]) => ({ campo, encabezado })),
        numTareas: api.num_tareas ?? null,
        numGruposCasos: api.num_grupos_casos ?? null,
    };
}

/** Sincronización automática de TFS (GET /v1/tfs/sincronizacion). Se usa tal cual, en snake_case: solo se pinta. */
export interface SincronizacionTfs {
    /** 0 = solo antes de cada envío. */
    num_minutos: number;
    /** false: no hay parámetro y vale num_minutos_omision. */
    ind_configurado: boolean;
    /** PROGRAMADOR_HABILITADO del micro: apagado, nada se sincroniza solo. */
    ind_programador: boolean;
    ind_tfs_habilitado: boolean;
    num_minutos_omision: number;
    num_minutos_maximo: number;
}
