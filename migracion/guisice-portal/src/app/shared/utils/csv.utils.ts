//Escapa un valor para CSV: lo encierra en comillas si trae comas, comillas o saltos de línea
function celdaCsv(valor: string | number): string {
    const texto = String(valor ?? '');
    return /[",\r\n]/.test(texto) ? `"${texto.replace(/"/g, '""')}"` : texto;
}

//Descarga un archivo CSV (con BOM para que Excel respete los acentos)
export function descargarCsv(nombreArchivo: string, encabezados: string[], filas: (string | number)[][]): void {
    const contenido = [encabezados, ...filas].map(fila => fila.map(celdaCsv).join(',')).join('\r\n');
    const blob = new Blob(['﻿' + contenido], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);

    const enlace = document.createElement('a');
    enlace.href = url;
    enlace.download = nombreArchivo;
    enlace.click();

    URL.revokeObjectURL(url);
}
