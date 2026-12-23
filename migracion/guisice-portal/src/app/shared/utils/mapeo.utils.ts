//Utilidades para leer respuestas de los micros cuyo contrato aún no está documentado en el swagger.
//Los campos se buscan por una parte de su nombre (ej. /emitid/) en lugar de por el nombre exacto; cuando el back fije
//sus nombres definitivos basta con ajustar las expresiones de quien llama.

export type Registro = Record<string, unknown>;

/** Claves que no son el valor que se busca aunque contengan su palabra (variaciones, porcentajes, periodos anteriores). */
const EXCLUIR_NUMERO = /variaci|anterior|previ|porcent|pct|ratio/i;
/** Claves que son identificadores y no un nombre para mostrar. */
const EXCLUIR_TEXTO = /cve|clave|^id|_id$|matricula/i;

/** Las claves del back pueden venir en mayúsculas (`MANUAL`): las búsquedas no distinguen. */
function sinMayusculas(expresion: RegExp): RegExp {
    return expresion.flags.includes("i") ? expresion : new RegExp(expresion.source, expresion.flags + "i");
}

/** Valor numérico del campo cuyo nombre contiene `incluye`; si hay varios gana el de nombre más corto (`emitidas` antes que `emitidas_digitales`). */
export function numeroDe(registro: Registro, incluye: RegExp, excluye: RegExp = EXCLUIR_NUMERO): number | undefined {
    const [buscar, omitir] = [sinMayusculas(incluye), sinMayusculas(excluye)];
    const candidatos = Object.entries(registro)
        .filter(([clave, valor]) => buscar.test(clave) && !omitir.test(clave) && valor !== null && valor !== '' && !Number.isNaN(Number(valor)))
        .sort(([a], [b]) => a.length - b.length);

    return candidatos.length ? Number(candidatos[0][1]) : undefined;
}

/** Texto del campo cuyo nombre contiene `incluye`, sin tomar identificadores (claves, matrículas). */
export function textoDe(registro: Registro, incluye: RegExp, excluye: RegExp = EXCLUIR_TEXTO): string | undefined {
    const [buscar, omitir] = [sinMayusculas(incluye), sinMayusculas(excluye)];
    const candidatos = Object.entries(registro)
        .filter(([clave, valor]) => buscar.test(clave) && !omitir.test(clave) && typeof valor === 'string' && valor.trim() !== '')
        .sort(([a], [b]) => a.length - b.length);

    return candidatos.length ? String(candidatos[0][1]).trim() : undefined;
}

