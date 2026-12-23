/** GET/PUT /v1/copia-jefe de mssice-envios, en snake_case como lo manda el micro. */
export interface CopiaJefeApi {
    ind_activa: boolean;
    /** Correos separados por coma; sin valor = los jefes con correo en su cuenta. */
    ref_para?: string;
    /** A quién va la copia hoy, «Nombre <correo>» o solo el correo. */
    destinatarios: string[];
    avisos: string[];
}

/** Lo que valida el micro, para no dejar guardar algo que va a rechazar. */
export const MAX_COPIA = 20;
const PATRON = /^[a-z0-9._%+'-]+@[a-z0-9.-]+\.[a-z]{2,}$/;

/** El primer problema de la lista escrita, o null. Vacío es válido: van los jefes con correo. */
export function problemaCopia(texto: string): string | null {
    const correos = [...new Set(texto.split(/[,;\s]+/).map(c => c.trim().toLowerCase()).filter(c => c))];
    const malos = correos.filter(c => !PATRON.test(c));
    if (malos.length) return `No son correos válidos: ${malos.join(', ')}.`;
    if (correos.length > MAX_COPIA) return `La copia va a ${MAX_COPIA} destinatarios como máximo.`;
    return null;
}
