/** Entrega un archivo que llegó como Blob (el .eml del correo, el formato de Excel del avance) con el nombre que mandó el micro. */
export function guardarArchivo(documento: Document, nombre: string, datos: Blob): void {
    const url = URL.createObjectURL(datos);
    const enlace = documento.createElement('a');
    enlace.href = url;
    enlace.download = nombre;
    enlace.click();
    // El navegador ya tomó el archivo; se libera en el siguiente ciclo para no cortar la descarga.
    setTimeout(() => URL.revokeObjectURL(url));
}
