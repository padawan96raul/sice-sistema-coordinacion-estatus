/** Forma de `data` de GET /proyectos/{id}/tfs/capturas (mssice-tfs), en snake_case como la manda el micro. */
export interface ArchivoCapturaApi {
    id_archivo: number;
    nom_original: string;
    ref_mime: string;
    num_bytes: number;
    stp_alta?: string;
}

export interface DashboardApi {
    des_titulo: string;
    ref_url: string;
    archivo?: ArchivoCapturaApi;
}

export interface CapturasTfsApi {
    imagen?: ArchivoCapturaApi;
    dashboards: DashboardApi[];
    num_max_dashboards: number;
    num_max_bytes: number;
}

export const TIPOS_IMAGEN = ['image/png', 'image/jpeg'];

/** Lo que el micro rechazaría, dicho antes de subir. null si está bien. */
export function problemaImagen(archivo: File | null, maxBytes: number): string | null {
    if (!archivo) return 'Elige la captura (PNG o JPEG).';
    if (!TIPOS_IMAGEN.includes(archivo.type)) return 'La captura debe ser PNG o JPEG.';
    if (archivo.size > maxBytes) return `La imagen pasa de ${Math.round(maxBytes / 1048576)} MB.`;
    return null;
}
