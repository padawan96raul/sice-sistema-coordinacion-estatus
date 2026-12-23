/** Frases sugeridas tal como las manda mssice-envios (`/frases`). Una lista por tipo, en su orden. */
export interface FrasesApi {
    tarea: string[];
    observacion: string[];
    nota: string[];
    /** Solo el jefe: el micro responde 403 al operativo que guarda. */
    ind_editable?: boolean;
    /** Nadie ha guardado frases: son las de la 4.13. */
    ind_predeterminadas?: boolean;
}

export type TipoFrase = 'tarea' | 'observacion' | 'nota';

export const TIPOS_FRASE: { tipo: TipoFrase; titulo: string; ayuda: string }[] = [
    { tipo: 'tarea', titulo: 'Tareas', ayuda: 'Aparecen como sugerencias al escribir la descripción de una actividad de la semana.' },
    { tipo: 'observacion', titulo: 'Observaciones', ayuda: 'Se insertan en las observaciones de una actividad con un clic.' },
    { tipo: 'nota', titulo: 'Nota', ayuda: 'Se agregan a la nota del correo con un clic.' },
];

/** Mismos topes que el micro (FraseServiceImpl); el micro valida otra vez. */
export const MAX_FRASES = 100;
export const MAX_LARGO = 1000;

/** Una frase por renglón, como la pantalla de la 4.13: sin espacios a los lados ni renglones vacíos. */
export function aLista(texto: string): string[] {
    return texto.split('\n').map(l => l.trim()).filter(l => l !== '');
}

/** El primer problema del texto de un tipo, o null. */
export function problema(titulo: string, texto: string): string | null {
    const lista = aLista(texto);
    if (lista.length > MAX_FRASES) return `${titulo}: admite hasta ${MAX_FRASES} frases (hay ${lista.length}).`;
    const larga = lista.findIndex(f => f.length > MAX_LARGO);
    return larga >= 0 ? `${titulo}, frase ${larga + 1}: admite hasta ${MAX_LARGO} caracteres.` : null;
}
