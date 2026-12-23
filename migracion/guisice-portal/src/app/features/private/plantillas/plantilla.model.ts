/** Plantillas de los textos del correo (PlantillaDto de mssice-proyectos, snake_case). */

export interface PlantillaApi {
    id_plantilla_correo?: number;
    nom_plantilla: string;
    des_asunto: string | null;
    cve_saludo: string | null;
    des_intro: string | null;
    des_cierre: string | null;
}

/**
 * Variables que mssice-envios reemplaza al armar el correo (ArmadorCorreo.contexto). Si cambian allá, cambian aquí.
 * Las llaves se escriben con la entidad en la plantilla HTML porque Angular las interpreta.
 */
export const VARIABLES_CORREO = [
    { cve: 'proyecto', ayuda: 'Nombre del proyecto' },
    { cve: 'semana', ayuda: 'Semana del envío, p. ej. «del 15 al 19 de diciembre»' },
    { cve: 'fecha', ayuda: 'Fecha larga del envío' },
    { cve: 'destinatario', ayuda: 'A quién se saluda' },
    { cve: 'remitente', ayuda: 'Nombre de quien envía' },
    { cve: 'avance_cp', ayuda: '% de casos de prueba diseñados' },
    { cve: 'cp_identificados', ayuda: 'Casos identificados' },
    { cve: 'cp_disenados', ayuda: 'Casos diseñados' },
    { cve: 'hallazgos_total', ayuda: 'Hallazgos registrados en TFS' },
    { cve: 'hallazgos_abiertos', ayuda: 'Hallazgos abiertos' },
    { cve: 'hallazgos_cerrados', ayuda: 'Hallazgos cerrados' },
    { cve: 'tareas_concluidas', ayuda: 'Tareas concluidas' },
    { cve: 'tareas_en_proceso', ayuda: 'Tareas en proceso' },
] as const;

/** Textos de un proyecto nuevo, los de la 4.13 (ASUNTO_DEFAULT, INTRO_DEFAULT, CIERRE_DEFAULT de app.py). */
export const TEXTOS_POR_OMISION = {
    asunto: 'Estatus del proyecto {proyecto} - Semana {semana}',
    intro: 'Por este medio compartimos las actividades realizadas esta semana para el proyecto de {proyecto}',
    cierre: 'Quedo atenta a tus comentarios para cualquier duda.\n\nDe antemano gracias por tu atención.',
} as const;
