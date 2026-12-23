/**
 * Avance del correo tal como lo manda mssice-envios (`/proyectos/{id}/avance`), en snake_case. El mismo cuerpo se manda al
 * guardar; `calculo`, `ind_capturado`, `ind_editable`, `estados_tarea` y `sugerencias_tareas` solo llegan.
 * `tareas` (actividades de la semana) y `casos` traen también los de TFS (`cve_origen: 'tfs'`), que se ven pero no se editan:
 * al guardar solo van los manuales y el micro reemplaza solo esos.
 */
export interface FilaApi {
    nom_fila: string;
    num_total: number | null;
    num_exitosos: number | null;
    num_fallidos: number | null;
    /** Vacío: lo calcula el micro (total − exitosos − fallidos). */
    num_pendientes: number | null;
    des_observacion: string;
}

export interface ActividadApi {
    nom_actividad: string;
    por_avance: number | null;
    num_peso: number | null;
    /** manual, ejecucion o diseno: las dos últimas salen de la tabla de ejecución. */
    cve_fuente: Fuente;
}

export interface EnlaceApi {
    des_texto: string;
    ref_url: string;
}

export interface TareaApi {
    id_tarea?: number;
    des_tarea: string;
    cve_estado_tarea: string;
    des_observacion: string;
    /** Se repite cada semana: no se quita al enviar con «limpiar concluidas». */
    ind_recurrente: boolean;
    cve_origen?: Origen;
    num_item_tfs?: number;
}

export interface CasoApi {
    id_caso?: number;
    nom_area: string;
    num_identificados: number | null;
    num_disenados: number | null;
    cve_origen?: Origen;
}

export interface EstadoTareaApi {
    cve_estado_tarea: string;
    des_estado_tarea: string;
}

export interface CalculoApi {
    filas: { num_pendientes: number; por_ejecucion: number }[];
    totales: {
        num_total: number; num_exitosos: number; num_fallidos: number; num_pendientes: number;
        por_ejecucion: number; num_identificados: number; por_diseno: number;
    };
    actividades: number[];
    por_total_reportar: number;
    ind_ejecucion_en_correo: boolean;
    ind_resumen_en_correo: boolean;
    ind_enlaces_en_correo: boolean;
}

export interface AvanceApi {
    des_titulo: string;
    ejecucion: { ind_mostrar: boolean; cve_modo_total: ModoTotal; num_identificados: number | null; filas: FilaApi[] };
    resumen: { ind_mostrar: boolean; des_titulo: string; actividades: ActividadApi[] };
    enlaces: { ind_mostrar: boolean; lista: EnlaceApi[]; des_recordatorio: string };
    des_nota: string;
    ind_capturado?: boolean;
    ind_editable?: boolean;
    calculo?: CalculoApi;
    tareas?: TareaApi[];
    casos?: CasoApi[];
    ind_limpiar_concluidas?: boolean;
    estados_tarea?: EstadoTareaApi[];
    sugerencias_tareas?: string[];
    /** Frases sugeridas de observación y nota (sicet_frase); solo llegan a quien edita. */
    frases?: { observacion: string[]; nota: string[] };
}

export type Origen = 'manual' | 'tfs';

export type Fuente = 'manual' | 'ejecucion' | 'diseno';
export type ModoTotal = 'promedio' | 'cp';

export const FUENTES: { valor: Fuente; texto: string }[] = [
    { valor: 'manual', texto: 'Lo capturo' },
    { valor: 'diseno', texto: 'Diseño (de la tabla)' },
    { valor: 'ejecucion', texto: 'Ejecución (de la tabla)' },
];

/**
 * Lo que edita la pantalla: los números como texto, para que un campo vacío siga vacío y un «2,5» no se pierda al escribir.
 * Se convierten al guardar (`aCuerpo`).
 */
export interface FilaForm { nombre: string; total: string; exitosos: string; fallidos: string; pendientes: string; obs: string }
export interface ActividadForm { nombre: string; avance: string; peso: string; fuente: Fuente }
export interface EnlaceForm { texto: string; url: string }
export interface TareaForm { descripcion: string; estado: string; obs: string; recurrente: boolean }
export interface CasoForm { area: string; identificados: string; disenados: string }

export interface AvanceForm {
    titulo: string;
    ejecucionMostrar: boolean;
    modoTotal: ModoTotal;
    identificados: string;
    filas: FilaForm[];
    resumenMostrar: boolean;
    resumenTitulo: string;
    actividades: ActividadForm[];
    enlacesMostrar: boolean;
    enlaces: EnlaceForm[];
    recordatorio: string;
    nota: string;
    tareas: TareaForm[];
    casos: CasoForm[];
    limpiarConcluidas: boolean;
}

const txt = (n: number | null | undefined) => (n === null || n === undefined ? '' : String(n));

export const filaVacia = (): FilaForm => ({ nombre: '', total: '', exitosos: '', fallidos: '', pendientes: '', obs: '' });
export const actividadVacia = (): ActividadForm => ({ nombre: '', avance: '', peso: '', fuente: 'manual' });
export const enlaceVacio = (): EnlaceForm => ({ texto: '', url: '' });
/** Como la 4.13: una actividad nueva empieza «En proceso». */
export const tareaVacia = (): TareaForm => ({ descripcion: '', estado: 'en_proceso', obs: '', recurrente: false });
export const casoVacio = (): CasoForm => ({ area: '', identificados: '', disenados: '' });

const esTfs = (o?: Origen) => o === 'tfs';
export const tareasTfs = (a: AvanceApi): TareaApi[] => (a.tareas ?? []).filter(t => esTfs(t.cve_origen));
export const casosTfs = (a: AvanceApi): CasoApi[] => (a.casos ?? []).filter(c => esTfs(c.cve_origen));

export function aFormulario(a: AvanceApi): AvanceForm {
    return {
        titulo: a.des_titulo ?? '',
        ejecucionMostrar: a.ejecucion.ind_mostrar,
        modoTotal: a.ejecucion.cve_modo_total,
        identificados: txt(a.ejecucion.num_identificados),
        filas: a.ejecucion.filas.map(f => ({
            nombre: f.nom_fila, total: txt(f.num_total), exitosos: txt(f.num_exitosos), fallidos: txt(f.num_fallidos),
            pendientes: txt(f.num_pendientes), obs: f.des_observacion ?? '',
        })),
        resumenMostrar: a.resumen.ind_mostrar,
        resumenTitulo: a.resumen.des_titulo ?? '',
        actividades: a.resumen.actividades.map(x => ({ nombre: x.nom_actividad, avance: txt(x.por_avance), peso: txt(x.num_peso), fuente: x.cve_fuente })),
        enlacesMostrar: a.enlaces.ind_mostrar,
        enlaces: a.enlaces.lista.map(e => ({ texto: e.des_texto, url: e.ref_url })),
        recordatorio: a.enlaces.des_recordatorio ?? '',
        nota: a.des_nota ?? '',
        tareas: (a.tareas ?? []).filter(t => !esTfs(t.cve_origen))
            .map(t => ({ descripcion: t.des_tarea ?? '', estado: t.cve_estado_tarea ?? '', obs: t.des_observacion ?? '', recurrente: !!t.ind_recurrente })),
        casos: (a.casos ?? []).filter(c => !esTfs(c.cve_origen))
            .map(c => ({ area: c.nom_area ?? '', identificados: txt(c.num_identificados), disenados: txt(c.num_disenados) })),
        limpiarConcluidas: !!a.ind_limpiar_concluidas,
    };
}

/**
 * Texto a número: vacío es null; acepta coma decimal («2,5»). Un solo separador: con dos («1,234,5» o «1.234,5») no se adivina
 * cuál es el de miles y se pide escribirlo sin él. Un texto que no es número lanza el error con el nombre del campo.
 */
export function numero(valor: string, campo: string): number | null {
    const limpio = valor.trim();
    if (limpio === '') return null;
    if ((limpio.match(/[.,]/g) ?? []).length > 1) throw new Error(`${campo}: «${valor}» lleva más de un separador; escríbelo sin separador de miles.`);
    const n = Number(limpio.replace(',', '.'));
    if (!Number.isFinite(n)) throw new Error(`${campo}: «${valor}» no es un número.`);
    return n;
}

/**
 * Conteo de CP: solo dígitos. «1,000» no se lee como 1 (coma decimal) ni como mil (separador de miles): se pide sin separador,
 * porque leído como decimal el micro lo aceptaba como 1 sin avisar. El rango lo valida el micro.
 */
export function entero(valor: string, campo: string): number | null {
    const limpio = valor.trim();
    if (/[.,]/.test(limpio)) throw new Error(`${campo}: «${valor}» es un número entero de CP; escríbelo sin comas ni puntos.`);
    return numero(limpio, campo);
}

/** Cuerpo del PUT. Los rangos y los enteros los valida el micro (400 AVANCE_INVALIDO con el renglón). */
export function aCuerpo(f: AvanceForm): AvanceApi {
    return {
        des_titulo: f.titulo,
        ejecucion: {
            ind_mostrar: f.ejecucionMostrar,
            cve_modo_total: f.modoTotal,
            num_identificados: entero(f.identificados, 'CP identificados'),
            filas: f.filas.map((x, i) => {
                const r = `Renglón ${i + 1} de la ejecución`;
                return {
                    nom_fila: x.nombre, num_total: entero(x.total, `${r}, total de CP`), num_exitosos: entero(x.exitosos, `${r}, exitosos`),
                    num_fallidos: entero(x.fallidos, `${r}, fallidos`), num_pendientes: entero(x.pendientes, `${r}, pendientes`), des_observacion: x.obs,
                };
            }),
        },
        resumen: {
            ind_mostrar: f.resumenMostrar,
            des_titulo: f.resumenTitulo,
            actividades: f.actividades.map((x, i) => ({
                nom_actividad: x.nombre, por_avance: x.fuente === 'manual' ? numero(x.avance, `Actividad ${i + 1}, avance`) : null,
                num_peso: numero(x.peso, `Actividad ${i + 1}, peso`), cve_fuente: x.fuente,
            })),
        },
        enlaces: { ind_mostrar: f.enlacesMostrar, lista: f.enlaces.map(e => ({ des_texto: e.texto, ref_url: e.url })), des_recordatorio: f.recordatorio },
        des_nota: f.nota,
        // Solo las manuales: las de TFS las vuelve a escribir mssice-tfs en cada sincronización.
        tareas: f.tareas.map(t => ({ des_tarea: t.descripcion, cve_estado_tarea: t.estado, des_observacion: t.obs, ind_recurrente: t.recurrente })),
        casos: f.casos.map((c, i) => ({
            nom_area: c.area, num_identificados: entero(c.identificados, `Caso de prueba ${i + 1}, CP identificados`),
            num_disenados: entero(c.disenados, `Caso de prueba ${i + 1}, CP diseñados`),
        })),
        ind_limpiar_concluidas: f.limpiarConcluidas,
    };
}

/**
 * Agrega una frase al final de un texto, en un renglón nuevo si ya había algo (como los botones de frases de la 4.13). El «\\n»
 * escrito en la frase es un salto de línea.
 */
export function agregarFrase(actual: string, frase: string): string {
    const texto = frase.replace(/\\n/g, '\n');
    if (actual.trim() === '') return texto;
    return /\s$/.test(actual) ? actual + texto : `${actual}\n${texto}`;
}
