//Recibe cadena con formato dd/MM/yyyy hh:mm
//Devuelve objeto Date correspondiente
export function convertirCadenaADate(cadena: string): Date {
    const [parteDia, parteHora] = cadena.split(' ');
    const [dia, mes, anio] = parteDia.split('/');
    const [horas, minutos] = parteHora.split(':');

    return new Date(+anio, +mes - 1, +dia, +horas, +minutos);
}

//Devuelve la fecha como yyyy-MM-dd, que es lo que piden los endpoints de consulta
export function formatearFechaApi(fecha: Date): string {
    const mes = String(fecha.getMonth() + 1).padStart(2, '0');
    const dia = String(fecha.getDate()).padStart(2, '0');

    return `${fecha.getFullYear()}-${mes}-${dia}`;
}

//Periodo de los últimos N días terminando hoy
export function periodoUltimosDias(dias: number): { fechaInicial: string; fechaFinal: string } {
    const hoy = new Date();
    const inicio = new Date();
    inicio.setDate(hoy.getDate() - dias);

    return { fechaInicial: formatearFechaApi(inicio), fechaFinal: formatearFechaApi(hoy) };
}

//Las fechas del back vienen en ISO-8601 UTC; se muestran en hora de la Ciudad de México
export function formatearFechaMexico(iso: string | null | undefined, conHora = false): string {
    if (!iso)
        return '';

    return new Date(iso).toLocaleString('es-MX', {
        timeZone: 'America/Mexico_City',
        day: '2-digit', month: '2-digit', year: 'numeric',
        ...(conHora ? { hour: '2-digit', minute: '2-digit', hour12: false } : {})
    });
}

//"18 oct 2026": fecha corta para las tablas de seguimiento
export function formatearFechaCorta(iso: string | null | undefined): string {
    if (!iso)
        return '';

    return new Date(iso).toLocaleDateString('es-MX', { timeZone: 'America/Mexico_City', day: 'numeric', month: 'short', year: 'numeric' }).replace(/\./g, '');
}
